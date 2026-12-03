/* Shared helpers: API client, session, nav bar, toasts, HTML escaping. */
const Api = (() => {
  const KEY = 'gpg_session';

  function session() {
    try { return JSON.parse(localStorage.getItem(KEY)); } catch (e) { return null; }
  }
  function save(s) { localStorage.setItem(KEY, JSON.stringify(s)); }
  function clear() { localStorage.removeItem(KEY); }

  async function raw(method, path, body) {
    const s = session();
    const headers = { Accept: 'application/json' };
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    if (s) headers.Authorization = 'Bearer ' + s.token;
    const res = await fetch(path, { method, headers, body: body !== undefined ? JSON.stringify(body) : undefined });
    if (res.status === 401 && s && !path.startsWith('/api/auth/')) {
      clear();
      location.href = '/login.html?next=' + encodeURIComponent(location.pathname + location.search);
      throw new Error('Session expired. Please sign in again.');
    }
    if (!res.ok) {
      let msg = 'Request failed (' + res.status + ')';
      try { const j = await res.json(); if (j && j.error) msg = j.error; } catch (e) { /* not json */ }
      const err = new Error(msg);
      err.status = res.status;
      throw err;
    }
    return res;
  }

  async function call(method, path, body) {
    const res = await raw(method, path, body);
    if (res.status === 204) return null;
    return res.json();
  }

  async function blob(path) {
    const res = await raw('GET', path);
    return res.blob();
  }

  /** Redirects to the sign-in page unless a session (with the given role) exists. */
  function require(role) {
    const s = session();
    if (!s) {
      location.href = '/login.html?next=' + encodeURIComponent(location.pathname + location.search);
      return null;
    }
    if (role && s.user.role !== role) {
      location.href = '/dashboard.html';
      return null;
    }
    return s;
  }

  return {
    session, save, clear, require,
    get: (p) => call('GET', p),
    post: (p, b) => call('POST', p, b === undefined ? {} : b),
    patch: (p, b) => call('PATCH', p, b),
    put: (p, b) => call('PUT', p, b),
    del: (p) => call('DELETE', p),
    blob,
  };
})();

const UI = {
  esc(s) {
    return String(s == null ? '' : s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  },
  safeUrl(u) {
    return /^https?:\/\//i.test(u || '') ? u : '';
  },
  toast(msg, kind) {
    let box = document.getElementById('toasts');
    if (!box) { box = document.createElement('div'); box.id = 'toasts'; document.body.appendChild(box); }
    const t = document.createElement('div');
    t.className = 'toast ' + (kind || '');
    t.textContent = msg;
    box.appendChild(t);
    setTimeout(() => t.remove(), kind === 'error' ? 6000 : 3500);
  },
  fmtDate(iso) {
    if (!iso) return 'never';
    const d = new Date(iso);
    return d.toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' });
  },
  /** Renders the top navigation into #nav. */
  nav(active) {
    const s = Api.session();
    const links = [
      ['/', 'Gallery', 'gallery'],
      ['/dashboard.html', 'My portfolios', 'dashboard'],
    ];
    if (s && s.user.role === 'ADMIN') links.push(['/admin.html', 'Admin', 'admin']);
    const el = document.getElementById('nav');
    if (!el) return;
    el.innerHTML =
      '<div class="topbar"><div class="wrap">' +
      '<a class="brand" href="/"><img src="/favicon.svg" alt="">Portfolio Generator</a>' +
      '<nav>' + links.map((l) => '<a href="' + l[0] + '"' + (l[2] === active ? ' class="active"' : '') + '>' + l[1] + '</a>').join('') + '</nav>' +
      '<div class="who">' + (s
        ? '<span class="muted">' + UI.esc(s.user.username) + ' <span class="badge dim">' + s.user.role.toLowerCase() + '</span></span><button class="btn small" id="signout">Sign out</button>'
        : '<a class="btn small primary" href="/login.html">Sign in</a>') +
      '</div></div></div>';
    const so = document.getElementById('signout');
    if (so) so.onclick = () => { Api.clear(); location.href = '/'; };
  },
};
