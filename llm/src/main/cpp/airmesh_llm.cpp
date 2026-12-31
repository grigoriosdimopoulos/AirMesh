// The bridge between Kotlin and llama.cpp: one model in memory that answers one conversation at a time.
//
// Text crosses the border as UTF-8 bytes. Java strings would arrive in a UTF-8 of their own, in which
// an emoji is six bytes that no model has ever seen, and half a letter at the end of a piece of an
// answer would stop the app as soon as it became a string here.

#include <jni.h>

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstring>
#include <mutex>
#include <stdexcept>
#include <string>
#include <thread>
#include <vector>

#include "llama.h"

#include "airmesh_threads.h"
#include "airmesh_words.h"

#ifdef __ANDROID__
#include <android/log.h>
#endif

namespace {

// Has to match NativeModel.kt.
enum Outcome : jint {
    RUNNING = 0,
    FINISHED = 1,      // The model said everything it wanted to.
    CUT_OFF = 2,       // It was not allowed more tokens.
    STOPPED = 3,       // Somebody asked it to stop.
    TOO_LONG = -1,     // The conversation does not fit into what the model can hold.
    BAD_SHAPE = -2,    // The grammar the answer should follow makes no sense.
    FAILED = -3,
};

enum Fact : jint {
    CONTEXT_TOKENS = 0,
    PROMPT_TOKENS = 1,
    REUSED_TOKENS = 2,
    NEW_TOKENS = 3,
    OUTCOME = 4,
    TRAINED_TOKENS = 5,
    THREADS = 6,       // With how many threads it computed last.
    CORES = 7,         // And how many cores it was allowed to use then.
};

// So many tokens are read in one go. More would not be faster, and it would take longer until the
// model notices that it has to stop or that there are fewer cores for it than before.
const int32_t STEP_TOKENS = 128;

std::once_flag g_started;
std::mutex g_error_lock;
std::string g_error;
bool g_error_goes_on = false;

void remember(const std::string & error) {
    std::lock_guard<std::mutex> guard(g_error_lock);
    g_error = error;
}

void on_log(enum ggml_log_level level, const char * text, void *) {
    if (level == GGML_LOG_LEVEL_ERROR || (level == GGML_LOG_LEVEL_CONT && g_error_goes_on)) {
        std::lock_guard<std::mutex> guard(g_error_lock);
        if (level == GGML_LOG_LEVEL_ERROR) g_error.clear();
        if (g_error.size() < 2000) g_error += text;
        g_error_goes_on = true;
    } else if (level != GGML_LOG_LEVEL_CONT) {
        g_error_goes_on = false;
    }
#ifdef __ANDROID__
    if (level == GGML_LOG_LEVEL_ERROR) __android_log_write(ANDROID_LOG_ERROR, "AirMeshModel", text);
    else if (level == GGML_LOG_LEVEL_WARN) __android_log_write(ANDROID_LOG_WARN, "AirMeshModel", text);
#endif
}

// How many conversations a context remembers next to each other.
const int LANES = 2;

struct Engine {
    llama_model * model = nullptr;
    llama_context * context = nullptr;
    const llama_vocab * vocab = nullptr;
    llama_batch_ext * batch = nullptr;
    llama_sampler * sampler = nullptr;
    // The grammar that the answer has to follow, if any.
    llama_sampler * shape = nullptr;
    std::vector<llama_token_data> choices;

    // The alphabets of the characters of every token, one after the other, where each token begins in
    // that, and the alphabet of its first letter. With how the answer went so far, they say which tokens
    // would make a word that no language has, or one that the model does not mean: see airmesh_words.h.
    std::string scripts;
    std::vector<uint32_t> scripts_at;
    std::vector<uint8_t> begins;
    // The answer so far.
    airmesh::Written written;
    // How much of what the model could write next begins in which alphabet. Counted when somebody asks.
    float shares[256] = {};
    bool weighed = false;

