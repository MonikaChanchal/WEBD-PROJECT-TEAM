# GitHub Portfolio Generator (PS01)

Generate a public portfolio and a one-page résumé PDF from a GitHub username.
Spring Boot 3 (Java 17) backend, plain HTML / CSS / JavaScript frontend served from the same app.

## Requirements coverage

| Requirement | Where it lives |
|---|---|
| Fetch paginated public repositories, languages, selected READMEs | `github/GitHubClient`, `github/SnapshotService` (pages of 100 up to `app.github.max-pages`; languages + README for the top `app.github.candidate-count` repos) |
| Rank six featured repositories with a documented score | `ranking/RankingService` (formula below). The score breakdown is stored per project and drawn as a bar in the editor |
| Stream progress | `POST /api/portfolios/generate` returns a `jobId`; `GET /api/jobs/{id}/events` is a Server-Sent Events stream (`job/JobService`) |
| Validated AI copy with offline fallback | `ai/AiCopyService` calls the model, `ai/CopyValidator` enforces length, JSON shape, known repos, no links/markup; any failure falls back to `ai/FallbackCopyWriter` |
| Live editor: reorder, hide, custom projects | `static/editor.html`, `js/editor.js`, endpoints under `/api/portfolios/{id}/projects` |
| Three original templates | `aurora`, `paper`, `terminal` in `static/css/templates.css` (seeded into the `templates` table) |
| Unique slugs and publish controls | `PortfolioService` (format, reserved words, uniqueness, availability check), publish / unpublish endpoints |
| Cache GitHub snapshots | Caffeine via Spring Cache (`snapshots`) + persisted `github_snapshots` table, TTL `app.cache.snapshot-ttl-minutes`; stale snapshot is served when GitHub is unreachable |
| Preserve field-level edits on resync | `editedFields` on `Portfolio` and `Project`; `PortfolioService.syncField` never overwrites a field listed there |
| Résumé PDF | `service/ResumeService` (PDFBox, strictly one A4 page), `GET /u/{slug}/resume.pdf` |
| Roles Visitor, Creator, Admin | Visitor = not signed in (gallery, public pages, résumé). Creator = own portfolios. Admin = `/admin.html` + `/api/admin/**` |
| Data model | `User`, `GitHubSnapshot`, `Portfolio`, `Project`, `Template` in `entity/` |

## Run it

Requirements: JDK 17+, internet access on the first run (Maven downloads dependencies). No database install needed (H2 file DB in `./data`).

**IntelliJ IDEA**: File > Open > select the folder containing `pom.xml`, wait for the Maven import, open `PortfolioApplication`, click Run. Open http://localhost:8080.

**VS Code**: install *Extension Pack for Java* and *Spring Boot Extension Pack*, open the folder, run `PortfolioApplication` (or use the Spring Boot Dashboard).

**Terminal** (needs Maven installed): `mvn spring-boot:run`

Default admin account: `admin` / `admin123` (change in `application.properties`). Anyone can register a Creator account on the sign-in page.

### Optional configuration (environment variables)

| Variable | Effect |
|---|---|
| `GITHUB_TOKEN` | Raises the GitHub rate limit from 60 to 5000 requests/hour. Strongly recommended for demos |
| `ANTHROPIC_API_KEY` | Enables AI-written copy. Without it the offline fallback writer is used |
| `AUTH_SECRET` | Signing secret for login tokens |

## Featured repository score (0-100)

| Component | Max | Formula |
|---|---|---|
| Stars | 30 | `min(1, ln(1+stars) / ln(201))` |
| Recency | 20 | `exp(-daysSinceLastPush / 365)` |
| Documentation | 15 | description 5, plus README: 1500+ chars 10, 300+ chars 6, any 3 |
| Forks | 10 | `min(1, ln(1+forks) / ln(51))` |
| Originality | 10 | 10 for a repo you created, 0 for a fork |
| Completeness | 10 | 2 per topic (max 3) plus 4 for a homepage URL |
| Language breadth | 5 | languages used, counted up to 3 |

Forks and archived repositories are ranked after all other repositories, so they only appear in the six when there are not enough original repos. Ties are broken alphabetically.

## API

| Method and path | Role | Purpose |
|---|---|---|
| `POST /api/auth/register`, `POST /api/auth/login`, `GET /api/auth/me` | any | Accounts and token |
| `POST /api/portfolios/generate` | Creator | Start a job `{githubUsername, templateKey}` |
| `POST /api/portfolios/{id}/resync` | Creator | Start a resync job `{refresh: true\|false}` |
| `GET /api/jobs/{id}/events` | Creator | SSE: `progress`, then `done` or `failed` |
| `GET /api/portfolios`, `GET /api/portfolios/{id}` | Creator | List mine, editor view |
| `PATCH /api/portfolios/{id}` | Creator | Edit fields, template, slug |
| `POST /api/portfolios/{id}/publish`, `/unpublish` | Creator | Publish controls |
| `PUT /api/portfolios/{id}/projects/order` | Creator | Reorder `{ids:[...]}` |
| `POST/PATCH/DELETE /api/portfolios/{id}/projects[/{pid}]` | Creator | Custom projects, edit, hide |
| `GET /api/slugs/check?slug=` | Creator | Slug availability |
| `GET /api/portfolios/{id}/resume.pdf` | Creator | Résumé preview (drafts too) |
| `GET /api/public/portfolios`, `/api/public/portfolios/{slug}`, `/api/templates` | Visitor | Gallery, public data, templates |
| `GET /u/{slug}`, `GET /u/{slug}/resume.pdf` | Visitor | Public page and résumé |
| `GET /api/admin/stats`, `/users`, `/portfolios`, `/templates` and actions | Admin | Moderation, template switches, cache clear |

## Demo checklist (matches the brief)

1. Sign in, enter a GitHub username on **My portfolios**, press **Generate**. Watch the live progress log (SSE).
2. Open the editor. Change the headline, edit a project description, hide one project, drag another to the top, add a custom project, switch template.
3. Set the address (slug), press **Publish**, open **View live**, and show it in the gallery as a Visitor.
4. Press **Resync (cache allowed)**. The log says the cached snapshot is used, and the report lists the manual edits that were preserved.
5. Optionally press **Resync fresh** (bypasses the cache) and show the edits still survive.
6. Press **Download résumé** (or `/u/{slug}/resume.pdf`).

## Tests

`mvn test` runs unit tests for the ranking formula, the AI copy validator and the README excerpt helper.

## Project layout

```
src/main/java/com/example/portfolio
  config/      DataSeeder, WebConfig
  security/    token service, auth interceptor
  entity/      JPA entities
  repository/  Spring Data repositories
  github/      GitHub client, snapshot cache
  ranking/     scoring
  ai/          AI client, validator, offline fallback
  job/         background jobs + SSE
  service/     PortfolioService, GenerationService, ResumeService
  web/         REST controllers
src/main/resources/static   HTML, CSS, JS
```
