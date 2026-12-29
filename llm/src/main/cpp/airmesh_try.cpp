// The part of the app that computes, as a program: it reads a model, asks it a question that every
// model knows the answer to, and then says how fast it reads and writes on this machine.
//
// It is there to try the libraries of the app where there is a processor like the ones in phones, but
// no Android around it: see .github/workflows/build.yml. The app does not contain it.
//
//     airmesh_try <model.gguf> <threads, or 0 for as many as fit> [<tokens to write for the speed, or 0 for no such trial>]

#include <algorithm>
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <stdexcept>
#include <string>
#include <thread>
#include <vector>

#include "llama.h"

#include "airmesh_threads.h"

namespace {

const char * QUESTION = "What is the capital of France? Answer in one short sentence.";

// About as much as a helper is given with its part of a task.
const char * TASK =
    "You are one of several helpers who work on a task together. This is the task as a whole: "
    "Plan a trip of four days to the island of Naxos in June for two people who like walking, swimming and good food, "
    "who arrive by ferry from Piraeus on a Thursday afternoon and leave on Monday morning, and who do not want to rent a car. "
    "The others take care of where to stay, of the ferries and of what it all costs. "
    "Your part of it is the following: Write a plan for each of the four days with walks that start from a village "
    "which the bus goes to, a beach for the afternoon, and a place to eat in the evening, and say for each walk how long "
    "it takes, how hard it is and what there is to see on the way, such as the marble quarries, the old towers and the "
    "small churches between the olive trees. Keep in mind that the bus does not go often, that it is hot at noon, and "
    "that the two want to be back in the town of Naxos every evening. Write it as a list with one entry for each day, "
    "and add a short paragraph at the end about what to pack.";

double seconds_since(std::chrono::steady_clock::time_point begin) {
    return std::chrono::duration<double>(std::chrono::steady_clock::now() - begin).count();
}

struct Trial {
    llama_model * model;
    llama_context * context;
    const llama_vocab * vocab;
    llama_batch_ext * batch;
    llama_pos held = 0;
    // The same as in the app: see Engine::choose_threads in airmesh_llm.cpp.
    int32_t told_threads = 0;
    int32_t threads = 0;
    int32_t cores = 0;
    std::vector<int32_t> strengths;
    // So many tokens are read in one go.
    int32_t step = 128;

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

    // The question the way this model was taught to read one, in tokens.
    std::vector<llama_token> asked(const char * question) const {
        const llama_chat_message turn{"user", question};
        std::vector<char> buffer(4 * std::strlen(question) + 512);
        const int32_t length = llama_chat_apply_template(
            llama_model_chat_template(model, nullptr), &turn, 1, true, buffer.data(), (int32_t) buffer.size());
        if (length < 0 || length > (int32_t) buffer.size()) throw std::runtime_error("the question could not be written out for the model");
        std::vector<llama_token> tokens((size_t) length + 16);
        const int32_t count = llama_tokenize(vocab, buffer.data(), length, tokens.data(), (int32_t) tokens.size(), true, true);
        if (count <= 0) throw std::runtime_error("the question could not be split into tokens");
        tokens.resize((size_t) count);
        return tokens;
    }

    void read(const llama_token * tokens, int32_t count) {
        const int32_t most = std::min((int32_t) llama_n_batch(context), step);
        for (int32_t done = 0; done < count;) {
            choose_threads();
            const int32_t now = std::min(most, count - done);
            llama_batch_ext_clear(batch);
            for (int32_t i = 0; i < now; ++i) {
                const int32_t index = llama_batch_ext_add_token(batch, 0, tokens[done + i]);
                if (index < 0) throw std::runtime_error("the tokens do not fit");
                const llama_pos position = held + i;
                llama_batch_ext_set_pos(batch, index, &position);
            }
            if (done + now == count) llama_batch_ext_set_output_logits(batch, now - 1, true);
            if (llama_process(context, LLAMA_PROCESS_TYPE_DECODE, batch) != 0) throw std::runtime_error("the model could not compute");
            held += now;
            done += now;
        }
    }

    // What the model finds most likely to come next: the same on every machine that computes right.
    llama_token next() const {
        const float * logits = llama_get_logits_ith(context, -1);
        if (logits == nullptr) throw std::runtime_error("the model has nothing to choose from");
        const int32_t count = llama_vocab_n_tokens(vocab);
        int32_t best = 0;
        for (int32_t i = 1; i < count; ++i) {
            if (logits[i] > logits[best]) best = i;
        }
        return best;
    }