    // What the context remembers, in order. A conversation that goes on starts with the same tokens,
    // and those do not have to be computed again.
    //
    // It remembers two conversations next to each other, each in a lane of its own. An agent asks the
    // same kind of short question before every answer, with the same long beginning: which tools does
    // this take? In a lane of its own that beginning is computed once, and not again after every answer
    // that was written in between.
    std::vector<llama_token> held[LANES];
    int lane = 0;

    // With how many threads to compute if somebody said so, with how many it is done right now, and how
    // many cores there were to choose from. See airmesh_threads.h.
    int32_t told_threads = 0;
    int32_t threads = 0;
    int32_t cores = 0;
    std::vector<int32_t> strengths;

    std::atomic<bool> stop{false};
    bool ready = false;
    jint outcome = FINISHED;
    int32_t left = 0;
    int32_t prompt_tokens = 0;
    int32_t reused_tokens = 0;
    int32_t new_tokens = 0;

    ~Engine() {
        if (sampler != nullptr) llama_sampler_free(sampler);
        if (shape != nullptr) llama_sampler_free(shape);
        if (batch != nullptr) llama_batch_ext_free(batch);
        if (context != nullptr) llama_free(context);
        if (model != nullptr) llama_model_free(model);
    }

    void forget() {
        llama_memory_clear(llama_get_memory(context), true);
        for (auto & tokens : held) tokens.clear();
    }

    // Makes room in the context: what the other lane remembers is nice to have and nothing more.
    void forget_others() {
        for (int other = 0; other < LANES; ++other) {
            if (other == lane || held[other].empty()) continue;
            if (!llama_memory_seq_rm(llama_get_memory(context), other, -1, -1)) {
                forget();
                return;
            }
            held[other].clear();
        }
    }

    int32_t held_by_others() const {
        int32_t count = 0;
        for (int other = 0; other < LANES; ++other) if (other != lane) count += (int32_t) held[other].size();
        return count;
    }

    void end(jint with) {
        ready = false;
        outcome = with;
        if (sampler != nullptr) {
            llama_sampler_free(sampler);
            sampler = nullptr;
        }
        if (shape != nullptr) {
            llama_sampler_free(shape);
            shape = nullptr;
        }
    }

    // The next token. Asking the grammar about every token there is takes long, so the model chooses
    // first, and only when the grammar or the alphabet of the word it is in the middle of does not allow
    // its choice it has to choose among what is allowed.
    llama_token choose() {
        const float * logits = llama_get_logits_ith(context, -1);
        if (logits == nullptr) throw std::runtime_error("the model has nothing to choose from");
        const int32_t count = llama_vocab_n_tokens(vocab);
        auto chosen = [](const llama_token_data_array & from) {
            if (from.selected < 0 || (size_t) from.selected >= from.size) throw std::runtime_error("the model chose nothing");
            return from.data[from.selected].id;
        };
        auto all = [&] {
            choices.resize((size_t) count);
            for (int32_t i = 0; i < count; ++i) choices[(size_t) i] = llama_token_data{i, logits[i], 0.0f};
            return llama_token_data_array{choices.data(), choices.size(), -1, false};
        };
        weighed = false;
        llama_token_data_array free = all();
        llama_sampler_apply(sampler, &free);
        llama_token token = chosen(free);
        // Asked afterwards, because both hardly ever say no, and asking them about every token there is takes time.
        bool fits = goes_on(token, logits);
        if (fits && shape != nullptr) {
            llama_token_data one{token, 1.0f, 0.0f};
            llama_token_data_array single{&one, 1, -1, false};
            llama_sampler_apply(shape, &single);
            fits = !std::isinf(one.logit);
        }
        // Then among what both allow. And if that is nothing, the grammar goes first: what it asks for
        // is what somebody wants to read, in whatever letters.
        for (const bool any_word : {false, true}) {
            if (fits) break;
            llama_token_data_array allowed = all();
            if (!any_word) {
                for (int32_t i = 0; i < count; ++i) if (!goes_on(i, logits)) choices[(size_t) i].logit = -INFINITY;
            }
            if (shape != nullptr) llama_sampler_apply(shape, &allowed);
            if (std::none_of(choices.begin(), choices.end(), [](const llama_token_data & one) { return std::isfinite(one.logit); })) continue;
            llama_sampler_apply(sampler, &allowed);
            token = chosen(allowed);
            fits = true;
        }
        if (shape != nullptr) llama_sampler_accept(shape, token);
        llama_sampler_accept(sampler, token);
        written.take(scripts.data() + scripts_at[(size_t) token], scripts_at[(size_t) token + 1] - scripts_at[(size_t) token]);
        return token;
    }

