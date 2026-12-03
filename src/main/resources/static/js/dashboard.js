/* Creator dashboard: start generate/resync jobs, follow them over SSE, list portfolios. */
(function () {
  const sess = Api.require();
  if (!sess) return;
  UI.nav('dashboard');
  const $ = (id) => document.getElementById(id);
  let running = false;

  Api.get('/api/templates').then((t) => {
    $('tpl').innerHTML = t.map((x) => '<option value="' + UI.esc(x.key) + '">' + UI.esc(x.name) + '</option>').join('');
  });

  function setBusy(b) {
    running = b;
    $('gen').disabled = b;
    document.querySelectorAll('[data-resync]').forEach((el) => { el.disabled = b; });
  }

  function logLine(text, cls) {
    const l = document.createElement('div');
    const t = new Date().toLocaleTimeString();
    l.innerHTML = '<span class="t">' + t + '</span><span class="' + (cls || '') + '">' + UI.esc(text) + '</span>';
    $('jobLog').appendChild(l);
    $('jobLog').scrollTop = $('jobLog').scrollHeight;
  }

  function showPanel(title) {
    $('jobPanel').classList.remove('hidden');
    $('jobTitle').textContent = title;
    $('jobLog').innerHTML = '';
    $('jobReport').innerHTML = '';
    $('jobBar').classList.remove('fail');
    setPct(0);
  }

  function setPct(p) {
    $('jobBar').firstElementChild.style.width = p + '%';
    $('jobPct').textContent = p + '%';
  }

  /** Opens the SSE stream for a job. EventSource cannot set headers, so the token goes in the query string. */
  function follow(jobId, label) {
    const es = new EventSource('/api/jobs/' + jobId + '/events?access_token=' + encodeURIComponent(Api.session().token));
    let finished = false;
    es.addEventListener('progress', (ev) => {
      const d = JSON.parse(ev.data);
      setPct(d.percent);
      logLine(d.message);
    });
    es.addEventListener('done', (ev) => {
      finished = true;
      const d = JSON.parse(ev.data);
      setPct(100);
      logLine('Finished', '');
      renderReport(d.data.report, d.data.portfolioId);
      es.close();
      setBusy(false);
      load();
    });
    es.addEventListener('failed', (ev) => {
      finished = true;
      const d = JSON.parse(ev.data);
      $('jobBar').classList.add('fail');
      logLine(d.message, 'err');
      UI.toast(d.message, 'error');
      es.close();
      setBusy(false);
    });
    es.onerror = () => {
      if (finished) return;
      es.close();
      logLine('Connection lost. Refresh the page to see the result.', 'err');
      setBusy(false);
    };
  }

  function renderReport(r, id) {
    const preserved = (r.preservedEdits || []).map((x) => '<li>' + UI.esc(x) + '</li>').join('');
    $('jobReport').innerHTML =
      '<div class="report"><b>' + (r.created ? 'Portfolio created.' : 'Resync complete.') + '</b> ' +
      'Snapshot source: ' + UI.esc(r.snapshotSource) + (r.fromCache ? ' (cached)' : '') + '. ' +
      (r.aiSource ? 'Copy: ' + (r.aiSource === 'AI' ? 'AI, validated' : 'offline fallback') + '. ' : 'Copy: kept. ') +
      r.refreshedFields + ' field(s) refreshed, ' + r.projectsAdded + ' project(s) added.' +
      (preserved ? '<div style="margin-top:6px">Your manual edits were kept where GitHub data differs:</div><ul>' + preserved + '</ul>' : '') +
      '<div style="margin-top:8px"><a class="btn small primary" href="/editor.html?id=' + id + '">Open editor</a></div></div>';
  }

  async function start(promise, title) {
    setBusy(true);
    showPanel(title);
    try {
      const res = await promise;
      follow(res.jobId, title);
    } catch (e) {
      logLine(e.message, 'err');
      $('jobBar').classList.add('fail');
      UI.toast(e.message, 'error');
      setBusy(false);
    }
  }

  $('gen').onclick = () => {
    const gh = $('gh').value.trim();
    if (!gh) { UI.toast('Enter a GitHub username first', 'error'); return; }
    start(Api.post('/api/portfolios/generate', { githubUsername: gh, templateKey: $('tpl').value }), 'Generating portfolio for ' + gh);
  };
  $('gh').addEventListener('keydown', (e) => { if (e.key === 'Enter') $('gen').click(); });

  async function load() {
    const list = await Api.get('/api/portfolios');
    const box = $('list');
    if (!list.length) {
      box.innerHTML = '<div class="card"><p><b>No portfolios yet.</b></p><p class="muted">Enter a GitHub username above to generate your first one.</p></div>';
      return;
    }
    box.innerHTML = list.map((p) =>
      '<div class="card prow">' +
      (UI.safeUrl(p.avatarUrl) ? '<img class="avatar" src="' + UI.esc(p.avatarUrl) + '" alt="" referrerpolicy="no-referrer">' : '<span class="avatar"></span>') +
      '<div><div><b>' + UI.esc(p.displayName) + '</b> <span class="muted">@' + UI.esc(p.githubUsername) + '</span> ' +
      (p.published ? '<span class="badge ok">Published</span>' : '<span class="badge draft">Draft</span>') + '</div>' +
      '<div class="muted small">/u/' + UI.esc(p.slug) + ' &middot; updated ' + UI.fmtDate(p.updatedAt) + ' &middot; ' + p.viewCount + ' views</div></div>' +
      '<div class="row">' +
      '<a class="btn small primary" href="/editor.html?id=' + p.id + '">Edit</a>' +
      (p.published ? '<a class="btn small" href="/u/' + encodeURIComponent(p.slug) + '" target="_blank" rel="noopener">View</a>' : '') +
      '<button class="btn small" data-resync="' + p.id + '" data-refresh="false" title="Uses the cached GitHub snapshot when it is still fresh">Resync</button>' +
      '<button class="btn small" data-resync="' + p.id + '" data-refresh="true" title="Skips the cache and fetches from GitHub">Resync fresh</button>' +
      '<button class="btn small danger" data-del="' + p.id + '">Delete</button>' +
      '</div></div>').join('');

    box.querySelectorAll('[data-resync]').forEach((b) => {
      b.disabled = running;
      b.onclick = () => start(Api.post('/api/portfolios/' + b.dataset.resync + '/resync', { refresh: b.dataset.refresh === 'true' }),
        b.dataset.refresh === 'true' ? 'Resyncing from GitHub' : 'Resyncing (cache allowed)');
    });
    box.querySelectorAll('[data-del]').forEach((b) => {
      b.onclick = async () => {
        if (!confirm('Delete this portfolio and all its edits? This cannot be undone.')) return;
        try { await Api.del('/api/portfolios/' + b.dataset.del); UI.toast('Portfolio deleted', 'ok'); load(); }
        catch (e) { UI.toast(e.message, 'error'); }
      };
    });
  }
  load().catch((e) => UI.toast(e.message, 'error'));
})();
