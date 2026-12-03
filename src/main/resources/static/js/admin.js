/* Admin console: platform stats, moderation of portfolios and users, template switches, cache control. */
(function () {
  const sess = Api.require('ADMIN');
  if (!sess) return;
  UI.nav('admin');
  const $ = (id) => document.getElementById(id);
  const e = UI.esc;

  async function stats() {
    const s = await Api.get('/api/admin/stats');
    const items = [['Users', s.users], ['Portfolios', s.portfolios], ['Published', s.published], ['Cached snapshots', s.cachedSnapshots], ['Running jobs', s.activeJobs]];
    $('stats').innerHTML = items.map((i) => '<div class="card stat"><span class="muted small">' + i[0] + '</span><b>' + i[1] + '</b></div>').join('');
  }

  async function portfolios() {
    const list = await Api.get('/api/admin/portfolios');
    $('pTable').innerHTML = '<tr><th>Portfolio</th><th>Owner</th><th>GitHub</th><th>Status</th><th>Views</th><th>Updated</th><th></th></tr>' +
      (list.length ? list.map((p) =>
        '<tr><td><b>' + e(p.displayName) + '</b><div class="muted small">/u/' + e(p.slug) + '</div></td><td>' + e(p.ownerUsername) + '</td><td>@' + e(p.githubUsername) + '</td>' +
        '<td>' + (p.published ? '<span class="badge ok">Published</span>' : '<span class="badge draft">Draft</span>') + '</td><td>' + p.viewCount + '</td><td>' + UI.fmtDate(p.updatedAt) + '</td>' +
        '<td class="row">' + (p.published ? '<a class="btn small" href="/u/' + encodeURIComponent(p.slug) + '" target="_blank" rel="noopener">View</a><button class="btn small" data-unpub="' + p.id + '">Unpublish</button>' : '') +
        '<a class="btn small" href="/editor.html?id=' + p.id + '">Edit</a><button class="btn small danger" data-del="' + p.id + '">Delete</button></td></tr>').join('')
        : '<tr><td colspan="7" class="muted">No portfolios yet.</td></tr>');
    $('pTable').querySelectorAll('[data-unpub]').forEach((b) => {
      b.onclick = () => act(() => Api.post('/api/admin/portfolios/' + b.dataset.unpub + '/unpublish'), 'Unpublished');
    });
    $('pTable').querySelectorAll('[data-del]').forEach((b) => {
      b.onclick = () => { if (confirm('Delete this portfolio permanently?')) act(() => Api.del('/api/admin/portfolios/' + b.dataset.del), 'Deleted'); };
    });
  }

  async function users() {
    const list = await Api.get('/api/admin/users');
    $('uTable').innerHTML = '<tr><th>User</th><th>Role</th><th>Portfolios</th><th>Joined</th><th>Status</th><th></th></tr>' +
      list.map((u) =>
        '<tr><td><b>' + e(u.username) + '</b><div class="muted small">' + e(u.email || '') + '</div></td><td>' + e(u.role.toLowerCase()) + '</td><td>' + u.portfolios + '</td><td>' + UI.fmtDate(u.createdAt) + '</td>' +
        '<td>' + (u.enabled ? '<span class="badge ok">Active</span>' : '<span class="badge draft">Disabled</span>') + '</td>' +
        '<td>' + (u.id === sess.user.id ? '' : '<button class="btn small" data-en="' + u.id + '" data-to="' + (!u.enabled) + '">' + (u.enabled ? 'Disable' : 'Enable') + '</button>') + '</td></tr>').join('');
    $('uTable').querySelectorAll('[data-en]').forEach((b) => {
      b.onclick = () => act(() => Api.patch('/api/admin/users/' + b.dataset.en, { enabled: b.dataset.to === 'true' }), 'User updated');
    });
  }

  async function templates() {
    const list = await Api.get('/api/admin/templates');
    $('tList').innerHTML = list.map((t) =>
      '<div class="row between" style="padding:8px 0;border-bottom:1px solid var(--line)"><div><b>' + e(t.name) + '</b> <span class="badge ' + (t.enabled ? 'ok' : 'draft') + '">' + (t.enabled ? 'Enabled' : 'Disabled') + '</span>' +
      '<div class="muted small">' + e(t.description) + '</div></div>' +
      '<button class="btn small" data-tpl="' + e(t.key) + '" data-to="' + (!t.enabled) + '">' + (t.enabled ? 'Disable' : 'Enable') + '</button></div>').join('');
    $('tList').querySelectorAll('[data-tpl]').forEach((b) => {
      b.onclick = () => act(() => Api.patch('/api/admin/templates/' + b.dataset.tpl, { enabled: b.dataset.to === 'true' }), 'Template updated');
    });
  }

  async function act(fn, okMsg) {
    try { await fn(); UI.toast(okMsg, 'ok'); await refresh(); } catch (err) { UI.toast(err.message, 'error'); }
  }

  function refresh() { return Promise.all([stats(), portfolios(), users(), templates()]); }

  $('clearMem').onclick = () => act(() => Api.post('/api/admin/cache/clear?database=false'), 'Memory cache cleared');
  $('clearAll').onclick = () => { if (confirm('Drop every saved GitHub snapshot? The next sync will call GitHub again.')) act(() => Api.post('/api/admin/cache/clear?database=true'), 'All snapshots cleared'); };

  refresh().catch((err) => UI.toast(err.message, 'error'));
})();