    // Whether the answer could go on with this token: see airmesh_words.h.
    bool goes_on(llama_token token, const float * logits) {
        const uint32_t at = scripts_at[(size_t) token];
        return written.lets(scripts.data() + at, scripts_at[(size_t) token + 1] - at, begins[(size_t) token], [&]() -> const float * {
            if (!weighed) {
                airmesh::shares_of(logits, begins.data(), begins.size(), shares);
                weighed = true;
            }
            return shares;
        });
    }

    // Has to be called once, before the first answer.
    void read_alphabets() {
        const int32_t count = llama_vocab_n_tokens(vocab);
        scripts_at.assign((size_t) count + 1, 0);
        begins.assign((size_t) count, airmesh::NO_LETTER);
        char piece[512];
        for (int32_t token = 0; token < count; ++token) {
            scripts_at[(size_t) token] = (uint32_t) scripts.size();
            // Without the marks that only the model reads: they are no part of any word.
            const int32_t length = llama_token_to_piece(vocab, token, piece, sizeof(piece), 0, false);
            if (length <= 0) continue;
            const std::string of_piece = airmesh::scripts_of(piece, (size_t) length);
            begins[(size_t) token] = airmesh::begin_of(of_piece.data(), of_piece.size());
            scripts += of_piece;
        }
        scripts_at[(size_t) count] = (uint32_t) scripts.size();
    }

    // Before every step of the work, because how many cores there are for it changes while it is done.
    void choose_threads() {
        std::vector<bool> allowed = airmesh::cores_for_now();
        const bool told = !allowed.empty();
        // A machine that does not tell which cores there are for a program leaves it all of them.
        if (!told) allowed.assign((size_t) std::max(1u, std::thread::hardware_concurrency()), true);
        cores = (int32_t) std::count(allowed.begin(), allowed.end(), true);
        const int32_t with = told_threads > 0 ? told_threads : airmesh::threads_for(told ? strengths : std::vector<int32_t>(), allowed);
        if (with != threads) {
            llama_set_n_threads(context, with, with);
            threads = with;
        }
    }

