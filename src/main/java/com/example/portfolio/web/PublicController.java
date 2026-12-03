package com.example.portfolio.web;

import com.example.portfolio.dto.Dtos.PortfolioDto;
import com.example.portfolio.dto.Dtos.PortfolioSummaryDto;
import com.example.portfolio.dto.Dtos.TemplateDto;
import com.example.portfolio.entity.Template;
import com.example.portfolio.repository.TemplateRepository;
import com.example.portfolio.service.PortfolioService;
import com.example.portfolio.service.ResumeService;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Everything a Visitor (not signed in) can reach. */
@RestController
public class PublicController {
    private final PortfolioService portfolios;
    private final TemplateRepository templates;
    private final ResumeService resume;

    public PublicController(PortfolioService portfolios, TemplateRepository templates, ResumeService resume) {
        this.portfolios = portfolios;
        this.templates = templates;
        this.resume = resume;
    }

    @GetMapping("/api/public/portfolios")
    public List<PortfolioSummaryDto> gallery() {
        return portfolios.listPublished();
    }

    @GetMapping("/api/public/portfolios/{slug}")
    public PortfolioDto view(@PathVariable String slug) {
        return portfolios.publicView(slug, true);
    }

    @GetMapping("/api/templates")
    public List<TemplateDto> templates() {
        return templates.findByEnabledTrueOrderBySortOrderAsc().stream().map(PublicController::dto).toList();
    }

    /** Public page: serves the static viewer, which then loads /api/public/portfolios/{slug}. */
    @GetMapping(value = "/u/{slug}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<Resource> page(@PathVariable String slug) {
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML)
                .body(new ClassPathResource("static/portfolio.html"));
    }

    /** GET /u/{slug}/resume.pdf */
    @GetMapping("/u/{slug}/resume.pdf")
    public ResponseEntity<byte[]> resume(@PathVariable String slug) {
        PortfolioDto dto = portfolios.publicView(slug, false);
        return PortfolioController.pdf(resume.build(dto), slug);
    }

    static TemplateDto dto(Template t) {
        return new TemplateDto(t.getTemplateKey(), t.getName(), t.getDescription(), t.getAccent(), t.isEnabled());
    }
}
