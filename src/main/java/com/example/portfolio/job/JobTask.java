package com.example.portfolio.job;

@FunctionalInterface
public interface JobTask {
    JobResult run(ProgressSink sink) throws Exception;
}