    // Lets the model read the question and write up to so many tokens. Returns how many it read and wrote.
    std::pair<int32_t, int32_t> answer(const char * question, int32_t most, std::string & text, double & reading, double & writing) {
        llama_memory_clear(llama_get_memory(context), true);
        held = 0;
        const std::vector<llama_token> tokens = asked(question);
        auto begin = std::chrono::steady_clock::now();
        read(tokens.data(), (int32_t) tokens.size());
        reading = seconds_since(begin);
        begin = std::chrono::steady_clock::now();
        int32_t written = 0;
        while (written < most) {
            const llama_token token = next();
            if (llama_vocab_is_eog(vocab, token)) break;
            char piece[512];
            const int32_t length = llama_token_to_piece(vocab, token, piece, sizeof(piece), 0, false);
            if (length > 0) text.append(piece, (size_t) length);
            ++written;
            read(&token, 1);
        }
        writing = seconds_since(begin);
        return {(int32_t) tokens.size(), written};
    }
};

}  // namespace

int main(int argc, char ** argv) {
    if (argc < 3) {
        std::fprintf(stderr, "usage: %s <model.gguf> <threads, or 0> [<tokens to write for the speed>]\n", argv[0]);
        return 2;
    }
    const int threads = std::max(0, std::atoi(argv[2]));
    const int most = argc > 3 ? std::atoi(argv[3]) : 96;
    // Only to find out what a step should be: so many tokens are read in one go.
    const int step = argc > 4 ? std::max(1, std::atoi(argv[4])) : 128;
    // Whoever reads along gets every line when it is written, and not all of them at the end.
    std::setvbuf(stdout, nullptr, _IOLBF, 0);
    try {
        llama_log_set([](enum ggml_log_level level, const char * text, void *) {
            if (level == GGML_LOG_LEVEL_ERROR) std::fputs(text, stderr);
        }, nullptr);
        llama_backend_init();
        std::printf("BUILT WITH %s\n", llama_print_system_info());

        llama_model_params how = llama_model_default_params();
        how.n_gpu_layers = 0;
        Trial trial{};
        trial.model = llama_model_load_from_file(argv[1], how);
        if (trial.model == nullptr) throw std::runtime_error("the model could not be read");
        llama_context_params with = llama_context_default_params();
        with.n_ctx = 2048;
        with.n_batch = 512;
        with.n_ubatch = 512;
        with.n_threads = std::max(1, threads);
        with.n_threads_batch = with.n_threads;
        with.no_perf = true;
        trial.context = llama_init_from_model(trial.model, with);
        if (trial.context == nullptr) throw std::runtime_error("there is no room for the model");
        trial.vocab = llama_model_get_vocab(trial.model);
        trial.batch = llama_batch_ext_init(trial.context);
        trial.told_threads = threads;
        trial.threads = with.n_threads;
        trial.step = step;
        if (threads <= 0) {
            trial.strengths = airmesh::strengths_of_cores();
            trial.choose_threads();
            std::string strong;
            for (const int32_t strength : trial.strengths) strong += (strong.empty() ? "" : " ") + std::to_string(strength);
            std::printf("THREADS %d on the %d cores it may use, which are this strong: %s\n",
                        trial.threads, trial.cores, strong.empty() ? "nobody tells" : strong.c_str());
        }

        std::string text;
        double reading = 0, writing = 0;
        trial.answer(QUESTION, 24, text, reading, writing);
        std::replace(text.begin(), text.end(), '\n', ' ');
        std::printf("ANSWER %s\n", text.c_str());

        if (most > 0) {
            double read_best = 0, write_best = 0;
            std::pair<int32_t, int32_t> counts{0, 0};
            for (int round = 0; round < 3; ++round) {
                text.clear();
                counts = trial.answer(TASK, most, text, reading, writing);
                if (counts.second < 2) throw std::runtime_error("the model wrote next to nothing");
                read_best = std::max(read_best, counts.first / reading);
                // The first token comes with the reading.
                write_best = std::max(write_best, counts.second / writing);
            }
            std::printf("SPEED threads=%d reads %.1f tokens/s, writes %.1f tokens/s (best of 3, %d read, %d written)\n",
                        trial.threads, read_best, write_best, counts.first, counts.second);
        }
        llama_batch_ext_free(trial.batch);
        llama_free(trial.context);
        llama_model_free(trial.model);
        std::fflush(stdout);
        return 0;
    } catch (const std::exception & error) {
        std::fprintf(stderr, "airmesh_try: %s\n", error.what());
        return 1;
    }
}
