// Keeps an answer in its alphabet.
//
// A small model that knows a hundred languages reaches into the wrong one now and then: where it does
// not find the Greek word for something at once, it goes on in Thai or in Cyrillic in the middle of a
// word, or puts the Turkish or the Russian word there. Two things are kept from it.
//
// A word that changes its alphabet in the middle. No language has such words, so no answer is the worse
// for not being allowed to write them.
//
// And a word in another alphabet than most of the answer is in, unless the model is sure that it wants
// one: when it quotes, translates, writes a name or a piece of a program, nearly everything that it
// could write next is in that alphabet. When it is merely lost, a little of everything is, or the word
// it was looking for is there as well. See `shares_of`, `SURE` and `NOT_HERE`.
//
// What comes out instead is the next best thing that the model wanted to say, and that is nearly
// always the word it meant.
//
// What stays allowed, because people do write it:
// - Latin letters next to the letters of languages that leave no room between their words, like
//   Chinese, Japanese or Thai: "用Python写".
// - One Greek letter next to Latin letters or next to those, as in units and formulas: "μm", "kΩ",
//   "sinθ", "Δx", "α線".

#pragma once

#include <cmath>
#include <cstddef>
#include <cstdint>
#include <string>

namespace airmesh {

// What a character is, as far as this is concerned. Whatever has no alphabet ends a word.
enum Script : uint8_t {
    NO_LETTER = 0,
    LATIN = 1,
    // A Greek letter without an accent, which may stand for a number or a unit.
    GREEK = 2,
    CYRILLIC = 3,
    ARMENIAN = 4,
    HEBREW = 5,
    ARABIC = 6,
    GEORGIAN = 7,
    ETHIOPIC = 8,
    // A Greek letter that only a word has: with an accent, or one that went out of use.
    GREEK_OF_A_WORD = 9,
    // The alphabets of India, one for every block of 128 characters from Devanagari to Sinhala.
    INDIA = 16,
    // From here on: written without room between the words.
    UNSPACED = 64,
    THAI = 64,
    LAO = 65,
    TIBETAN = 66,
    MYANMAR = 67,
    KHMER = 68,
    // What China, Japan and Korea write with goes together in one word.
    EAST = 69,
};

inline uint8_t script_of(uint32_t c) {
    if (c < 0x80) return ((c | 0x20) >= 'a' && (c | 0x20) <= 'z') ? LATIN : NO_LETTER;
    if (c < 0x250) return (c == 0xAA || c == 0xBA || (c >= 0xC0 && c != 0xD7 && c != 0xF7)) ? LATIN : NO_LETTER;
    if (c < 0x370) return NO_LETTER;  // Sounds and accents on their own.
    if (c < 0x400) {
        if (c == 0x37E || c == 0x387 || c == 0x375 || c == 0x384 || c == 0x385 || c == 0x3F6) return NO_LETTER;
        const bool plain = (c >= 0x391 && c <= 0x3A9) || (c >= 0x3B1 && c <= 0x3C9) || c == 0x3D1 || c == 0x3D5 || c == 0x3D6 ||
                           c == 0x3F0 || c == 0x3F1 || c == 0x3F5;
        return plain ? GREEK : GREEK_OF_A_WORD;
    }
    if (c < 0x530) return (c >= 0x482 && c <= 0x489) ? NO_LETTER : CYRILLIC;
    if (c < 0x590) return ARMENIAN;
    if (c < 0x600) return (c >= 0x5D0 && c <= 0x5F2) ? HEBREW : NO_LETTER;
    if (c < 0x700) return ((c >= 0x620 && c <= 0x64A) || (c >= 0x66E && c <= 0x6D3) || (c >= 0x6FA && c <= 0x6FF)) ? ARABIC : NO_LETTER;
    if (c < 0x750) return NO_LETTER;
    if (c < 0x780) return ARABIC;
    if (c < 0x900) return (c >= 0x8A0) ? ARABIC : NO_LETTER;
    if (c < 0xE00) return (uint8_t) (INDIA + (c - 0x900) / 0x80);
    if (c < 0xE80) return (c <= 0xE2E || c == 0xE32 || c == 0xE33 || (c >= 0xE40 && c <= 0xE46)) ? THAI : NO_LETTER;
    if (c < 0xF00) return LAO;
    if (c < 0x1000) return (c >= 0xF40 && c <= 0xF6C) ? TIBETAN : NO_LETTER;
    if (c < 0x10A0) return (c <= 0x102A || (c >= 0x1050 && c <= 0x1055)) ? MYANMAR : NO_LETTER;
    if (c < 0x1100) return GEORGIAN;
    if (c < 0x1200) return EAST;  // The parts that Korean letters are made of.
    if (c < 0x1380) return ETHIOPIC;
    if (c >= 0x1780 && c < 0x17B4) return KHMER;
    if (c >= 0x1C80 && c < 0x1C90) return CYRILLIC;
    if (c >= 0x1C90 && c < 0x1CC0) return GEORGIAN;
    if (c >= 0x1E00 && c < 0x1F00) return LATIN;
    if (c >= 0x1F00 && c < 0x2000) return (c == 0x1FBD || (c >= 0x1FBF && c <= 0x1FC1) || (c >= 0x1FCD && c <= 0x1FCF) ||
                                           (c >= 0x1FDD && c <= 0x1FDF) || (c >= 0x1FED && c <= 0x1FEF) || c >= 0x1FFD) ? NO_LETTER : GREEK_OF_A_WORD;
    if (c >= 0x2C60 && c < 0x2C80) return LATIN;
    if (c >= 0x2D00 && c < 0x2D30) return GEORGIAN;
    if (c >= 0x2DE0 && c < 0x2E00) return CYRILLIC;
    if (c >= 0x3040 && c < 0x3100) return (c == 0x30FB || c == 0x30A0) ? NO_LETTER : EAST;
    if (c >= 0x3400 && c < 0x4DC0) return EAST;
    if (c >= 0x4E00 && c < 0xA000) return EAST;
    if (c >= 0xA640 && c < 0xA6A0) return CYRILLIC;
    if (c >= 0xA720 && c < 0xA800) return LATIN;
    if (c >= 0xAC00 && c < 0xD7B0) return EAST;
    if (c >= 0xF900 && c < 0xFB00) return EAST;
    if (c >= 0xFB1D && c < 0xFB50) return HEBREW;
    if (c >= 0xFB50 && c < 0xFE00) return ARABIC;
    if (c >= 0xFE70 && c < 0xFF00) return ARABIC;
    if (c >= 0xFF21 && c <= 0xFF5A) return (c <= 0xFF3A || c >= 0xFF41) ? LATIN : NO_LETTER;
    if (c >= 0xFF66 && c < 0xFFA0) return EAST;
    if (c >= 0x20000 && c < 0x32000) return EAST;
    return NO_LETTER;
}

// A letter that only a Greek word has is a Greek letter all the same.
inline uint8_t alphabet_of(uint8_t script) {
    return script == GREEK_OF_A_WORD ? (uint8_t) GREEK : script;
}

// A word in another alphabet than most of the answer is in is written when at least this much of what
// the model could write next is in that alphabet: when it is more likely than not that it means it.
const float SURE = 0.5f;

// And when less than this much of it is in the alphabet of the answer, unless the word is Latin or Greek.
// Asked for a Russian word in the middle of a Greek answer, a model does not think of a Greek one: those
// get a hundredth at most. Where it slips, the Greek word that it was looking for has a tenth or more, and
// still a Korean one was written once in a while: "τα εξής 사항". Latin words stand in answers of every
// language, and often enough either would do: "το laptop", "ο υπολογιστής".
const float NOT_HERE = 0.05f;

// How much of what a model could write next begins in which alphabet: `logits` are what it makes of
// every token, `begins` the alphabet of the first letter of each. `shares` gets 256 numbers that add up
// to one, of which the one for no letter is nothing: what is no word is not counted.
inline void shares_of(const float * logits, const uint8_t * begins, size_t count, float * shares) {
    float top = 0.0f;
    bool any = false;
    for (size_t i = 0; i < count; ++i) {
        if (begins[i] == NO_LETTER || (any && logits[i] <= top)) continue;
        top = logits[i];
        any = true;
    }
    double sums[256] = {};
    double all = 0.0;
    for (size_t i = 0; i < count; ++i) {
        if (begins[i] == NO_LETTER) continue;
        const double weight = std::exp((double) (logits[i] - top));
        sums[begins[i]] += weight;
        all += weight;
    }
    for (size_t script = 0; script < 256; ++script) shares[script] = all > 0.0 ? (float) (sums[script] / all) : 0.0f;
}

// The alphabets of the characters of a text, one for each. Bytes that are no character end a word:
// what is not known is nothing to forbid.
inline std::string scripts_of(const char * text, size_t length) {
    std::string scripts;
    scripts.reserve(length);
    size_t i = 0;
    while (i < length) {
        const auto first = (unsigned char) text[i];
        const size_t more = first < 0x80 ? 0 : (first & 0xE0) == 0xC0 ? 1 : (first & 0xF0) == 0xE0 ? 2 : (first & 0xF8) == 0xF0 ? 3 : SIZE_MAX;
        bool whole = more != SIZE_MAX && i + more < length;
        uint32_t c = more == 0 ? first : first & (0x3Fu >> more);
        for (size_t k = 1; whole && k <= more; ++k) {
            const auto next = (unsigned char) text[i + k];
            if ((next & 0xC0) != 0x80) whole = false;
            c = (c << 6) | (next & 0x3F);
        }
        scripts.push_back((char) (whole ? script_of(c) : NO_LETTER));
        i += whole ? more + 1 : 1;
    }
    return scripts;
}

// The end of what was written, as far as the next letter depends on it.
struct WordEnd {
    // The alphabet of the letters at the very end. None when it does not end in the middle of a word.
    uint8_t script = NO_LETTER;
    // Those letters are one Greek letter that could be a sign.
    bool sign = false;
    // Before them, in the same word, there are letters of another alphabet that they only stand next to as a sign.
    bool joined = false;

