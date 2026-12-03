package com.example.portfolio.web;

import com.example.portfolio.dto.Dtos.*;
import com.example.portfolio.security.AuthContext;
import com.example.portfolio.security.AuthUser;
import com.example.portfolio.service.GenerationService;
import com.example.portfolio.service.PortfolioService;
import com.example.portfolio.service.ResumeService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class PortfolioController {
    private final PortfolioService portfolios;
    private final GenerationService generation;
    private final ResumeService resume;

    public PortfolioController(PortfolioService portfolios, GenerationService generation, ResumeService resume) {
        this.portfolios = portfolios;
        this.generation = generation;
        this.resume = resume;
    }

    /** Starts a background job; follow it with GET /api/jobs/{id}/events (SSE). */
    @PostMapping("/portfolios/generate")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, Object> generate(@RequestBody GenerateRequest body, HttpServletRequest req) {
        AuthUser u = AuthContext.require(req);
        String jobId = generation.startGenerate(u, body.githubUsername(), body.templateKey());
        return Map.of("jobId", jobId);
    }

    @PostMapping("/portfolios/{id}/resync")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, Object> resync(@PathVariable Long id, @RequestBody(required = false) ResyncRequest body,
                                      HttpServletRequest req) {
        AuthUser u = AuthContext.require(req);
        boolean refresh = body != null && Boolean.TRUE.equals(body.refresh());
        return Map.of("jobId", generation.startResync(u, id, refresh));
    }

    @GetMapping("/portfolios")
    public List<PortfolioSummaryDto> mine(HttpServletRequest req) {
        return portfolios.listMine(AuthContext.require(req).id());
    }

    @GetMapping("/portfolios/{id}")
    public PortfolioDto get(@PathVariable Long id, HttpServletRequest req) {
        return portfolios.editorView(id, AuthContext.require(req));
    }

    @PatchMapping("/portfolios/{id}")
    public PortfolioDto patch(@PathVariable Long id, @RequestBody Map<String, Object> body, HttpServletRequest req) {
        return portfolios.patch(id, AuthContext.require(req), body);
    }

    @PostMapping("/portfolios/{id}/publish")
    public PortfolioDto publish(@PathVariable Long id, HttpServletRequest req) {
        return portfolios.setPublished(id, AuthContext.require(req), true);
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

    @PutMapping("/portfolios/{id}/projects/order")
    public List<ProjectDto> reorder(@PathVariable Long id, @RequestBody OrderRequest body, HttpServletRequest req) {
        return portfolios.reorder(id, AuthContext.require(req), body.ids());
    }

    @PostMapping("/portfolios/{id}/projects")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectDto addProject(@PathVariable Long id, @RequestBody Map<String, Object> body, HttpServletRequest req) {
        return portfolios.addCustom(id, AuthContext.require(req), body);
    }

    @PatchMapping("/portfolios/{id}/projects/{projectId}")
    public ProjectDto patchProject(@PathVariable Long id, @PathVariable Long projectId,
                                   @RequestBody Map<String, Object> body, HttpServletRequest req) {
        return portfolios.patchProject(id, projectId, AuthContext.require(req), body);
    }

    @DeleteMapping("/portfolios/{id}/projects/{projectId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteProject(@PathVariable Long id, @PathVariable Long projectId, HttpServletRequest req) {
        portfolios.deleteProject(id, projectId, AuthContext.require(req));
    }

    @GetMapping("/slugs/check")
    public Map<String, Object> checkSlug(@RequestParam String slug, @RequestParam(required = false) Long portfolioId,
                                         HttpServletRequest req) {
        AuthContext.require(req);
        return portfolios.checkSlug(slug, portfolioId);
    }

    /** Owner preview of the resume, also works for drafts. */
    @GetMapping("/portfolios/{id}/resume.pdf")
    public ResponseEntity<byte[]> ownerResume(@PathVariable Long id, HttpServletRequest req) {
        PortfolioDto dto = portfolios.editorView(id, AuthContext.require(req));
        return pdf(resume.build(dto), dto.slug());
    }

    static ResponseEntity<byte[]> pdf(byte[] bytes, String slug) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + slug + "-resume.pdf\"")
                .body(bytes);
    }
}
