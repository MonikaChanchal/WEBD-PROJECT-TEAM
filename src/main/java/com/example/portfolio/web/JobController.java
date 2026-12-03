package com.example.portfolio.web;

import com.example.portfolio.job.JobService;
import com.example.portfolio.security.AuthContext;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

@RestController
@RequestMapping("/api/jobs")
public class JobController {
    private final JobService jobs;

    public JobController(JobService jobs) {
        this.jobs = jobs;
    }

    /** Server-Sent Events stream: "progress" events, then one "done" or "failed" event. */
    @GetMapping(value = "/{id}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter events(@PathVariable String id, HttpServletRequest req) {
        return jobs.subscribe(id, AuthContext.require(req));
    }

    @GetMapping("/{id}")
    public Map<String, Object> status(@PathVariable String id, HttpServletRequest req) {
        return jobs.status(id, AuthContext.require(req));
    }
}
