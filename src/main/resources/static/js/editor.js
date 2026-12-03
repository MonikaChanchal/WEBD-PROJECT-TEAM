/* Live editor: autosaving profile fields, template picker, project reorder/hide/custom, resync with SSE. */
(function () {
  const sess = Api.require();
  if (!sess) return;
  UI.nav('dashboard');

  const id = new URLSearchParams(location.search).get('id');
  const $ = (x) => document.getElementById(x);
  const PROFILE = [
    ['displayName', 'Name', 'text'], ['headline', 'Headline', 'text'], ['summary', 'Summary', 'area'],
    ['location', 'Location', 'text'], ['avatarUrl', 'Avatar URL', 'text'], ['websiteUrl', 'Website', 'text'],
  ];
  const SCORE_COLORS = { stars: '#d99a1e', recency: '#2b5c8a', documentation: '#3a9a8a', forks: '#8a5cb5', originality: '#5b6874', completeness: '#c0603a', breadth: '#7aa63a' };
  const TPL_SWATCH = {
    aurora: 'linear-gradient(135deg,#0c1024 30%,#7c8cff)',
    paper: '#fffdf8;border:1px solid #cfc7bd',
    terminal: '#070b09;box-shadow:inset 0 0 0 2px #1e3a2a',
  };

  let P = null;
  let templates = [];
  let pendingP = {};
  let pendingPr = {};
  let timer = null;
  const open = new Set();
  let dragId = null;

  // ------------------------------------------------------------------ load
  async function init() {
    try {
      [P, templates] = await Promise.all([Api.get('/api/portfolios/' + id), Api.get('/api/templates')]);
    } catch (e) {
      $('barName').textContent = 'Cannot open this portfolio';
      UI.toast(e.message, 'error');
      return;
    }
    renderAll();
  }

  function renderAll() {
    $('barName').textContent = P.displayName || 'Untitled';
    $('slug').value = P.slug;
    renderStatus();
    renderSyncInfo();
    renderProfile();
    renderTemplates();
    renderProjects();
    renderPreview();
  }

  function renderStatus() {
    const b = $('barStatus');
    b.textContent = P.published ? 'Published' : 'Draft';
    b.className = 'badge ' + (P.published ? 'ok' : 'draft');
    $('publishBtn').textContent = P.published ? 'Unpublish' : 'Publish';
    const v = $('viewBtn');
    v.classList.toggle('hidden', !P.published);
    v.href = '/u/' + encodeURIComponent(P.slug);
  }

  function renderSyncInfo() {
    $('syncInfo').textContent = 'GitHub user @' + P.githubUsername + '. Last synced ' + UI.fmtDate(P.lastSyncedAt) +
      '. Snapshot fetched ' + UI.fmtDate(P.snapshotFetchedAt) + '.';
    $('aiBadge').textContent = P.aiSource === 'AI' ? 'Copy: AI' : (P.aiSource ? 'Copy: offline fallback' : '');
  }

  // ------------------------------------------------------------------ profile
  function renderProfile() {
    $('profile').innerHTML = PROFILE.map(([k, label, type]) => {
      const ed = P.editedFields.includes(k);
      return '<div class="field' + (ed ? ' edited' : '') + '" data-pf="' + k + '">' +
        '<label for="pf_' + k + '">' + label + ' <span class="badge edited' + (ed ? '' : ' hidden') + '">edited</span></label>' +
        (type === 'area' ? '<textarea id="pf_' + k + '" rows="5"></textarea>' : '<input type="text" id="pf_' + k + '">') + '</div>';
    }).join('');
    PROFILE.forEach(([k]) => {
      const el = $('pf_' + k);
      el.value = P[k] || '';
      el.addEventListener('input', () => {
        P[k] = el.value;
        pendingP[k] = el.value;
        if (k === 'displayName') $('barName').textContent = el.value || 'Untitled';
        schedule();
        renderPreview();
      });
    });
  }

  function renderTemplates() {
    $('tplPick').innerHTML = templates.map((t) =>
      '<button type="button" data-tpl="' + UI.esc(t.key) + '" class="' + (t.key === P.templateKey ? 'sel' : '') + '">' +
      '<div class="sw" style="background:' + (TPL_SWATCH[t.key] || '#ddd') + '"></div><b>' + UI.esc(t.name) + '</b></button>').join('');
    $('tplPick').querySelectorAll('[data-tpl]').forEach((b) => {
      b.onclick = async () => {
        P.templateKey = b.dataset.tpl;
        renderTemplates();
        renderPreview();
        try { await Api.patch('/api/portfolios/' + id, { templateKey: P.templateKey }); setSaving('All changes saved'); }
        catch (e) { UI.toast(e.message, 'error'); }
      };
    });
  }

  // ------------------------------------------------------------------ projects
  function field(pr, key, label, type) {
    const ed = pr.editedFields.includes(key);
    const val = UI.esc(pr[key] || '');
    return '<div class="field' + (ed ? ' edited' : '') + '" data-pfw="' + key + '"><label>' + label +
      ' <span class="badge edited' + (ed ? '' : ' hidden') + '">edited</span></label>' +
      (type === 'area' ? '<textarea data-field="' + key + '" rows="3">' + val + '</textarea>'
        : '<input type="text" data-field="' + key + '" value="' + val + '">') + '</div>';
  }

  function breakdown(pr) {
    const b = pr.breakdown || {};
    const keys = Object.keys(b);
    if (!keys.length) return '';
    return '<div class="hint" style="margin-bottom:2px">Score ' + pr.score + ' / 100' + (pr.featured ? '' : ' (not in the current top six)') + '</div>' +
      '<div class="scorebar">' + keys.map((k) => '<span title="' + k + ' ' + b[k] + '" style="width:' + b[k] + '%;background:' + (SCORE_COLORS[k] || '#888') + '"></span>').join('') + '</div>' +
      '<div class="legend">' + keys.map((k) => '<span><i style="background:' + (SCORE_COLORS[k] || '#888') + '"></i>' + k + ' ' + b[k] + '</span>').join('') + '</div>';
  }

  function renderProjects() {
    const box = $('projects');
    if (!P.projects.length) { box.innerHTML = '<p class="muted">No projects yet.</p>'; return; }
    box.innerHTML = P.projects.map((pr, i) => {
      const custom = pr.source === 'CUSTOM';
      return '<div class="proj' + (open.has(pr.id) ? ' open' : '') + (pr.hidden ? ' is-hidden' : '') + '" data-id="' + pr.id + '">' +
        '<div class="proj-head"><span class="grip" title="Drag to reorder" aria-hidden="true">&#8942;&#8942;</span>' +
        '<span class="ptitle">' + UI.esc(pr.title) + '</span>' +
        (custom ? '<span class="badge">Custom</span>' : '<span class="badge dim">' + pr.score + '</span>') +
        (pr.hidden ? '<span class="badge dim">Hidden</span>' : '') +
        '<button class="icon-btn" data-act="up" title="Move up"' + (i === 0 ? ' disabled' : '') + '>&uarr;</button>' +
        '<button class="icon-btn" data-act="down" title="Move down"' + (i === P.projects.length - 1 ? ' disabled' : '') + '>&darr;</button>' +
        '<button class="btn small" data-act="hide">' + (pr.hidden ? 'Show' : 'Hide') + '</button>' +
        '<button class="icon-btn" data-act="toggle" title="Edit details">' + (open.has(pr.id) ? '&#9652;' : '&#9662;') + '</button></div>' +
        '<div class="proj-body">' +
        field(pr, 'title', 'Title') + field(pr, 'description', 'Description', 'area') + field(pr, 'blurb', 'Blurb shown on the page', 'area') +
        field(pr, 'url', 'Link') + field(pr, 'language', 'Language') +
        (custom ? '<div class="field"><label>Topics (comma separated)</label><input type="text" data-field="topics" value="' + UI.esc((pr.topics || []).join(', ')) + '"></div>' : '') +
        (custom ? '<button class="btn small danger" data-act="delete">Delete this project</button>' : breakdown(pr)) +
        '</div></div>';
    }).join('');
  }

  const list = $('projects');
  list.addEventListener('click', async (e) => {
    const b = e.target.closest('[data-act]');
    if (!b) return;
    const card = b.closest('.proj');
    const pid = Number(card.dataset.id);
    const idx = P.projects.findIndex((x) => x.id === pid);
    const pr = P.projects[idx];
    switch (b.dataset.act) {
      case 'up': moveTo(pid, idx - 1); break;
      case 'down': moveTo(pid, idx + 1); break;
      case 'toggle':
        if (open.has(pid)) open.delete(pid); else open.add(pid);
        card.classList.toggle('open');
        b.innerHTML = open.has(pid) ? '&#9652;' : '&#9662;';
        break;
      case 'hide':
        pr.hidden = !pr.hidden;
        renderProjects();
        renderPreview();
        try { await Api.patch('/api/portfolios/' + id + '/projects/' + pid, { hidden: pr.hidden }); setSaving('All changes saved'); }
        catch (err) { UI.toast(err.message, 'error'); }
        break;
      case 'delete':
        if (!confirm('Delete "' + pr.title + '"?')) return;
        try {
          await Api.del('/api/portfolios/' + id + '/projects/' + pid);
          P.projects.splice(idx, 1);
          renderProjects();
          renderPreview();
        } catch (err) { UI.toast(err.message, 'error'); }
        break;
      default:
    }
  });

  list.addEventListener('input', (e) => {
    const f = e.target.closest('[data-field]');
    if (!f) return;
    const card = f.closest('.proj');
    const pid = Number(card.dataset.id);
    const pr = P.projects.find((x) => x.id === pid);
    const key = f.dataset.field;
    if (key === 'topics') pr.topics = f.value.split(',').map((x) => x.trim()).filter(Boolean);
    else pr[key] = f.value;
    if (key === 'title') card.querySelector('.ptitle').textContent = f.value;
    (pendingPr[pid] = pendingPr[pid] || {})[key] = f.value;
    schedule();
    renderPreview();
  });

  // drag and drop (only starts from the grip, so text inputs stay selectable)
  list.addEventListener('mousedown', (e) => {
    const g = e.target.closest('.grip');
    if (g) g.closest('.proj').draggable = true;
  });
  list.addEventListener('dragstart', (e) => {
    const c = e.target.closest('.proj');
    if (!c) return;
    dragId = Number(c.dataset.id);
    c.classList.add('dragging');
    e.dataTransfer.effectAllowed = 'move';
    e.dataTransfer.setData('text/plain', String(dragId));
  });
  list.addEventListener('dragover', (e) => {
    const c = e.target.closest('.proj');
    if (!c || dragId == null) return;
    e.preventDefault();
    list.querySelectorAll('.over').forEach((x) => x.classList.remove('over'));
    c.classList.add('over');
  });
  list.addEventListener('drop', (e) => {
    const c = e.target.closest('.proj');
    if (!c || dragId == null) return;
    e.preventDefault();
    moveTo(dragId, P.projects.findIndex((x) => x.id === Number(c.dataset.id)));
  });
  list.addEventListener('dragend', () => {
    dragId = null;
    list.querySelectorAll('.proj').forEach((x) => { x.draggable = false; x.classList.remove('dragging', 'over'); });
  });

  async function moveTo(pid, to) {
    const from = P.projects.findIndex((x) => x.id === pid);
    if (from < 0 || to < 0 || to >= P.projects.length || from === to) return;
    const [item] = P.projects.splice(from, 1);
    P.projects.splice(to, 0, item);
    P.projects.forEach((x, i) => { x.position = i; });
    renderProjects();
    renderPreview();
    try {
      await Api.put('/api/portfolios/' + id + '/projects/order', { ids: P.projects.map((x) => x.id) });
      setSaving('All changes saved');
    } catch (e) {
      UI.toast(e.message, 'error');
      P = await Api.get('/api/portfolios/' + id);
      renderAll();
    }
  }

  $('np_add').onclick = async () => {
    const body = { title: $('np_title').value, description: $('np_desc').value, url: $('np_url').value, language: $('np_lang').value, topics: $('np_topics').value };
    if (!body.title.trim()) { UI.toast('Give the project a title', 'error'); return; }
    try {
      const pr = await Api.post('/api/portfolios/' + id + '/projects', body);
      P.projects.push(pr);
      ['np_title', 'np_desc', 'np_url', 'np_lang', 'np_topics'].forEach((x) => { $(x).value = ''; });
      open.add(pr.id);
      renderProjects();
      renderPreview();
      UI.toast('Project added', 'ok');
    } catch (e) { UI.toast(e.message, 'error'); }
  };

  // ------------------------------------------------------------------ autosave
  function setSaving(t) { $('saving').textContent = t; }
  function schedule() {
    setSaving('Unsaved changes');
    clearTimeout(timer);
    timer = setTimeout(flush, 600);
  }

  async function flush() {
    clearTimeout(timer);
    timer = null;
    const profile = pendingP;
    const projects = Object.entries(pendingPr);
    pendingP = {};
    pendingPr = {};
    const jobs = [];
    if (Object.keys(profile).length) {
      jobs.push(Api.patch('/api/portfolios/' + id, profile).then((r) => { P.editedFields = r.editedFields; markEdited(); }));
    }
    projects.forEach(([pid, body]) => {
      jobs.push(Api.patch('/api/portfolios/' + id + '/projects/' + pid, body).then((r) => {
        const pr = P.projects.find((x) => x.id === Number(pid));
        if (pr) pr.editedFields = r.editedFields;
        markEdited();
      }));
    });
    if (!jobs.length) return;
    setSaving('Saving...');
    try { await Promise.all(jobs); setSaving('All changes saved'); }
    catch (e) { setSaving('Not saved'); UI.toast(e.message, 'error'); }
  }

  /** Updates the amber "edited" markers without re-rendering (which would steal focus while typing). */
  function markEdited() {
    PROFILE.forEach(([k]) => {
      const w = document.querySelector('[data-pf="' + k + '"]');
      if (!w) return;
      const ed = P.editedFields.includes(k);
      w.classList.toggle('edited', ed);
      w.querySelector('.badge').classList.toggle('hidden', !ed);
    });
    document.querySelectorAll('.proj').forEach((card) => {
      const pr = P.projects.find((x) => x.id === Number(card.dataset.id));
      if (!pr) return;
      card.querySelectorAll('[data-pfw]').forEach((w) => {
        const ed = pr.editedFields.includes(w.dataset.pfw);
        w.classList.toggle('edited', ed);
        w.querySelector('.badge').classList.toggle('hidden', !ed);
      });
    });
  }

  // ------------------------------------------------------------------ slug
  let slugTimer = null;
  $('slug').addEventListener('input', () => {
    clearTimeout(slugTimer);
    const v = $('slug').value.trim();
    const hint = $('slugHint');
    if (v === P.slug) { hint.textContent = ''; return; }
    slugTimer = setTimeout(async () => {
      try {
        const r = await Api.get('/api/slugs/check?slug=' + encodeURIComponent(v) + '&portfolioId=' + id);
        hint.textContent = r.available ? 'Available. Press Enter to save.' : r.reason;
        hint.className = 'hint ' + (r.available ? 'good' : 'bad');
      } catch (e) { hint.textContent = e.message; hint.className = 'hint bad'; }
    }, 350);
  });
  async function commitSlug() {
    const v = $('slug').value.trim();
    if (v === P.slug) return;
    try {
      const r = await Api.patch('/api/portfolios/' + id, { slug: v });
      P.slug = r.slug;
      $('slugHint').textContent = 'Address saved';
      $('slugHint').className = 'hint good';
      renderStatus();
    } catch (e) {
      UI.toast(e.message, 'error');
      $('slug').value = P.slug;
      $('slugHint').textContent = '';
    }
  }
  $('slug').addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); commitSlug(); } });
  $('slug').addEventListener('change', commitSlug);

  // ------------------------------------------------------------------ publish / resume
  $('publishBtn').onclick = async () => {
    await flush();
    const b = $('publishBtn');
    b.disabled = true;
    try {
      const r = await Api.post('/api/portfolios/' + id + (P.published ? '/unpublish' : '/publish'));
      P.published = r.published;
      renderStatus();
      UI.toast(P.published ? 'Published' : 'Unpublished', 'ok');
    } catch (e) { UI.toast(e.message, 'error'); }
    b.disabled = false;
  };

  async function downloadResume() {
    await flush();
    try {
      const blob = await Api.blob('/api/portfolios/' + id + '/resume.pdf');
      const a = document.createElement('a');
      a.href = URL.createObjectURL(blob);
      a.download = P.slug + '-resume.pdf';
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(() => URL.revokeObjectURL(a.href), 5000);
    } catch (e) { UI.toast(e.message, 'error'); }
  }
  $('resumeBtn').onclick = downloadResume;

  // ------------------------------------------------------------------ preview
  function renderPreview() {
    $('preview').innerHTML = Render.portfolio(P, { resumeHref: '#resume', resumeClick: true });
  }
  $('preview').addEventListener('click', (e) => {
    const a = e.target.closest('a');
    if (!a) return;
    if (a.dataset.resume) { e.preventDefault(); downloadResume(); }
  });

  // ------------------------------------------------------------------ resync with SSE
  function log(text, cls) {
    const l = document.createElement('div');
    l.innerHTML = '<span class="t">' + new Date().toLocaleTimeString() + '</span><span class="' + (cls || '') + '">' + UI.esc(text) + '</span>';
    $('syncLog').appendChild(l);
    $('syncLog').scrollTop = $('syncLog').scrollHeight;
  }

  async function resync(refresh) {
    await flush();
    ['resync', 'resyncFresh'].forEach((b) => { $(b).disabled = true; });
    $('syncPanel').classList.remove('hidden');
    $('syncLog').innerHTML = '';
    $('syncReport').innerHTML = '';
    $('syncBar').classList.remove('fail');
    $('syncBar').firstElementChild.style.width = '0%';
    try {
      const { jobId } = await Api.post('/api/portfolios/' + id + '/resync', { refresh });
      await new Promise((resolve) => {
        const es = new EventSource('/api/jobs/' + jobId + '/events?access_token=' + encodeURIComponent(Api.session().token));
        let done = false;
        es.addEventListener('progress', (ev) => {
          const d = JSON.parse(ev.data);
          $('syncBar').firstElementChild.style.width = d.percent + '%';
          log(d.message);
        });
        es.addEventListener('done', (ev) => {
          done = true;
          const r = JSON.parse(ev.data).data.report;
          $('syncBar').firstElementChild.style.width = '100%';
          showReport(r);
          es.close();
          resolve();
        });
        es.addEventListener('failed', (ev) => {
          done = true;
          $('syncBar').classList.add('fail');
          log(JSON.parse(ev.data).message, 'err');
          es.close();
          resolve();
        });
        es.onerror = () => { if (!done) { es.close(); log('Connection lost', 'err'); resolve(); } };
      });
      P = await Api.get('/api/portfolios/' + id);
      renderAll();
    } catch (e) {
      UI.toast(e.message, 'error');
    }
    ['resync', 'resyncFresh'].forEach((b) => { $(b).disabled = false; });
  }

  function showReport(r) {
    const kept = (r.preservedEdits || []).map((x) => '<li>' + UI.esc(x) + '</li>').join('');
    $('syncReport').innerHTML = '<div class="report"><b>Resync complete.</b> Snapshot: ' + UI.esc(r.snapshotSource) +
      (r.fromCache ? ' (cached)' : ' (fresh from GitHub)') + '. ' + r.refreshedFields + ' field(s) refreshed, ' +
      r.projectsAdded + ' project(s) added, ' + (r.preservedEdits || []).length + ' manual edit(s) preserved.' +
      (kept ? '<ul>' + kept + '</ul>' : '') + '</div>';
  }

  $('resync').onclick = () => resync(false);
  $('resyncFresh').onclick = () => resync(true);

  window.addEventListener('beforeunload', (e) => {
    if (timer || Object.keys(pendingP).length || Object.keys(pendingPr).length) { flush(); e.preventDefault(); }
  });

  init();
})();
