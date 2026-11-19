/* 上传加载蒙层：真实上传进度 + 完成/失败自动关闭
   用法：UploadMask.request(url, { method, body: FormData, title })
   返回一个 Promise，resolve 的对象与 fetch 的 Response 兼容（ok / status / json() / text()）。 */
(function () {
  'use strict';

  var STYLE_ID = 'upload-mask-style';
  var style = ''
    + '.um-mask{position:fixed;inset:0;z-index:99999;display:flex;align-items:center;'
    + 'justify-content:center;background:rgba(12,18,8,.66);backdrop-filter:blur(3px);'
    + '-webkit-backdrop-filter:blur(3px);opacity:0;visibility:hidden;'
    + 'transition:opacity .22s,visibility .22s;font-family:"PingFang SC","Microsoft YaHei",sans-serif;}'
    + '.um-mask.show{opacity:1;visibility:visible;}'
    + '.um-card{width:min(330px,86vw);padding:26px 26px 22px;text-align:center;'
    + 'background:#f7f5e8;border:1px solid #c9a227;border-radius:4px;'
    + 'box-shadow:0 18px 50px rgba(0,0,0,.5),inset 0 0 0 3px rgba(44,68,38,.08);}'
    + '.um-spin{width:38px;height:38px;margin:0 auto 16px;border-radius:50%;'
    + 'border:3px solid rgba(44,68,38,.18);border-top-color:#2c4426;'
    + 'animation:um-rot .8s linear infinite;}'
    + '@keyframes um-rot{to{transform:rotate(360deg);}}'
    + '.um-title{font-size:15px;font-weight:700;color:#2c4426;letter-spacing:1px;}'
    + '.um-sub{margin-top:6px;font-size:12px;color:#8a8467;min-height:16px;'
    + 'font-variant-numeric:tabular-nums;}'
    + '.um-bar{margin-top:16px;height:8px;border-radius:5px;background:#e3dec7;overflow:hidden;}'
    + '.um-fill{height:100%;width:0;border-radius:5px;'
    + 'background:linear-gradient(90deg,#2c4426,#c9a227);transition:width .18s ease;}'
    + '.um-foot{margin-top:14px;font-size:11px;color:#a49c7d;letter-spacing:.5px;}'
    + '.um-mask.done .um-spin{border-top-color:#c80000;animation-duration:1.4s;}';

  var mask = null, els = null, shownAt = 0, hideTimer = null, minTimer = null;

  function build() {
    if (mask) return;
    if (!document.getElementById(STYLE_ID)) {
      var st = document.createElement('style');
      st.id = STYLE_ID;
      st.textContent = style;
      document.head.appendChild(st);
    }
    mask = document.createElement('div');
    mask.className = 'um-mask';
    mask.innerHTML = ''
      + '<div class="um-card">'
      + '  <div class="um-spin"></div>'
      + '  <div class="um-title" id="umTitle">正在上传…</div>'
      + '  <div class="um-sub" id="umSub">正在准备文件…</div>'
      + '  <div class="um-bar"><div class="um-fill" id="umFill"></div></div>'
      + '  <div class="um-foot" id="umFoot">上传过程中请勿关闭页面</div>'
      + '</div>';
    document.body.appendChild(mask);
    els = {
      title: mask.querySelector('#umTitle'),
      sub: mask.querySelector('#umSub'),
      fill: mask.querySelector('#umFill'),
      foot: mask.querySelector('#umFoot')
    };
  }

  function fmt(n) {
    if (n < 1024) return n + ' B';
    if (n < 1048576) return (n / 1024).toFixed(0) + ' KB';
    return (n / 1048576).toFixed(1) + ' MB';
  }

  function show(title) {
    build();
    clearTimeout(hideTimer);
    clearTimeout(minTimer);
    shownAt = Date.now();
    els.title.textContent = title || '正在上传…';
    els.sub.textContent = '正在准备文件…';
    els.fill.style.width = '0%';
    els.foot.textContent = '上传过程中请勿关闭页面';
    mask.classList.remove('done');
    mask.classList.add('show');
  }

  function progress(pct, text) {
    if (!els) return;
    els.fill.style.width = Math.max(0, Math.min(100, pct)) + '%';
    els.sub.textContent = text || (Math.round(pct) + '%');
  }

  function hide(finalText, cb) {
    if (!mask) { if (cb) cb(); return; }
    clearTimeout(hideTimer);
    clearTimeout(minTimer);
    // 至少展示 380ms，避免小文件一闪而过让人以为没生效
    var wait = Math.max(0, 380 - (Date.now() - shownAt));
    minTimer = setTimeout(function () {
      progress(100, finalText || '处理完成');
      hideTimer = setTimeout(function () {
        mask.classList.remove('show', 'done');
        if (cb) cb();          // 蒙层完全淡出后再交回业务代码，避免提示被遮住
      }, 260);
    }, wait);
  }

  /** 与 fetch 相似的请求；用 XHR 才能拿到真实上传进度 */
  function request(url, opts) {
    opts = opts || {};
    return new Promise(function (resolve, reject) {
      show(opts.title);
      var xhr = new XMLHttpRequest();
      xhr.open(opts.method || 'POST', url, true);
      xhr.responseType = 'text';
      if (xhr.upload) {
        xhr.upload.addEventListener('progress', function (e) {
          if (e.lengthComputable) {
            var p = e.loaded / e.total * 100;
            progress(p, fmt(e.loaded) + ' / ' + fmt(e.total) + ' · ' + Math.round(p) + '%');
            if (p >= 99.9) els.foot.textContent = '文件已送达，正在处理…';
          } else if (e.loaded) {
            els.sub.textContent = '已上传 ' + fmt(e.loaded) + '…';
          }
        });
      }
      function finish(cb, finalText) {
        hide(finalText, cb);   // 蒙层淡出后再把结果交回业务代码
      }
      xhr.onload = function () {
        var text = xhr.responseText || '';
        var ok = xhr.status >= 200 && xhr.status < 300;
        var resp = {
          ok: ok,
          status: xhr.status,
          json: function () {
            return Promise.resolve().then(function () { return text ? JSON.parse(text) : null; });
          },
          text: function () { return Promise.resolve(text); }
        };
        finish(function () { resolve(resp); }, ok ? '处理完成' : '上传未成功');
      };
      xhr.onerror = function () {
        finish(function () { reject(new Error('网络错误，请重试')); }, '网络错误');
      };
      xhr.onabort = function () {
        finish(function () { reject(new Error('上传已取消')); }, '上传已取消');
      };
      try {
        xhr.send(opts.body || null);
      } catch (e) {
        finish(function () { reject(e); }, '上传未成功');
      }
    });
  }

  window.UploadMask = { request: request, show: show, progress: progress, hide: hide };
})();
