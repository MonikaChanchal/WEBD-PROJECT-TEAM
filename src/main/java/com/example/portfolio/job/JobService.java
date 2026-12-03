package com.example.portfolio.job;

import com.example.portfolio.exception.ApiException;
import com.example.portfolio.security.AuthUser;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;

/**
 * Runs generate/resync work in the background and streams progress to the browser with Server-Sent Events.
 * Every event is kept, so a client that connects late (or reconnects) replays the full history first.
 */
@Service
public class JobService {
    private static final Logger log = LoggerFactory.getLogger(JobService.class);

    private final Map<String, Job> jobs = new ConcurrentHashMap<>();
    private final ExecutorService executor;
    private final ObjectMapper mapper;

    public JobService(ExecutorService jobExecutor, ObjectMapper mapper) {
        this.executor = jobExecutor;
        this.mapper = mapper;
    }

    public String start(Long ownerId, String type, JobTask task) {
        Job job = new Job(UUID.randomUUID().toString(), ownerId, type);
        jobs.put(job.id, job);
        executor.submit(() -> run(job, task));
        return job.id;
    }

    private void run(Job job, JobTask task) {
        try {
            emit(job, "progress", "queued", 1, "Job started", null);
            JobResult r = task.run((stage, pct, msg) -> emit(job, "progress", stage, pct, msg, null));
            job.portfolioId = r.portfolioId();
            job.status = "DONE";
            emit(job, "done", "done", 100, "Finished", Map.of("portfolioId", r.portfolioId(), "report", r.report()));
        } catch (ApiException e) {
            job.status = "FAILED";
            emit(job, "failed", "failed", 100, e.getMessage(), Map.of("status", e.getStatus().value()));
        } catch (Exception e) {
            log.error("Job {} failed", job.id, e);
            job.status = "FAILED";
            emit(job, "failed", "failed", 100, "Unexpected error: " + e.getMessage(), Map.of("status", 500));
        } finally {
            synchronized (job) {
                job.finished = true;
                job.finishedAt = Instant.now();
                for (SseEmitter em : new ArrayList<>(job.emitters)) {
                    try {
                        em.complete();
                    } catch (Exception ignored) {
                        // client already gone
                    }
                }
                job.emitters.clear();
            }
        }
    }

    private void emit(Job job, String type, String stage, int percent, String message, Object data) {
        synchronized (job) {
            JobEvent ev = new JobEvent(job.events.size() + 1, type, stage, percent, message, data, Instant.now());
            job.events.add(ev);
            for (SseEmitter em : new ArrayList<>(job.emitters)) {
                if (!send(em, ev)) job.emitters.remove(em);
            }
        }
    }

    private boolean send(SseEmitter em, JobEvent ev) {
        try {
            em.send(SseEmitter.event().id(String.valueOf(ev.seq())).name(ev.type()).data(mapper.writeValueAsString(ev)));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public SseEmitter subscribe(String jobId, AuthUser user) {
        Job job = authorize(jobId, user);
        SseEmitter emitter = new SseEmitter(10 * 60 * 1000L);
        synchronized (job) {
            for (JobEvent ev : job.events) {
                if (!send(emitter, ev)) return emitter;
            }
            if (job.finished) {
                emitter.complete();
                return emitter;
            }
            job.emitters.add(emitter);
        }
        Runnable cleanup = () -> {
            synchronized (job) {
                job.emitters.remove(emitter);
            }
        };
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(t -> cleanup.run());
        return emitter;
    }

    public Map<String, Object> status(String jobId, AuthUser user) {
        Job job = authorize(jobId, user);
        List<JobEvent> copy;
        synchronized (job) {
            copy = new ArrayList<>(job.events);
        }
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("id", job.id);
        m.put("type", job.type);
        m.put("status", job.status);
        m.put("portfolioId", job.portfolioId);
        m.put("events", copy);
        return m;
    }

    private Job authorize(String jobId, AuthUser user) {
        Job job = jobs.get(jobId);
        if (job == null) throw ApiException.notFound("Job not found");
        if (!user.isAdmin() && !job.ownerId.equals(user.id())) throw ApiException.forbidden("Not your job");
        return job;
    }

    public int activeCount() {
        return (int) jobs.values().stream().filter(j -> !j.finished).count();
    }

    @Scheduled(fixedDelay = 600_000)
    public void cleanup() {
        Instant cutoff = Instant.now().minus(Duration.ofHours(1));
        jobs.values().removeIf(j -> j.finished && j.finishedAt != null && j.finishedAt.isBefore(cutoff));
    }
}
