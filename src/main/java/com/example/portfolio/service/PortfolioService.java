package com.example.portfolio.service;

import com.example.portfolio.ai.AiCopy;
import com.example.portfolio.ai.FallbackCopyWriter;
import com.example.portfolio.dto.Dtos.*;
import com.example.portfolio.entity.*;
import com.example.portfolio.exception.ApiException;
import com.example.portfolio.github.RepoData;
import com.example.portfolio.github.SnapshotData;
import com.example.portfolio.github.SnapshotService;
import com.example.portfolio.ranking.RankingService;
import com.example.portfolio.ranking.ScoredRepo;
import com.example.portfolio.repository.PortfolioRepository;
import com.example.portfolio.repository.TemplateRepository;
import com.example.portfolio.repository.UserRepository;
import com.example.portfolio.security.AuthUser;
import com.example.portfolio.util.EditSet;
import com.example.portfolio.util.ReadmeUtil;
import com.example.portfolio.util.Texts;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class PortfolioService {
    private static final Pattern SLUG = Pattern.compile("^[a-z0-9](?:[a-z0-9-]{1,38}[a-z0-9])$");
    private static final Set<String> RESERVED = Set.of("api", "admin", "u", "login", "dashboard", "editor",
            "css", "js", "static", "index", "portfolio", "h2-console", "favicon", "assets", "new", "me");

    private final PortfolioRepository portfolios;
    private final UserRepository users;
    private final TemplateRepository templates;
    private final PortfolioMapper mapper;
    private final RankingService ranking;

    public PortfolioService(PortfolioRepository portfolios, UserRepository users, TemplateRepository templates,
                            PortfolioMapper mapper, RankingService ranking) {
        this.portfolios = portfolios;
        this.users = users;
        this.templates = templates;
        this.mapper = mapper;
        this.ranking = ranking;
    }

    // ---------------------------------------------------------------- reads

    @Transactional(readOnly = true)
    public List<PortfolioSummaryDto> listMine(Long ownerId) {
        return portfolios.findByOwnerIdOrderByUpdatedAtDesc(ownerId).stream().map(mapper::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public List<PortfolioSummaryDto> listAll() {
        return portfolios.findAllByOrderByUpdatedAtDesc().stream().map(mapper::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public List<PortfolioSummaryDto> listPublished() {
        return portfolios.findByPublishedTrueOrderByPublishedAtDesc().stream().map(mapper::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public PortfolioDto editorView(Long id, AuthUser u) {
        return mapper.toDto(load(id, u), true);
    }

    @Transactional
    public PortfolioDto publicView(String slug, boolean countView) {
        Portfolio p = portfolios.findBySlug(slug).filter(Portfolio::isPublished)
                .orElseThrow(() -> ApiException.notFound("This portfolio does not exist or is not published"));
        if (countView) p.setViewCount(p.getViewCount() + 1);
        return mapper.toDto(p, false);
    }

    @Transactional(readOnly = true)
    public Optional<Long> findExistingId(Long ownerId, String githubUsername) {
        return portfolios.findByOwnerIdAndGithubUsernameIgnoreCase(ownerId, githubUsername).map(Portfolio::getId);
    }

    @Transactional(readOnly = true)
    public String githubUsernameOf(Long id, AuthUser u) {
        return load(id, u).getGithubUsername();
    }

    // ---------------------------------------------------------------- portfolio edits

    @Transactional
    public PortfolioDto patch(Long id, AuthUser u, Map<String, Object> body) {
        Portfolio p = load(id, u);
        EditSet es = EditSet.parse(p.getEditedFields());
        for (Map.Entry<String, Object> e : body.entrySet()) {
            String k = e.getKey();
            String v = e.getValue() == null ? "" : String.valueOf(e.getValue()).trim();
            switch (k) {
                case "displayName" -> {
                    if (v.isEmpty()) throw ApiException.badRequest("Name cannot be empty");
                    if (setText(v, 120, "Name", p.getDisplayName(), p::setDisplayName)) es.add(k);
                }
                case "headline" -> { if (setText(v, 200, "Headline", p.getHeadline(), p::setHeadline)) es.add(k); }
                case "summary" -> { if (setText(v, 2000, "Summary", p.getSummary(), p::setSummary)) es.add(k); }
                case "location" -> { if (setText(v, 120, "Location", p.getLocation(), p::setLocation)) es.add(k); }
                case "avatarUrl" -> {
                    requireUrl(v, "Avatar URL");
                    if (setText(v, 500, "Avatar URL", p.getAvatarUrl(), p::setAvatarUrl)) es.add(k);
                }
                case "websiteUrl" -> {
                    requireUrl(v, "Website");
                    if (setText(v, 300, "Website", p.getWebsiteUrl(), p::setWebsiteUrl)) es.add(k);
                }
                case "templateKey" -> {
                    Template t = templates.findByTemplateKey(v)
                            .orElseThrow(() -> ApiException.badRequest("Unknown template"));
                    if (!t.isEnabled()) throw ApiException.badRequest("This template is disabled");
                    p.setTemplateKey(v);
                }
                case "slug" -> {
                    String problem = slugProblem(v, p.getId());
                    if (problem != null) {
                        throw problem.contains("taken") ? ApiException.conflict(problem) : ApiException.badRequest(problem);
                    }
                    p.setSlug(v);
                }
                default -> throw ApiException.badRequest("Field '" + k + "' cannot be edited");
            }
        }
        p.setEditedFields(es.toCsv());
        touch(p);
        return mapper.toDto(p, true);
    }

    @Transactional
    public PortfolioDto setPublished(Long id, AuthUser u, boolean publish) {
        Portfolio p = load(id, u);
        if (publish) {
            if (Texts.blank(p.getDisplayName())) throw ApiException.badRequest("Add a name before publishing");
            if (!p.isPublished() || p.getPublishedAt() == null) p.setPublishedAt(Instant.now());
            p.setPublished(true);
        } else {
            p.setPublished(false);
        }
        touch(p);
        return mapper.toDto(p, true);
    }

    @Transactional
    public void delete(Long id, AuthUser u) {
        portfolios.delete(load(id, u));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> checkSlug(String slug, Long portfolioId) {
        String problem = slugProblem(slug == null ? "" : slug.trim(), portfolioId);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("available", problem == null);
        m.put("reason", problem);
        return m;
    }

    // ---------------------------------------------------------------- projects

    @Transactional
    public List<ProjectDto> reorder(Long id, AuthUser u, List<Long> ids) {
        Portfolio p = load(id, u);
        Set<Long> current = p.getProjects().stream().map(Project::getId).collect(Collectors.toSet());
        if (ids == null || ids.size() != current.size() || !current.equals(new HashSet<>(ids))) {
            throw ApiException.badRequest("Order must list every project exactly once");
        }
        Map<Long, Project> byId = p.getProjects().stream().collect(Collectors.toMap(Project::getId, x -> x));
        for (int i = 0; i < ids.size(); i++) byId.get(ids.get(i)).setPosition(i);
        touch(p);
        return p.getProjects().stream()
                .sorted(Comparator.comparingInt(Project::getPosition))
                .map(x -> mapper.toDto(x, true)).toList();
    }

    @Transactional
    public ProjectDto addCustom(Long id, AuthUser u, Map<String, Object> body) {
        Portfolio p = load(id, u);
        Project pr = new Project();
        pr.setPortfolio(p);
        pr.setSource(ProjectSource.CUSTOM);
        String title = str(body, "title");
        if (title.isEmpty()) throw ApiException.badRequest("Project title is required");
        pr.setTitle(limit(title, 200, "Title"));
        pr.setDescription(limit(str(body, "description"), 1000, "Description"));
        String url = str(body, "url");
        requireUrl(url, "Project link");
        pr.setUrl(limit(url, 500, "Link"));
        pr.setLanguage(limit(str(body, "language"), 60, "Language"));
        pr.setTopics(limit(normalizeTopics(str(body, "topics")), 300, "Topics"));
        pr.setPosition(p.getProjects().stream().mapToInt(Project::getPosition).max().orElse(-1) + 1);
        p.getProjects().add(pr);
        touch(p);
        portfolios.flush();
        return mapper.toDto(pr, true);
    }

    @Transactional
    public ProjectDto patchProject(Long id, Long projectId, AuthUser u, Map<String, Object> body) {
        Portfolio p = load(id, u);
        Project pr = project(p, projectId);
        EditSet es = EditSet.parse(pr.getEditedFields());
        for (Map.Entry<String, Object> e : body.entrySet()) {
            String k = e.getKey();
            Object raw = e.getValue();
            String v = raw == null ? "" : String.valueOf(raw).trim();
            switch (k) {
                case "title" -> {
                    if (v.isEmpty()) throw ApiException.badRequest("Project title cannot be empty");
                    if (setText(v, 200, "Title", pr.getTitle(), pr::setTitle)) es.add(k);
                }
                case "description" -> { if (setText(v, 1000, "Description", pr.getDescription(), pr::setDescription)) es.add(k); }
                case "blurb" -> { if (setText(v, 600, "Blurb", pr.getBlurb(), pr::setBlurb)) es.add(k); }
                case "language" -> { if (setText(v, 60, "Language", pr.getLanguage(), pr::setLanguage)) es.add(k); }
                case "url" -> {
                    requireUrl(v, "Project link");
                    if (setText(v, 500, "Link", pr.getUrl(), pr::setUrl)) es.add(k);
                }
                case "topics" -> {
                    if (pr.getSource() != ProjectSource.CUSTOM) {
                        throw ApiException.badRequest("Topics come from GitHub and cannot be edited");
                    }
                    pr.setTopics(limit(normalizeTopics(v), 300, "Topics"));
                }
                case "hidden" -> pr.setHidden(raw instanceof Boolean b ? b : Boolean.parseBoolean(v));
                default -> throw ApiException.badRequest("Field '" + k + "' cannot be edited");
            }
        }
        pr.setEditedFields(es.toCsv());
        pr.setUpdatedAt(Instant.now());
        touch(p);
        return mapper.toDto(pr, true);
    }

    @Transactional
    public void deleteProject(Long id, Long projectId, AuthUser u) {
        Portfolio p = load(id, u);
        Project pr = project(p, projectId);
        if (pr.getSource() != ProjectSource.CUSTOM) {
            throw ApiException.badRequest("GitHub projects can only be hidden, not deleted");
        }
        p.getProjects().remove(pr);
        touch(p);
    }

    // ---------------------------------------------------------------- sync (generate + resync)

    /**
     * Applies a GitHub snapshot to a new or existing portfolio. Field-level rule: every field the creator
     * edited by hand is listed in editedFields and is never overwritten here. Reordering and hiding are
     * creator state and are never touched either.
     */
    @Transactional
    public SyncReport applySnapshot(Long portfolioId, Long ownerId, String templateKey,
                                    SnapshotService.Result snap, List<ScoredRepo> ranked,
                                    Map<String, Double> langs, AiCopy aiCopy) {
        SnapshotData d = snap.data();
        List<ScoredRepo> featured = ranking.featured(ranked);
        Set<String> featuredNames = featured.stream().map(s -> s.repo().name()).collect(Collectors.toSet());
        Map<String, ScoredRepo> byName = new HashMap<>();
        for (ScoredRepo s : ranked) byName.put(s.repo().name(), s);

        boolean created = portfolioId == null;
        Portfolio p;
        if (created) {
            p = new Portfolio();
            p.setOwner(users.getReferenceById(ownerId));
            p.setGithubUsername(d.username());
            p.setSlug(uniqueSlug(d.username()));
            String tk = templateKey;
            p.setTemplateKey(tk != null && templates.findByTemplateKey(tk).filter(Template::isEnabled).isPresent() ? tk : "aurora");
        } else {
            p = portfolios.findById(portfolioId).orElseThrow(() -> ApiException.notFound("Portfolio not found"));
        }

        // when no new AI call was made, fall back locally so brand-new fields are never blank
        AiCopy copy = aiCopy != null ? aiCopy
                : FallbackCopyWriter.write(d, featured, new ArrayList<>(langs.keySet()), "Cached snapshot, copy kept");
        boolean freshAi = aiCopy != null && "AI".equals(aiCopy.source());

        EditSet es = EditSet.parse(p.getEditedFields());
        List<String> preserved = new ArrayList<>();
        int refreshed = 0;

        refreshed += syncField(es, "displayName", "Profile name", Texts.blank(d.name()) ? d.username() : d.name(),
                p.getDisplayName(), p::setDisplayName, preserved, created);
        refreshed += syncField(es, "location", "Profile location", nz(d.location()), p.getLocation(), p::setLocation, preserved, created);
        refreshed += syncField(es, "avatarUrl", "Profile avatar", nz(d.avatarUrl()), p.getAvatarUrl(), p::setAvatarUrl, preserved, created);
        refreshed += syncField(es, "websiteUrl", "Profile website", normalizeSite(d.blog()), p.getWebsiteUrl(), p::setWebsiteUrl, preserved, created);
        boolean headlineAi = created || Texts.blank(p.getHeadline()) || freshAi;
        refreshed += syncField(es, "headline", "Profile headline", headlineAi ? copy.headline() : null,
                p.getHeadline(), p::setHeadline, preserved, created);
        boolean summaryAi = created || Texts.blank(p.getSummary()) || freshAi;
        refreshed += syncField(es, "summary", "Profile summary", summaryAi ? copy.summary() : null,
                p.getSummary(), p::setSummary, preserved, created);

        p.setGithubUrl(d.htmlUrl());
        p.setTopLanguages(langs.entrySet().stream().map(e -> e.getKey() + ":" + e.getValue()).collect(Collectors.joining(",")));
        if (aiCopy != null && (created || freshAi || Texts.blank(p.getAiSource()))) p.setAiSource(aiCopy.source());
        if (created && p.getAiSource() == null) p.setAiSource(copy.source());
        p.setSnapshotFetchedAt(d.fetchedAt());
        p.setLastSyncedAt(Instant.now());
        p.setEditedFields(es.toCsv());

        Map<String, Project> existing = new LinkedHashMap<>();
        for (Project pr : p.getProjects()) {
            if (pr.getSource() == ProjectSource.GITHUB && pr.getRepoName() != null) existing.put(pr.getRepoName(), pr);
        }
        int updated = 0, added = 0;
        for (Project pr : existing.values()) {
            ScoredRepo sr = byName.get(pr.getRepoName());
            if (sr == null) {
                pr.setFeatured(false);
                continue;
            }
            refreshed += fillProject(pr, sr, featuredNames.contains(pr.getRepoName()), copy, freshAi, false, preserved);
            updated++;
        }
        int pos = p.getProjects().stream().mapToInt(Project::getPosition).max().orElse(-1) + 1;
        for (ScoredRepo sr : featured) {
            if (existing.containsKey(sr.repo().name())) continue;
            Project pr = new Project();
            pr.setPortfolio(p);
            pr.setSource(ProjectSource.GITHUB);
            pr.setRepoName(sr.repo().name());
            pr.setPosition(pos++);
            fillProject(pr, sr, true, copy, true, true, preserved);
            p.getProjects().add(pr);
            added++;
        }

        touch(p);
        Portfolio saved = created ? portfolios.save(p) : p;
        return new SyncReport(saved.getId(), created, snap.fromCache(), snap.source(),
                aiCopy != null ? aiCopy.source() : null, aiCopy != null ? aiCopy.note() : "Reused existing copy (snapshot unchanged)",
                refreshed, preserved, added, updated);
    }

    private int fillProject(Project pr, ScoredRepo sr, boolean featured, AiCopy copy, boolean freshAi,
                            boolean isNew, List<String> preserved) {
        RepoData r = sr.repo();
        EditSet es = EditSet.parse(pr.getEditedFields());
        String label = "Project '" + r.name() + "'";
        int n = 0;
        // derived metrics: never editable, always refreshed
        pr.setStars(r.stars());
        pr.setForks(r.forks());
        pr.setScore(sr.score());
        pr.setScoreBreakdown(mapper.breakdownJson(sr.breakdown()));
        pr.setTopics(r.topics() == null ? "" : String.join(",", r.topics()));
        pr.setHomepage(r.homepage());
        pr.setReadmeExcerpt(Texts.cut(ReadmeUtil.excerpt(r.readme(), 800), 1500));
        pr.setFeatured(featured);
        pr.setUpdatedAt(Instant.now());

        String desc = !Texts.blank(r.description()) ? r.description() : ReadmeUtil.excerpt(r.readme(), 200);
        n += syncField(es, "title", label + " title", r.name(), pr.getTitle(), pr::setTitle, preserved, isNew);
        n += syncField(es, "description", label + " description", Texts.cut(desc, 1000), pr.getDescription(), pr::setDescription, preserved, isNew);
        n += syncField(es, "url", label + " link", r.htmlUrl(), pr.getUrl(), pr::setUrl, preserved, isNew);
        n += syncField(es, "language", label + " language", nz(r.language()), pr.getLanguage(), pr::setLanguage, preserved, isNew);
        boolean blurbAi = isNew || Texts.blank(pr.getBlurb()) || freshAi;
        String blurb = copy.blurbs().get(r.name());
        n += syncField(es, "blurb", label + " blurb", blurbAi ? blurb : null, pr.getBlurb(), pr::setBlurb, preserved, isNew);
        pr.setEditedFields(es.toCsv());
        return n;
    }

    /**
     * @param value null means "no source value this time, leave the field alone"
     * @return 1 when the field was overwritten with fresh source data, else 0
     */
    private int syncField(EditSet es, String field, String label, String value, String current,
                          Consumer<String> setter, List<String> preserved, boolean created) {
        if (value == null) return 0;
        boolean differs = !nz(current).equals(nz(value));
        if (!created && es.has(field)) {
            if (differs) preserved.add(label);
            return 0;
        }
        if (!differs && current != null) return 0;
        setter.accept(value);
        return created ? 0 : 1;
    }

    // ---------------------------------------------------------------- helpers

    private Portfolio load(Long id, AuthUser u) {
        Portfolio p = portfolios.findById(id).orElseThrow(() -> ApiException.notFound("Portfolio not found"));
        if (!u.isAdmin() && !p.getOwner().getId().equals(u.id())) {
            throw ApiException.forbidden("This portfolio belongs to another creator");
        }
        return p;
    }

    private static Project project(Portfolio p, Long projectId) {
        return p.getProjects().stream().filter(x -> x.getId().equals(projectId)).findFirst()
                .orElseThrow(() -> ApiException.notFound("Project not found"));
    }

    private static void touch(Portfolio p) {
        p.setUpdatedAt(Instant.now());
    }

    private String uniqueSlug(String base) {
        String s = Texts.slugify(base);
        if (s.length() > 30) s = s.substring(0, 30).replaceAll("-+$", "");
        if (s.length() < 3) s = "user-" + s;
        if (RESERVED.contains(s)) s = s + "-portfolio";
        String candidate = s;
        int i = 2;
        while (portfolios.existsBySlug(candidate)) candidate = s + "-" + i++;
        return candidate;
    }

    /** @return null when the slug is usable, else a human readable reason */
    private String slugProblem(String slug, Long portfolioId) {
        if (!SLUG.matcher(slug).matches()) {
            return "Use 3-40 characters: lowercase letters, numbers and hyphens, starting and ending with a letter or number";
        }
        if (RESERVED.contains(slug)) return "This address is reserved";
        boolean taken = portfolioId == null ? portfolios.existsBySlug(slug) : portfolios.existsBySlugAndIdNot(slug, portfolioId);
        return taken ? "This address is already taken" : null;
    }

    private static boolean setText(String v, int max, String label, String current, Consumer<String> setter) {
        limit(v, max, label);
        if (nz(current).equals(v)) return false;
        setter.accept(v);
        return true;
    }

    private static String limit(String v, int max, String label) {
        if (v.length() > max) throw ApiException.badRequest(label + " is too long (max " + max + " characters)");
        return v;
    }

    private static void requireUrl(String v, String label) {
        if (!Texts.isHttpUrl(v)) throw ApiException.badRequest(label + " must start with http:// or https://");
    }

    private static String str(Map<String, Object> m, String k) {
        Object o = m.get(k);
        return o == null ? "" : String.valueOf(o).trim();
    }

    private static String normalizeTopics(String s) {
        return Arrays.stream(s.split(",")).map(String::trim).filter(x -> !x.isEmpty()).distinct()
                .limit(10).collect(Collectors.joining(","));
    }

    private static String normalizeSite(String blog) {
        if (Texts.blank(blog)) return "";
        String b = blog.trim();
        if (b.contains(" ")) return "";
        if (!b.toLowerCase().startsWith("http")) b = "https://" + b;
        return Texts.isHttpUrl(b) ? b : "";
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
