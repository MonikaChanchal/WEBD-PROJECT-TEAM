package com.example.portfolio.job;

/** Receives progress updates from long running work and forwards them to SSE subscribers. */
@FunctionalInterface
public interface ProgressSink {
    void emit(String stage, int percent, String message);

    ProgressSink NOOP = (s, p, m) -> { };
}
