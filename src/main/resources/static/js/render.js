/* Renders a portfolio (public DTO or editor DTO) to HTML. Used by the public page and the live editor preview. */
const Render = {
  portfolio(p, opts) {
    opts = opts || {};
    const e = UI.esc;
    const projects = (p.projects || []).filter((x) => !x.hidden);
    const links = [];
    if (UI.safeUrl(p.githubUrl)) links.push('<a href="' + e(p.githubUrl) + '" target="_blank" rel="noopener">GitHub</a>');
    if (UI.safeUrl(p.websiteUrl)) links.push('<a href="' + e(p.websiteUrl) + '" target="_blank" rel="noopener">Website</a>');
    if (opts.resumeHref) links.push('<a href="' + e(opts.resumeHref) + '"' + (opts.resumeClick ? ' data-resume="1"' : ' target="_blank" rel="noopener"') + '>Résumé (PDF)</a>');

    const langs = (p.languages || []).map((l) =>
      '<div class="pf-lang"><span class="pf-lang-name">' + e(l.name) + '</span>' +
      '<span class="pf-lang-bar"><i style="width:' + Math.max(2, Math.min(100, l.percent)) + '%"></i></span>' +
      '<span class="pf-lang-pct">' + Math.round(l.percent) + '%</span></div>').join('');

    const cards = projects.map((x) => {
      const text = (x.blurb && x.blurb.trim()) || x.description || '';
      const href = UI.safeUrl(x.url);
      const title = href ? '<a href="' + e(href) + '" target="_blank" rel="noopener">' + e(x.title) + '</a>' : e(x.title);
      const meta = [];
      if (x.language) meta.push('<span>' + e(x.language) + '</span>');
      if (x.stars > 0) meta.push('<span>' + x.stars + ' stars</span>');
      if (x.forks > 0) meta.push('<span>' + x.forks + ' forks</span>');
      const tags = (x.topics || []).slice(0, 5).map((t) => '<span class="pf-tag">' + e(t) + '</span>').join('');
      return '<article class="pf-project"><h3>' + title + '</h3>' +
        (text ? '<p>' + e(text) + '</p>' : '') +
        (meta.length ? '<div class="pf-meta-row">' + meta.join('') + '</div>' : '') +
        (tags ? '<div class="pf-tags">' + tags + '</div>' : '') + '</article>';
    }).join('');

    const avatar = UI.safeUrl(p.avatarUrl)
      ? '<img class="pf-avatar" src="' + e(p.avatarUrl) + '" alt="' + e(p.displayName) + '" referrerpolicy="no-referrer">' : '';

    return '<div class="pf" data-template="' + e(p.templateKey || 'aurora') + '">' +
      '<div class="pf-inner">' +
      '<header class="pf-head">' + avatar + '<div class="pf-id">' +
      '<h1 class="pf-name">' + e(p.displayName || 'Your name') + '</h1>' +
      (p.headline ? '<p class="pf-headline">' + e(p.headline) + '</p>' : '') +
      '<p class="pf-links">' + (p.location ? '<span>' + e(p.location) + '</span>' : '') + links.join('') + '</p>' +
      '</div></header>' +
      (p.summary ? '<section class="pf-section"><h2>About</h2><p class="pf-summary">' + e(p.summary) + '</p></section>' : '') +
      (langs ? '<section class="pf-section"><h2>Languages</h2><div class="pf-langs">' + langs + '</div></section>' : '') +
      '<section class="pf-section"><h2>Projects</h2>' +
      (cards ? '<div class="pf-grid">' + cards + '</div>' : '<p class="pf-empty">No projects to show yet.</p>') +
      '</section></div></div>';
  },
};