    // Computes the tokens that follow the ones the context holds. Only the last one is asked what comes next.
    jint take(const llama_token * tokens, int32_t count) {
        const int32_t most = std::min((int32_t) llama_n_batch(context), STEP_TOKENS);
        for (int32_t done = 0; done < count;) {
            if (stop.load()) return STOPPED;
            choose_threads();
            const int32_t now = std::min(most, count - done);
            // Both lanes share the room there is, and this conversation comes first. What the other one
            // remembers goes when its place is needed and not before: most answers are far shorter
            // than they may be.
            if ((int32_t) held[lane].size() + now + held_by_others() > (int32_t) llama_n_ctx(context)) forget_others();
            llama_batch_ext_clear(batch);
            for (int32_t i = 0; i < now; ++i) {
                const int32_t index = llama_batch_ext_add_token(batch, lane, tokens[done + i]);
                if (index < 0) return FAILED;
                const llama_pos position = (llama_pos) held[lane].size() + i;
                llama_batch_ext_set_pos(batch, index, &position);
            }
            if (done + now == count) llama_batch_ext_set_output_logits(batch, now - 1, true);
            const int32_t result = llama_process(context, LLAMA_PROCESS_TYPE_DECODE, batch);
            if (result != 0) {
                // Part of it may have been taken in, and nobody knows how much.
                forget();
                return result == 2 ? STOPPED : result == 1 ? TOO_LONG : FAILED;
            }
            held[lane].insert(held[lane].end(), tokens + done, tokens + done + now);
            done += now;
        }
        return RUNNING;
    }
};

std::string text_of(JNIEnv * env, jbyteArray bytes) {
    if (bytes == nullptr) return std::string();
    const jsize length = env->GetArrayLength(bytes);
    std::string text((size_t) length, '\0');
    if (length > 0) env->GetByteArrayRegion(bytes, 0, length, reinterpret_cast<jbyte *>(&text[0]));
    return text;
}

jbyteArray bytes_of(JNIEnv * env, const char * text, size_t length) {
    jbyteArray bytes = env->NewByteArray((jsize) length);
    if (bytes != nullptr && length > 0) {
        env->SetByteArrayRegion(bytes, 0, (jsize) length, reinterpret_cast<const jbyte *>(text));
    }
    return bytes;
}

std::vector<llama_token> tokens_of(const llama_vocab * vocab, const std::string & text, bool whole, bool marks) {
    int32_t count = llama_tokenize(vocab, text.data(), (int32_t) text.size(), nullptr, 0, whole, marks);
    if (count == INT32_MIN) throw std::runtime_error("too much text");
    std::vector<llama_token> tokens((size_t) std::abs(count));
    count = llama_tokenize(vocab, text.data(), (int32_t) text.size(), tokens.data(), (int32_t) tokens.size(), whole, marks);
    if (count < 0) throw std::runtime_error("the text could not be split into tokens");
    tokens.resize((size_t) count);
    return tokens;
}

// What somebody else has written stands between two marks that nobody can type: see Turn.foreign in
// NativeModel.kt. In there, nothing is a mark of the model: "<end_of_turn>" is thirteen letters that a
// page of the internet happens to contain, and does not end anybody's turn.
const char FOREIGN_BEGINS[] = "\xEE\x80\x80";
const char FOREIGN_ENDS[] = "\xEE\x80\x81";

std::vector<llama_token> tokens_of_conversation(const llama_vocab * vocab, const std::string & text) {
    std::vector<llama_token> tokens;
    bool first = true;
    bool foreign = false;
    for (size_t at = 0; at < text.size();) {
        const size_t mark = text.find(foreign ? FOREIGN_ENDS : FOREIGN_BEGINS, at);
        const size_t end = mark == std::string::npos ? text.size() : mark;
        if (end > at) {
            const std::vector<llama_token> piece = tokens_of(vocab, text.substr(at, end - at), first, !foreign);
            tokens.insert(tokens.end(), piece.begin(), piece.end());
            first = false;
        }
        if (mark == std::string::npos) break;
        at = mark + sizeof(FOREIGN_BEGINS) - 1;
        foreign = !foreign;
    }
    return tokens;
}

// The conversation the way this model was taught to read one.
std::string written_out(const llama_model * model, const std::vector<llama_chat_message> & turns) {
    size_t room = 256;
    for (const auto & turn : turns) room += 2 * std::strlen(turn.content) + 64;
    std::vector<char> buffer(room);
    const char * own = llama_model_chat_template(model, nullptr);
    // Gemma 4 says how in a program of four hundred lines that llama.cpp only reads with a part of it
    // that this library does not bring. What that program writes for a conversation without tools,
    // pictures and thinking aloud is this.
    if (own != nullptr && std::strstr(own, "<|turn>") != nullptr && std::strstr(own, "<turn|>") != nullptr) {
        std::string text;
        text.reserve(room);
        for (const auto & turn : turns) {
            const bool model_turn = std::strcmp(turn.role, "assistant") == 0;
            text += "<|turn>";
            text += model_turn ? "model" : turn.role;
            text += "\n";
            text += turn.content;
            text += "<turn|>\n";
        }
        text += "<|turn>model\n";
        return text;
    }
    // A model that brings a way of its own that nobody knows gets the most common one.
    for (const char * way : {own, (const char *) nullptr}) {
        int32_t length = llama_chat_apply_template(way, turns.data(), turns.size(), true, buffer.data(), (int32_t) buffer.size());
        if (length > (int32_t) buffer.size()) {
            buffer.resize((size_t) length + 1);
            length = llama_chat_apply_template(way, turns.data(), turns.size(), true, buffer.data(), (int32_t) buffer.size());
        }
        if (length >= 0) return std::string(buffer.data(), (size_t) length);
    }
    throw std::runtime_error("the conversation could not be written out for the model");
}

// A model with fewer parameters than this says the same thing over and over, unless every word that it has
// just written costs it something: of what one of 360 million wrote without that, a seventh was there already.
const uint64_t SMALL = 800'000'000;

llama_sampler * chooser(const llama_model * model, float temperature, uint32_t seed) {
    const llama_vocab * vocab = llama_model_get_vocab(model);
    llama_sampler * chain = llama_sampler_chain_init(llama_sampler_chain_default_params());
    if (llama_model_n_params(model) < SMALL) {
        llama_sampler_chain_add(chain, llama_sampler_init_penalties(llama_vocab_n_tokens(vocab), 64, 1.1f, 0.0f, 0.0f));
    } else {
        // To a bigger one that does harm. What it is told of it has to say again as it is, the days and the hours
        // and the names: told of a gym on Mondays, it put it on Tuesdays in five answers out of nine, because Monday
        // stood in the line above, and in none without. It goes in circles as well now and then, but word for word.
        // So what costs it something, and more with every word, is only to say as much as a whole line once more.
        llama_sampler_chain_add(chain, llama_sampler_init_dry(vocab, 0.8f, 1.75f, 24, 1024, nullptr, 0));
    }
    if (temperature <= 0.0f) {
        llama_sampler_chain_add(chain, llama_sampler_init_greedy());
    } else {
        llama_sampler_chain_add(chain, llama_sampler_init_top_k(40));
        llama_sampler_chain_add(chain, llama_sampler_init_top_p(0.95f, 1));
        // Nothing that the model finds five times less likely than what it likes best: further down is
        // where a model that is lost for a word finds one of another language.
        llama_sampler_chain_add(chain, llama_sampler_init_min_p(0.2f, 1));
        llama_sampler_chain_add(chain, llama_sampler_init_temp(temperature));
        llama_sampler_chain_add(chain, llama_sampler_init_dist(seed));
    }
    return chain;
}

jint start(JNIEnv * env, Engine * engine, jintArray roles, jobjectArray contents, jint most, jfloat temperature,
           jbyteArray shape, jint seed, jint lane) {
    engine->end(FINISHED);
    engine->lane = lane > 0 && lane < LANES ? lane : 0;
    // An answer begins with a word of its own, and no alphabet is its home yet.
    engine->written = airmesh::Written();
    engine->prompt_tokens = 0;
    engine->reused_tokens = 0;
    engine->new_tokens = 0;

    const jsize count = env->GetArrayLength(roles);
    std::vector<jint> codes((size_t) count);
    env->GetIntArrayRegion(roles, 0, count, codes.data());
    std::vector<std::string> texts;
    texts.reserve((size_t) count);
    std::vector<llama_chat_message> turns;
    for (jsize i = 0; i < count; ++i) {
        auto bytes = (jbyteArray) env->GetObjectArrayElement(contents, i);
        texts.push_back(text_of(env, bytes));
        env->DeleteLocalRef(bytes);
        turns.push_back({codes[(size_t) i] == 0 ? "system" : codes[(size_t) i] == 1 ? "user" : "assistant", texts.back().c_str()});
    }

    const std::string prompt = written_out(engine->model, turns);
    const std::vector<llama_token> tokens = tokens_of_conversation(engine->vocab, prompt);
    const int32_t room = (int32_t) llama_n_ctx(engine->context);
    engine->prompt_tokens = (int32_t) tokens.size();
    if (tokens.empty() || engine->prompt_tokens + 8 > room) return engine->outcome = TOO_LONG;
    engine->left = std::min((int32_t) most, room - engine->prompt_tokens);

    std::vector<llama_token> & held = engine->held[engine->lane];
    size_t same = 0;
    while (same < held.size() && same < tokens.size() && held[same] == tokens[same]) ++same;
    // The last token has to be computed in any case, because what follows it is the question.
    if (same == tokens.size()) --same;
    if (same < held.size()) {
        if (llama_memory_seq_rm(llama_get_memory(engine->context), engine->lane, (llama_pos) same, -1)) {
            held.resize(same);
        } else {
            engine->forget();
            same = 0;
        }
    }
    engine->reused_tokens = (int32_t) same;

    const jint taken = engine->take(tokens.data() + same, (int32_t) (tokens.size() - same));
    if (taken != RUNNING) return engine->outcome = taken;

    const std::string grammar = text_of(env, shape);
    if (!grammar.empty()) {
        engine->shape = llama_sampler_init_grammar(engine->vocab, grammar.c_str(), "root");
        if (engine->shape == nullptr) return engine->outcome = BAD_SHAPE;
    }
    engine->sampler = chooser(engine->model, temperature, (uint32_t) seed);
    engine->ready = true;
    return engine->outcome = RUNNING;
}

jbyteArray next(JNIEnv * env, Engine * engine) {
    if (!engine->ready) return nullptr;
    if (engine->stop.load()) {
        engine->end(STOPPED);
        return nullptr;
    }
    if (engine->left <= 0) {
        engine->end(CUT_OFF);
        return nullptr;
    }
    const llama_token token = engine->choose();
    if (llama_vocab_is_eog(engine->vocab, token)) {
        engine->end(FINISHED);
        return nullptr;
    }
    char piece[512];
    int32_t length = llama_token_to_piece(engine->vocab, token, piece, sizeof(piece), 0, false);
    if (length < 0) length = 0;
    --engine->left;
    ++engine->new_tokens;
    if (engine->left > 0) {
        const jint taken = engine->take(&token, 1);
        if (taken != RUNNING) engine->end(taken == TOO_LONG ? CUT_OFF : taken);
    }
    return bytes_of(env, piece, (size_t) length);
}

}  // namespace

