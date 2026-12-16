package com.clevertap.perf.host;

/**
 * TEST-ONLY "planted regression" for the candidateSlow build. It proves the gate catches a
 * known regression: candidateSlow is the candidate build plus this fixed amount of CPU work in
 * Application.onCreate, so the gate MUST report it as slower, every time.
 *
 * It is a fixed number of loop iterations (fixed work), not a sleep: a sleep adds time but zero
 * CPU instructions, so it could not test an instruction-count gate. The result goes into a
 * volatile field so R8 cannot remove the loop as dead code.
 */
final class Planted {
    static final int ITERATIONS = 2_000_000;
    static volatile long sink;

    private Planted() {
    }

    static void work() {
        long x = 17;
        for (int i = 0; i < ITERATIONS; i++) {
            x = x * 31 + i;
            x ^= (x >>> 7);
        }
        sink = x;
    }
}
