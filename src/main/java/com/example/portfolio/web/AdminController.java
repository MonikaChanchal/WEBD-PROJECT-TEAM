package com.example.portfolio.web;

import com.example.portfolio.dto.Dtos.*;
import com.example.portfolio.entity.Template;
import com.example.portfolio.entity.User;
import com.example.portfolio.exception.ApiException;
import com.example.portfolio.github.SnapshotService;
import com.example.portfolio.job.JobService;
import com.example.portfolio.repository.PortfolioRepository;
import com.example.portfolio.repository.TemplateRepository;
import com.example.portfolio.repository.UserRepository;
import com.example.portfolio.security.AuthContext;
import com.example.portfolio.security.AuthUser;
import com.example.portfolio.service.PortfolioService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Admin role only (enforced by AuthInterceptor for every /api/admin/** path). */
@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final UserRepository users;
    private final PortfolioRepository portfolioRepo;
    private final PortfolioService portfolios;
    private final TemplateRepository templates;
    private final SnapshotService snapshots;
    private final JobService jobs;

    public AdminController(UserRepository users, PortfolioRepository portfolioRepo, PortfolioService portfolios,
                           TemplateRepository templates, SnapshotService snapshots, JobService jobs) {
        this.users = users;
        this.portfolioRepo = portfolioRepo;
        this.portfolios = portfolios;
        this.templates = templates;
        this.snapshots = snapshots;
        this.jobs = jobs;
    }

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("users", users.count());
        m.put("portfolios", portfolioRepo.count());
        m.put("published", portfolioRepo.countByPublishedTrue());
        m.put("cachedSnapshots", snapshots.databaseSnapshotCount());
        m.put("activeJobs", jobs.activeCount());
        return m;
    }

    @GetMapping("/users")
    public List<UserDto> users() {
        return users.findAll().stream().map(u -> new UserDto(u.getId(), u.getUsername(), u.getEmail(),
                u.getRole().name(), u.isEnabled(), u.getCreatedAt(), portfolioRepo.countByOwnerId(u.getId()))).toList();
    }

    @PatchMapping("/users/{id}")
    public Map<String, Object> setEnabled(@PathVariable Long id, @RequestBody Map<String, Object> body,
                                          HttpServletRequest req) {
        AuthUser me = AuthContext.require(req);
        if (me.id().equals(id)) throw ApiException.badRequest("You cannot disable your own account");
        User u = users.findById(id).orElseThrow(() -> ApiException.notFound("User not found"));
        u.setEnabled(Boolean.TRUE.equals(body.get("enabled")));
        users.save(u);
        return Map.of("id", u.getId(), "enabled", u.isEnabled());
    }

    @GetMapping("/portfolios")
    public List<PortfolioSummaryDto> allPortfolios() {
        return portfolios.listAll();
    }

    @PostMapping("/portfolios/{id}/unpublish")
    public PortfolioDto unpublish(@PathVariable Long id, HttpServletRequest req) {
        return portfolios.setPublished(id, AuthContext.require(req), false);
    }

    @DeleteMapping("/portfolios/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, HttpServletRequest req) {
        portfolios.delete(id, AuthContext.require(req));
    }

    @GetMapping("/templates")
    public List<TemplateDto> allTemplates() {
        return templates.findAllByOrderBySortOrderAsc().stream().map(PublicController::dto).toList();
    }

    @PatchMapping("/templates/{key}")
    public TemplateDto toggleTemplate(@PathVariable String key, @RequestBody Map<String, Object> body) {
        Template t = templates.findByTemplateKey(key).orElseThrow(() -> ApiException.notFound("Template not found"));
        boolean enable = Boolean.TRUE.equals(body.get("enabled"));
        if (!enable && templates.findByEnabledTrueOrderBySortOrderAsc().size() <= 1 && t.isEnabled()) {
            throw ApiException.badRequest("At least one template must stay enabled");
        }
        t.setEnabled(enable);
        return PublicController.dto(templates.save(t));
    }

    /** Clears the in-memory snapshot cache; add ?database=true to also drop persisted snapshots. */
    @PostMapping("/cache/clear")
    public Map<String, Object> clearCache(@RequestParam(defaultValue = "false") boolean database) {
        snapshots.evictAll(database);
        return Map.of("cleared", true, "database", database);
    }
}