extern "C" {

JNIEXPORT jlong JNICALL Java_com_airmesh_llm_Jni_open(JNIEnv * env, jclass, jbyteArray path, jint tokens, jint threads) {
    try {
        std::call_once(g_started, [] {
            llama_log_set(on_log, nullptr);
            llama_backend_init();
        });
        remember("");
        auto engine = new Engine();
        llama_model_params how = llama_model_default_params();
        how.n_gpu_layers = 0;
        engine->model = llama_model_load_from_file(text_of(env, path).c_str(), how);
        if (engine->model == nullptr) {
            delete engine;
            return 0;
        }
        if (!llama_model_has_decoder(engine->model)) {
            remember("this model cannot write");
            delete engine;
            return 0;
        }
        const int32_t trained = llama_model_n_ctx_train(engine->model);
        int32_t room = tokens > 0 ? tokens : trained;
        if (trained > 0 && room > trained) room = trained;
        llama_context_params with = llama_context_default_params();
        with.n_ctx = (uint32_t) room;
        // Two conversations in the room of one: see Engine::held.
        with.n_seq_max = LANES;
        with.kv_unified = true;
        with.n_batch = (uint32_t) std::min(room, 512);
        with.n_ubatch = with.n_batch;
        // How many it really are is chosen before every step: see Engine::choose_threads.
        with.n_threads = std::max(1, threads);
        with.n_threads_batch = with.n_threads;
        with.no_perf = true;
        engine->context = llama_init_from_model(engine->model, with);
        if (engine->context == nullptr) {
            delete engine;
            return 0;
        }
        engine->told_threads = threads;
        engine->threads = with.n_threads;
        if (threads <= 0) engine->strengths = airmesh::strengths_of_cores();
        engine->choose_threads();
        engine->vocab = llama_model_get_vocab(engine->model);
        engine->read_alphabets();
        engine->batch = llama_batch_ext_init(engine->context);
        llama_set_abort_callback(engine->context, [](void * data) { return static_cast<Engine *>(data)->stop.load(); }, engine);
        return reinterpret_cast<jlong>(engine);
    } catch (const std::exception & error) {
        remember(error.what());
        return 0;
    }
}

JNIEXPORT void JNICALL Java_com_airmesh_llm_Jni_close(JNIEnv *, jclass, jlong handle) {
    delete reinterpret_cast<Engine *>(handle);
}

JNIEXPORT jbyteArray JNICALL Java_com_airmesh_llm_Jni_error(JNIEnv * env, jclass) {
    std::lock_guard<std::mutex> guard(g_error_lock);
    return bytes_of(env, g_error.data(), g_error.size());
}

// What this build of the library makes use of in a processor, in the words of llama.cpp.
JNIEXPORT jbyteArray JNICALL Java_com_airmesh_llm_Jni_built(JNIEnv * env, jclass) {
    const char * text = llama_print_system_info();
    return bytes_of(env, text, strlen(text));
}

JNIEXPORT jbyteArray JNICALL Java_com_airmesh_llm_Jni_describe(JNIEnv * env, jclass, jlong handle) {
    char text[256];
    const int32_t length = llama_model_desc(reinterpret_cast<Engine *>(handle)->model, text, sizeof(text));
    return bytes_of(env, text, (size_t) std::max(0, std::min(length, (int32_t) sizeof(text) - 1)));
}

// The way the model wants a conversation written out, in its own notation. Nothing when it does not say.
JNIEXPORT jbyteArray JNICALL Java_com_airmesh_llm_Jni_template(JNIEnv * env, jclass, jlong handle) {
    const char * text = llama_model_chat_template(reinterpret_cast<Engine *>(handle)->model, nullptr);
    return bytes_of(env, text == nullptr ? "" : text, text == nullptr ? 0 : std::strlen(text));
}

JNIEXPORT jint JNICALL Java_com_airmesh_llm_Jni_fact(JNIEnv *, jclass, jlong handle, jint which) {
    auto engine = reinterpret_cast<Engine *>(handle);
    switch (which) {
        case CONTEXT_TOKENS: return (jint) llama_n_ctx(engine->context);
        case PROMPT_TOKENS: return engine->prompt_tokens;
        case REUSED_TOKENS: return engine->reused_tokens;
        case NEW_TOKENS: return engine->new_tokens;
        case OUTCOME: return engine->outcome;
        case TRAINED_TOKENS: return llama_model_n_ctx_train(engine->model);
        case THREADS: return engine->threads;
        case CORES: return engine->cores;
        default: return 0;
    }
}

// With how many threads a model would compute on cores that are so strong, when it may use these of them.
JNIEXPORT jint JNICALL Java_com_airmesh_llm_Jni_threads(JNIEnv * env, jclass, jintArray strengths, jbooleanArray allowed) {
    std::vector<jint> strong((size_t) env->GetArrayLength(strengths));
    if (!strong.empty()) env->GetIntArrayRegion(strengths, 0, (jsize) strong.size(), strong.data());
    std::vector<jboolean> may((size_t) env->GetArrayLength(allowed));
    if (!may.empty()) env->GetBooleanArrayRegion(allowed, 0, (jsize) may.size(), may.data());
    std::vector<bool> cores(may.size());
    for (size_t core = 0; core < may.size(); ++core) cores[core] = may[core] == JNI_TRUE;
    return airmesh::threads_for(std::vector<int32_t>(strong.begin(), strong.end()), cores);
}

// Where in a text the first letter stands that makes a word of two alphabets, counted in characters. -1 if there is none.
JNIEXPORT jint JNICALL Java_com_airmesh_llm_Jni_strange(JNIEnv * env, jclass, jbyteArray text) {
    const std::string given = text_of(env, text);
    const std::string scripts = airmesh::scripts_of(given.data(), given.size());
    airmesh::WordEnd end;
    for (size_t i = 0; i < scripts.size(); ++i) if (!end.take((uint8_t) scripts[i])) return (jint) i;
    return -1;
}

// Which of some pieces could come after a text, if they were all that a model could write and `logits` what it makes of each.
JNIEXPORT jbooleanArray JNICALL Java_com_airmesh_llm_Jni_follows(JNIEnv * env, jclass, jbyteArray text, jobjectArray pieces, jfloatArray logits) {
    const std::string given = text_of(env, text);
    const std::string before = airmesh::scripts_of(given.data(), given.size());
    airmesh::Written written;
    written.take(before.data(), before.size());

    const jsize count = env->GetArrayLength(pieces);
    std::vector<std::string> scripts((size_t) count);
    std::vector<uint8_t> begins((size_t) count);
    for (jsize i = 0; i < count; ++i) {
        auto bytes = (jbyteArray) env->GetObjectArrayElement(pieces, i);
        const std::string piece = text_of(env, bytes);
        env->DeleteLocalRef(bytes);
        scripts[(size_t) i] = airmesh::scripts_of(piece.data(), piece.size());
        begins[(size_t) i] = airmesh::begin_of(scripts[(size_t) i].data(), scripts[(size_t) i].size());
    }
    std::vector<jfloat> made((size_t) count);
    env->GetFloatArrayRegion(logits, 0, count, made.data());
    float shares[256];
    airmesh::shares_of(made.data(), begins.data(), begins.size(), shares);

    std::vector<jboolean> may((size_t) count);
    for (size_t i = 0; i < (size_t) count; ++i) {
        const bool lets = written.lets(scripts[i].data(), scripts[i].size(), begins[i], [&]() -> const float * { return shares; });
        may[i] = lets ? JNI_TRUE : JNI_FALSE;
    }
    jbooleanArray result = env->NewBooleanArray(count);
    env->SetBooleanArrayRegion(result, 0, count, may.data());
    return result;
}

JNIEXPORT jint JNICALL Java_com_airmesh_llm_Jni_count(JNIEnv * env, jclass, jlong handle, jbyteArray text) {
    try {
        return (jint) tokens_of(reinterpret_cast<Engine *>(handle)->vocab, text_of(env, text), false, false).size();
    } catch (const std::exception & error) {
        remember(error.what());
        return -1;
    }
}

JNIEXPORT void JNICALL Java_com_airmesh_llm_Jni_stop(JNIEnv *, jclass, jlong handle, jboolean stop) {
    reinterpret_cast<Engine *>(handle)->stop.store(stop == JNI_TRUE);
}

JNIEXPORT jint JNICALL Java_com_airmesh_llm_Jni_start(
        JNIEnv * env, jclass, jlong handle, jintArray roles, jobjectArray contents, jint most, jfloat temperature,
        jbyteArray shape, jint seed, jint lane) {
    auto engine = reinterpret_cast<Engine *>(handle);
    try {
        return start(env, engine, roles, contents, most, temperature, shape, seed, lane);
    } catch (const std::exception & error) {
        remember(error.what());
        engine->forget();
        engine->end(FAILED);
        return FAILED;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_airmesh_llm_Jni_next(JNIEnv * env, jclass, jlong handle) {
    auto engine = reinterpret_cast<Engine *>(handle);
    try {
        return next(env, engine);
    } catch (const std::exception & error) {
        remember(error.what());
        engine->forget();
        engine->end(FAILED);
        return nullptr;
    }
}

}  // extern "C"
