package com.example.portfolio.job;

import java.time.Instant;

/** type is "progress", "done" or "failed". data is a JSON-serialisable payload. */
public record JobEvent(int seq, String type, String stage, int percent, String message, Object data, Instant at) {
}
