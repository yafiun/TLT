package com.tlt.translator.browser

/**
 * Document-start script injected into EVERY frame of the WebView via
 * `WebViewCompat.addDocumentStartJavaScript` (with a page-finished fallback for
 * older WebViews).
 *
 * Gemini Canvas renders the TLT tool inside a sandboxed (null-origin) iframe.
 * A blob URL created in such a frame (`blob:null/...`) cannot be fetched from
 * the top page. This hook therefore:
 *
 * 1. Wraps `URL.createObjectURL` / `revokeObjectURL` in every frame and keeps a
 *    capped store of Blob objects (revocation is delayed).
 * 2. Relays every new Blob up to the top frame with `postMessage` (Blobs are
 *    cloned by reference, not copied).
 * 3. Intercepts `<a download href="blob:...">` clicks in every frame (prototype
 *    `click` + capture listener), stops the broken download and asks the top
 *    frame to read the Blob with FileReader and call `TltDownloader.saveBase64`.
 * 4. Falls back to `fetch` and, for opaque-origin blobs, a hidden sandboxed
 *    iframe fetch if the Blob was created before the hook or never relayed.
 */
const val DOWNLOAD_HOOK_JS: String = """
(function() {
  if (window.__tltHookVersion === 3) return;
  window.__tltHookVersion = 3;

  function isTop() {
    try { return window.top === window; } catch (e) { return false; }
  }

  if (!window.__tltLocalBlobs) window.__tltLocalBlobs = {};
  if (!window.__tltLocalOrder) window.__tltLocalOrder = [];
  if (!window.__tltLocalTotal) window.__tltLocalTotal = 0;
  if (isTop()) {
    if (!window.__tltRelay) window.__tltRelay = {};
    if (!window.__tltRelayOrder) window.__tltRelayOrder = [];
    if (!window.__tltRelayTotal) window.__tltRelayTotal = 0;
  }

  function putLocal(url, blob) {
    try {
      var store = window.__tltLocalBlobs;
      var order = window.__tltLocalOrder;
      if (store[url] || !blob) return;
      store[url] = blob;
      order.push(url);
      window.__tltLocalTotal = (window.__tltLocalTotal || 0) + (blob.size || 0);
      while (order.length > 8 || window.__tltLocalTotal > 134217728) {
        var old = order.shift();
        if (old === undefined) break;
        var b = store[old];
        if (b && b.size) window.__tltLocalTotal -= b.size;
        delete store[old];
      }
    } catch (e) {}
  }

  function putRelay(url, blob) {
    try {
      var relay = window.__tltRelay;
      var order = window.__tltRelayOrder;
      if (!relay || !order || relay[url] || !blob) return;
      relay[url] = blob;
      order.push(url);
      window.__tltRelayTotal = (window.__tltRelayTotal || 0) + (blob.size || 0);
      while (order.length > 16 || window.__tltRelayTotal > 134217728) {
        var old = order.shift();
        if (old === undefined) break;
        var b = relay[old];
        if (b && b.size) window.__tltRelayTotal -= b.size;
        delete relay[old];
      }
    } catch (e) {}
  }

  function relayUp(url, blob) {
    try {
      if (isTop() || !blob) return;
      window.parent.postMessage({ __tltBlobRelay: 1, url: String(url), blob: blob }, '*');
    } catch (e) {}
  }

  function findBlob(href) {
    try { if (window.__tltLocalBlobs && window.__tltLocalBlobs[href]) return window.__tltLocalBlobs[href]; } catch (e) {}
    try { if (window.__tltRelay && window.__tltRelay[href]) return window.__tltRelay[href]; } catch (e) {}
    try {
      for (var i = 0; i < window.frames.length; i++) {
        try {
          var st = window.frames[i].__tltLocalBlobs;
          if (st && st[href]) return st[href];
        } catch (e) {}
      }
    } catch (e) {}
    try {
      if (window.parent && window.parent !== window) {
        var ps = window.parent.__tltLocalBlobs;
        if (ps && ps[href]) return ps[href];
        var pr = window.parent.__tltRelay;
        if (pr && pr[href]) return pr[href];
      }
    } catch (e) {}
    return null;
  }

  // ---- Blob keeper -------------------------------------------------------
  try {
    if (!window.__tltUrlPatched && window.URL && window.URL.createObjectURL) {
      window.__tltUrlPatched = true;
      var originalCreate = URL.createObjectURL.bind(URL);
      var originalRevoke = URL.revokeObjectURL.bind(URL);
      URL.createObjectURL = function(blob) {
        var url = originalCreate(blob);
        putLocal(url, blob);
        relayUp(url, blob);
        return url;
      };
      URL.revokeObjectURL = function(url) {
        // Keep the Blob readable long enough for the native download to finish.
        setTimeout(function() {
          try {
            var store = window.__tltLocalBlobs;
            if (store && store[url]) {
              var b = store[url];
              try { if (b && b.size) window.__tltLocalTotal -= b.size; } catch (e) {}
              delete store[url];
            }
            var order = window.__tltLocalOrder;
            if (order) {
              var i = order.indexOf(url);
              if (i >= 0) order.splice(i, 1);
            }
            originalRevoke(url);
          } catch (e) {}
        }, 600000);
      };
    }
  } catch (e) {}

  // ---- Native bridge helpers (top frame) ---------------------------------
  function b64FromBlob(blob) {
    return new Promise(function(resolve, reject) {
      var reader = new FileReader();
      reader.onload = function() {
        var s = String(reader.result || '');
        var i = s.indexOf(',');
        resolve(i >= 0 ? s.substring(i + 1) : s);
      };
      reader.onerror = function() { reject(reader.error || new Error('read failed')); };
      reader.readAsDataURL(blob);
    });
  }

  function sendFile(name, mime, b64) {
    try {
      if (window.TltDownloader && window.TltDownloader.saveBase64) {
        window.TltDownloader.saveBase64(
          name || 'download',
          mime || 'application/octet-stream',
          b64
        );
      }
    } catch (e) {}
  }

  function report(message) {
    try {
      if (window.TltDownloader && window.TltDownloader.reportError) {
        window.TltDownloader.reportError(String(message || 'Download failed'));
      }
    } catch (e) {}
  }

  function decodeDataUrl(href, name, mime) {
    try {
      var comma = href.indexOf(',');
      if (comma < 0) { report('Download failed'); return; }
      var meta = href.substring(5, comma);
      var data = href.substring(comma + 1);
      var isB64 = meta.indexOf(';base64') >= 0;
      var type = meta.split(';')[0] || mime || 'application/octet-stream';
      var b64 = isB64 ? data : btoa(unescape(encodeURIComponent(decodeURIComponent(data))));
      sendFile(name || 'download', type, b64);
    } catch (e) {
      report('Download failed');
    }
  }

  function readAndSend(blob, name, mime) {
    if (!blob) { report('Download failed'); return; }
    b64FromBlob(blob).then(function(b64) {
      sendFile(name || 'download', mime || blob.type || 'application/octet-stream', b64);
    }).catch(function(error) {
      report('Download failed' + (error && error.message ? ': ' + error.message : ''));
    });
  }

  // Last resort: null-origin iframes can read each other's blob:null URLs.
  function sandboxFetch(url, cb, timeoutMs) {
    var finished = false;
    var frame = null;
    var timer = null;
    function done(value) {
      if (finished) return;
      finished = true;
      try { window.removeEventListener('message', onMessage); } catch (e) {}
      try { if (timer) clearTimeout(timer); } catch (e) {}
      try { if (frame && frame.parentNode) frame.parentNode.removeChild(frame); } catch (e) {}
      try { cb(value); } catch (e) {}
    }
    function onMessage(ev) {
      try {
        var d = ev.data;
        if (!d || d.__tltSandboxRead !== 1 || !frame || ev.source !== frame.contentWindow) return;
        done(typeof d.dataUrl === 'string' && d.dataUrl.indexOf('data:') === 0 ? d.dataUrl : null);
      } catch (e) {
        done(null);
      }
    }
    try {
      window.addEventListener('message', onMessage);
      frame = document.createElement('iframe');
      frame.setAttribute('sandbox', 'allow-scripts');
      frame.style.display = 'none';
      var code =
        'function send(v){try{parent.postMessage({__tltSandboxRead:1,dataUrl:v},"*");}catch(e){}}' +
        'try{fetch(' + JSON.stringify(String(url)) + ').then(function(r){return r.blob();}).then(function(b){' +
        'var fr=new FileReader();fr.onloadend=function(){send(String(fr.result||""));};' +
        'fr.onerror=function(){send("");};fr.readAsDataURL(b);}).catch(function(){send("");});}' +
        'catch(e){send("");}';
      frame.srcdoc = '<scr' + 'ipt>' + code.replace(/</g, '\\u003c') + '</scr' + 'ipt>';
      (document.body || document.documentElement).appendChild(frame);
      timer = setTimeout(function() { done(null); }, timeoutMs || 5000);
    } catch (e) {
      done(null);
    }
  }

  function sendDataUrl(name, dataUrl) {
    try {
      var comma = dataUrl.indexOf(',');
      if (comma < 0) { report('Download failed'); return; }
      var meta = dataUrl.substring(5, comma);
      var semi = meta.indexOf(';');
      var mime = semi > 0 ? meta.substring(0, semi) : 'application/octet-stream';
      sendFile(name || 'download', mime || 'application/octet-stream', dataUrl.substring(comma + 1));
    } catch (e) {
      report('Download failed');
    }
  }

  // ---- Top-frame download resolver ---------------------------------------
  function resolveTopBlob(href, name, mime, initialBlob, attempt) {
    if (href.indexOf('data:') === 0) {
      decodeDataUrl(href, name, mime);
      return;
    }
    if (href.indexOf('blob:') !== 0) {
      report('Download failed');
      return;
    }
    var blob = (initialBlob && typeof initialBlob.size === 'number') ? initialBlob : findBlob(href);
    if (blob) {
      readAndSend(blob, name, mime);
      return;
    }
    var tries = attempt || 0;
    if (tries < 4) {
      // Relay from a sandboxed frame may still be arriving.
      setTimeout(function() { resolveTopBlob(href, name, mime, null, tries + 1); }, 300);
      return;
    }
    fetch(href).then(function(response) {
      return response.blob();
    }).then(function(fetched) {
      readAndSend(fetched, name, mime);
    }).catch(function() {
      sandboxFetch(href, function(dataUrl) {
        if (dataUrl) sendDataUrl(name, dataUrl);
        else report('Download failed');
      });
    });
  }

  function startDownloadHere(href, name, mime) {
    if (!href) return;
    if (isTop()) {
      resolveTopBlob(href, name, mime, findBlob(href), 0);
      return;
    }
    var localBlob = null;
    try { if (window.__tltLocalBlobs && window.__tltLocalBlobs[href]) localBlob = window.__tltLocalBlobs[href]; } catch (e) {}
    if (!localBlob) localBlob = findBlob(href);
    try {
      window.parent.postMessage({
        __tltDownloadRequest: 1,
        href: String(href),
        name: String(name || 'download'),
        mime: String(mime || ''),
        blob: localBlob || null
      }, '*');
    } catch (e) {}
  }

  // Fallback entry point for the native DownloadListener.
  window.__tltDownloadBlobUrl = function(href, name, mime) {
    if (isTop()) resolveTopBlob(String(href || ''), name || 'download', mime || '', null, 0);
    else startDownloadHere(String(href || ''), name || 'download', mime || '');
  };

  // ---- Message relay / top handler ---------------------------------------
  try {
    window.addEventListener('message', function(ev) {
      try {
        var d = ev && ev.data;
        if (!d || typeof d !== 'object') return;

        if (d.__tltBlobRelay === 1) {
          if (typeof d.url !== 'string' || d.url.indexOf('blob:') !== 0) return;
          if (!(d.blob instanceof Blob)) return;
          putLocal(d.url, d.blob);
          if (isTop()) putRelay(d.url, d.blob);
          else window.parent.postMessage(d, '*');
          return;
        }

        if (d.__tltDownloadRequest === 1) {
          if (!isTop()) {
            window.parent.postMessage(d, '*');
            return;
          }
          var href = typeof d.href === 'string' ? d.href : '';
          var name = typeof d.name === 'string' ? d.name : 'download';
          var mime = typeof d.mime === 'string' ? d.mime : '';
          var blob = (d.blob instanceof Blob) ? d.blob : null;
          resolveTopBlob(href, name, mime, blob, 0);
        }
      } catch (e) {}
    });
  } catch (e) {}

  // ---- Anchor click interception (every frame) ---------------------------
  function looksLikeDownload(href, download) {
    if (!download) return false;
    return href.indexOf('blob:') === 0 || href.indexOf('data:') === 0;
  }

  try {
    if (!window.__tltAnchorClickPatched && window.HTMLAnchorElement && HTMLAnchorElement.prototype) {
      window.__tltAnchorClickPatched = true;
      var originalClick = HTMLAnchorElement.prototype.click;
      HTMLAnchorElement.prototype.click = function() {
        try {
          var href = this.href || this.getAttribute('href') || '';
          var download = this.getAttribute('download');
          if (!download) {
            try { download = this.download; } catch (e) { download = ''; }
          }
          if (looksLikeDownload(href, download)) {
            startDownloadHere(href, download, this.type || '');
            return;
          }
        } catch (e) {}
        return originalClick.apply(this, arguments);
      };
    }
  } catch (e) {}

  try {
    document.addEventListener('click', function(event) {
      try {
        var anchor = null;
        var path = event.composedPath ? event.composedPath() : [];
        for (var i = 0; i < path.length; i++) {
          var node = path[i];
          if (node && node.tagName && String(node.tagName).toUpperCase() === 'A') {
            anchor = node;
            break;
          }
        }
        if (!anchor && event.target && event.target.closest) {
          anchor = event.target.closest('a');
        }
        if (!anchor) return;
        var href = anchor.href || anchor.getAttribute('href') || '';
        var download = anchor.getAttribute('download');
        if (!download) {
          try { download = anchor.download; } catch (e) { download = ''; }
        }
        if (looksLikeDownload(href, download)) {
          event.preventDefault();
          event.stopPropagation();
          if (event.stopImmediatePropagation) event.stopImmediatePropagation();
          startDownloadHere(href, download, anchor.type || '');
        }
      } catch (e) {}
    }, true);
  } catch (e) {}
})();
"""

/** Escapes a string as a JS string literal for evaluateJavascript calls. */
fun jsStringLiteral(value: String): String = buildString {
    append('"')
    for (ch in value) {
        when (ch) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (ch.code >= 0x20) append(ch)
        }
    }
    append('"')
}