    // Takes one more character. False if no language has a word that goes on like this.
    bool take(uint8_t next) {
        if (next == NO_LETTER) {
            *this = WordEnd();
            return true;
        }
        const uint8_t alphabet = alphabet_of(next);
        if (script == NO_LETTER) {
            script = alphabet;
            sign = next == GREEK;
            joined = false;
            return true;
        }
        if (alphabet == script) {
            // A second Greek letter: then the first one was no sign, and this is a word in two alphabets.
            if (script == GREEK && joined) return false;
            sign = false;
            return true;
        }
        // Latin letters stand right next to what is written without room between the words.
        if ((script == LATIN && alphabet >= UNSPACED) || (alphabet == LATIN && script >= UNSPACED)) {
            script = alphabet;
            sign = false;
            joined = false;
            return true;
        }
        // And one Greek letter stands next to either of them: "μm", "kΩ", "sinθ".
        const uint8_t other = script == GREEK ? alphabet : alphabet == GREEK ? script : (uint8_t) NO_LETTER;
        if (other != LATIN && other < UNSPACED) return false;
        if (script == GREEK ? !sign : next != GREEK) return false;
        script = alphabet;
        sign = alphabet == GREEK;
        joined = true;
        return true;
    }

    // Takes a piece of text, given as the alphabets of its characters. False at the first that does not fit.
    bool take(const char * scripts, size_t length) {
        for (size_t i = 0; i < length; ++i) if (!take((uint8_t) scripts[i])) return false;
        return true;
    }
};

// The alphabet of the first letter of a piece of text, given as the alphabets of its characters.
inline uint8_t begin_of(const char * scripts, size_t length) {
    for (size_t i = 0; i < length; ++i) if ((uint8_t) scripts[i] != NO_LETTER) return alphabet_of((uint8_t) scripts[i]);
    return NO_LETTER;
}

// What was written of an answer so far, as far as what may follow depends on it.
struct Written {
    // How its last word ends.
    WordEnd word;
    // How many letters of which alphabet it has, and the one it has the most of: there it is at home.
    uint32_t letters[256] = {};
    uint8_t home = NO_LETTER;

    // Takes a piece of text, given as the alphabets of its characters.
    void take(const char * scripts, size_t length) {
        for (size_t i = 0; i < length; ++i) {
            word.take((uint8_t) scripts[i]);
            const uint8_t alphabet = alphabet_of((uint8_t) scripts[i]);
            // What is no letter is never counted, so whatever comes first is at home.
            if (alphabet != NO_LETTER && ++letters[alphabet] > letters[home]) home = alphabet;
        }
    }

    // Whether a piece could come next: `scripts` are the alphabets of its characters, `begin` the one of
    // its first letter. `shares` gives what `shares_of` counts, and is only asked when that decides it,
    // because counting takes time.
    template <typename Shares>
    bool lets(const char * scripts, size_t length, uint8_t begin, Shares && shares) const {
        WordEnd end = word;
        if (!end.take(scripts, length)) return false;
        if (begin == NO_LETTER || begin == home || home == NO_LETTER) return true;
        const float * of = shares();
        if (of[begin] < SURE) return false;
        return begin == LATIN || begin == GREEK || of[home] < NOT_HERE;
    }
};

}  // namespace airmesh
