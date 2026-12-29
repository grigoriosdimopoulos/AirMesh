// With how many threads a model computes on this machine, right now.
//
// The threads of llama.cpp wait for each other at every step of a computation, and they wait without
// resting. So one thread that has no core of its own holds all the others up while they burn their
// cores for nothing: with four threads on four busy cores, an answer took fifty times as long as with
// one. And how many cores there are for an app is not a fact about the phone. Android leaves an app
// whose screen is off, or that is not the one in front, only some of the cores, often the small ones,
// and a phone that has become hot switches cores off. So the question is asked again and again while
// the model computes, and never answered once for a phone.

#pragma once

#include <algorithm>
#include <cstdint>
#include <cstdio>
#include <vector>

#if defined(__linux__)
#include <sched.h>
#include <unistd.h>
#endif

namespace airmesh {

// No more than this, however many cores there are: beyond it the memory is what holds a phone up.
const int32_t MOST_THREADS = 4;

// How much each core of this machine gets done compared to the others, by its number. Zero for a core
// that does not tell, and nothing at all when the machine does not tell.
inline std::vector<int32_t> strengths_of_cores() {
    std::vector<int32_t> strengths;
#if defined(__linux__)
    const long cores = sysconf(_SC_NPROCESSORS_CONF);
    if (cores <= 0 || cores > 4096) return strengths;
    // How much a core gets done says more than how fast its clock ticks: the small cores of many
    // phones tick nearly as fast as the big ones and do a third of the work.
    for (const char * what : {"cpu_capacity", "cpufreq/cpuinfo_max_freq"}) {
        strengths.assign((size_t) cores, 0);
        bool any = false;
        for (long core = 0; core < cores; ++core) {
            char path[96];
            std::snprintf(path, sizeof(path), "/sys/devices/system/cpu/cpu%ld/%s", core, what);
            FILE * file = std::fopen(path, "r");
            if (file == nullptr) continue;
            long long value = 0;
            if (std::fscanf(file, "%lld", &value) == 1 && value > 0) {
                strengths[(size_t) core] = (int32_t) std::min(value, (long long) INT32_MAX);
                any = true;
            }
            std::fclose(file);
        }
        if (any) return strengths;
    }
    strengths.clear();
#endif
    return strengths;
}

// Which cores the thread that asks may use right now, by their numbers. Nothing when nobody tells.
inline std::vector<bool> cores_for_now() {
    std::vector<bool> allowed;
#if defined(__linux__)
    cpu_set_t set;
    CPU_ZERO(&set);
    if (sched_getaffinity(0, sizeof(set), &set) != 0) return allowed;
    int last = -1;
    for (int core = 0; core < CPU_SETSIZE; ++core) {
        if (CPU_ISSET(core, &set)) last = core;
    }
    allowed.assign((size_t) (last + 1), false);
    for (int core = 0; core <= last; ++core) allowed[(size_t) core] = CPU_ISSET(core, &set) != 0;
#endif
    return allowed;
}

// With how many threads to compute when these cores may be used and are this strong.
//
// Every thread gets an equal share of the work, so all of them are as fast as the weakest core that
// one of them runs on: as many threads as make the most of that, on the strongest cores there are.
// Two cores are left to the screen, the radio and everything else, because a thread of the model that
// has to share its core is worse than a thread less.
inline int32_t threads_for(const std::vector<int32_t> & strengths, const std::vector<bool> & allowed, int32_t most = MOST_THREADS) {
    std::vector<int32_t> mine;
    bool known = true;
    for (size_t core = 0; core < allowed.size(); ++core) {
        if (!allowed[core]) continue;
        const int32_t strength = core < strengths.size() ? strengths[core] : 0;
        if (strength <= 0) known = false;
        mine.push_back(strength);
    }
    const int32_t count = (int32_t) mine.size();
    const int32_t top = std::max(1, std::min(most, count - 2));
    if (!known) return top;
    std::sort(mine.begin(), mine.end(), [](int32_t one, int32_t other) { return one > other; });
    int32_t best = 1;
    for (int32_t threads = 2; threads <= top; ++threads) {
        if ((int64_t) threads * mine[(size_t) threads - 1] > (int64_t) best * mine[(size_t) best - 1]) best = threads;
    }
    return best;
}

// With how many threads to compute on this machine right now. Zero when the machine does not tell
// which cores there are.
inline int32_t threads_for_now(const std::vector<int32_t> & strengths) {
    const std::vector<bool> allowed = cores_for_now();
    if (allowed.empty()) return 0;
    return threads_for(strengths, allowed);
}

}  // namespace airmesh
