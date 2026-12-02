(function () {
  try {
    var saved = localStorage.getItem('mindspace.theme');
    if (saved) {
      document.documentElement.setAttribute('data-theme', saved.toLowerCase().replace(/_/g, '-'));
    }
  } catch (e) {
    /* Private browsing can make localStorage throw. Default stays on <html>. */
  }

  if ('serviceWorker' in navigator) {
    navigator.serviceWorker.getRegistrations().then(function (regs) {
      if (regs && regs.length > 0) {
        Promise.all(regs.map(function (r) { return r.unregister(); })).then(function () {
          window.location.reload();
        });
      }
    }).catch(function () {});
  }

  var preBootErrors = [];
  window.addEventListener('error', function (ev) {
    preBootErrors.push((ev && ev.message) || 'Script load error');
  });
  window.addEventListener('unhandledrejection', function (ev) {
    var reason = ev && ev.reason;
    preBootErrors.push((reason && reason.message) || String(reason || 'Unhandled promise rejection'));
  });

  window.setTimeout(function () {
    var root = document.getElementById('root');
    if (!root || root.childNodes.length > 0) return;

    var box = document.createElement('div');
    box.setAttribute('style', 'font-family:system-ui,sans-serif;max-width:560px;margin:48px auto;padding:24px;border:1px solid #c6c1b3;border-radius:12px;background:#fdfcf9;color:#2a312c');
    var title = document.createElement('h1');
    title.setAttribute('style', 'font-size:20px;margin:0 0 8px');
    title.textContent = 'MindSpace could not finish loading';
    var desc = document.createElement('p');
    desc.setAttribute('style', 'font-size:14px;color:#58605a;margin:0 0 12px');
    desc.textContent = preBootErrors.length
      ? 'A script error stopped the app before it mounted:'
      : 'This page loaded, but the app scripts have not started yet (check DevTools Console/Network or cached browser data).';
    box.appendChild(title);
    box.appendChild(desc);

    if (preBootErrors.length) {
      var pre = document.createElement('pre');
      pre.setAttribute('style', 'font-size:12px;background:#eeeae1;padding:12px;border-radius:8px;white-space:pre-wrap;margin:0 0 12px');
      pre.textContent = preBootErrors.join('\n');
      box.appendChild(pre);
    }

    var btn = document.createElement('button');
    btn.type = 'button';
    btn.textContent = 'Reload page';
    btn.setAttribute('style', 'padding:8px 16px;border:0;border-radius:8px;background:#3f7a63;color:#fff;font-weight:600;cursor:pointer');
    btn.onclick = function () { window.location.reload(); };
    box.appendChild(btn);
    root.appendChild(box);
  }, 4000);
})();
