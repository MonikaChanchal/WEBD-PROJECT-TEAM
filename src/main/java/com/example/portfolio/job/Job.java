package com.example.portfolio.job;

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** State of one background job. All mutation happens while holding the job's monitor. */
public class Job {
    final String id;
    final Long ownerId;
    final String type;
    final Instant createdAt = Instant.now();
    final List<JobEvent> events = new ArrayList<>();
    final List<SseEmitter> emitters = new ArrayList<>();
    volatile boolean finished;
    volatile String status = "RUNNING";
    volatile Long portfolioId;
    volatile Instant finishedAt;

    Job(String id, Long ownerId, String type) {
        this.id = id;
        this.ownerId = ownerId;
        this.type = type;
    }

    public String getId() { return id; }
    public Long getOwnerId() { return ownerId; }
    public String getType() { return type; }
    public String getStatus() { return status; }
    public Long getPortfolioId() { return portfolioId; }
    public boolean isFinished() { return finished; }
}
