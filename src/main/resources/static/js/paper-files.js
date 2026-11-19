/* 报纸版面多文件上传：文件名自然排序 + 列表渲染（admin.html / upload.html 共用） */
(function () {
  function esc(s) {
    return String(s == null ? '' : s)
      .replace(/&/g, '&amp;').replace(/</g, '&lt;')
      .replace(/>/g, '&gt;').replace(/"/g, '&quot;');
  }

  /* 数字感知的文件名比较：第2版.pdf 排在 第10版.pdf 之前 */
  function naturalCompare(a, b) {
    var x = String(a == null ? '' : a), y = String(b == null ? '' : b);
    if (!x || !y) return x === y ? 0 : (x ? -1 : 1);
    var i = 0, j = 0, isDigit = function (c) { return c >= '0' && c <= '9'; };
    while (i < x.length && j < y.length) {
      if (isDigit(x.charAt(i)) && isDigit(y.charAt(j))) {
        var si = i, sj = j;
        while (i < x.length && isDigit(x.charAt(i))) i++;
        while (j < y.length && isDigit(y.charAt(j))) j++;
        var na = parseInt(x.slice(si, i), 10), nb = parseInt(y.slice(sj, j), 10);
        if (na !== nb) return na < nb ? -1 : 1;
      } else {
        var sa = i, sb = j;
        while (i < x.length && !isDigit(x.charAt(i))) i++;
        while (j < y.length && !isDigit(y.charAt(j))) j++;
        var c = x.slice(sa, i).localeCompare(y.slice(sb, j), 'zh-Hans-CN');
        if (c) return c;
      }
    }
    return (x.length - i) - (y.length - j);
  }

  function fmtSize(bytes) {
    if (!bytes && bytes !== 0) return '';
    if (bytes < 1024) return bytes + ' B';
    if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(0) + ' KB';
    return (bytes / 1024 / 1024).toFixed(1) + ' MB';
  }

  function iconOf(name) {
    return /\.pdf$/i.test(name || '') ? '📄' : '🖼️';
  }

  /* 把 FileList/File[] 转成按文件名排序的普通数组 */
  function fromInput(fileList) {
    var arr = [];
    for (var i = 0; i < fileList.length; i++) arr.push(fileList[i]);
    arr.sort(function (a, b) { return naturalCompare(a.name, b.name); });
    return arr;
  }

  /* 校验扩展名与单文件大小，返回 {ok, files, error} */
  function validate(fileList, maxBytes) {
    var files = fromInput(fileList);
    var out = [];
    for (var i = 0; i < files.length; i++) {
      var f = files[i];
      if (!/\.(pdf|jpe?g|png|gif|webp)$/i.test(f.name)) {
        return { ok: false, error: '仅支持 PDF / jpg / png / gif / webp：' + f.name };
      }
      if (maxBytes && f.size > maxBytes) {
        return { ok: false, error: '文件不能超过 ' + Math.round(maxBytes / 1024 / 1024) + 'MB：' + f.name };
      }
      out.push(f);
    }
    return { ok: true, files: out };
  }

  /* 渲染待上传列表；onRemove(index) 由调用方提供 */
  function renderSelected(box, files, onRemove) {
    if (!box) return;
    if (!files.length) {
      box.innerHTML = '<div class="paper-file-empty">未选择文件</div>';
      return;
    }
    box.innerHTML = files.map(function (f, k) {
      return '<div class="paper-file-item" data-k="' + k + '">' +
        '<span class="pf-idx">' + (k + 1) + '.</span>' +
        '<span class="pf-ico">' + iconOf(f.name) + '</span>' +
        '<span class="pf-name">' + esc(f.name) + '</span>' +
        '<span class="pf-size">' + esc(fmtSize(f.size)) + '</span>' +
        (onRemove ? '<span class="pf-rm" data-rm="' + k + '" title="移除">×</span>' : '') +
        '</div>';
    }).join('');
    if (onRemove) {
      box.onclick = function (e) {
        var t = e.target.closest('[data-rm]');
        if (t) onRemove(parseInt(t.dataset.rm, 10));
      };
    }
  }

  /* 渲染已保存的版面列表（服务端已按文件名排序）；每项可查看/删除 */
  function renderSaved(box, papers, onDelete) {
    if (!box) return;
    if (!papers || !papers.length) {
      box.innerHTML = '<div class="paper-file-empty">暂无报纸版面</div>';
      return;
    }
    box.innerHTML = papers.map(function (p) {
      return '<div class="paper-file-item" data-pid="' + esc(p.id) + '">' +
        '<span class="pf-ico">' + iconOf(p.name) + '</span>' +
        '<a class="pf-name" href="' + esc(p.url) + '" target="_blank" rel="noopener">' + esc(p.name || '未命名') + '</a>' +
        '<span class="pf-size">' + esc(fmtSize(p.size)) + '</span>' +
        (onDelete ? '<span class="pf-rm" data-del="' + esc(p.id) + '" title="删除该版面">×</span>' : '') +
        '</div>';
    }).join('');
    if (onDelete) {
      box.onclick = function (e) {
        var t = e.target.closest('[data-del]');
        if (t) onDelete(t.dataset.del);
      };
    }
  }

  window.PaperFiles = {
    esc: esc, naturalCompare: naturalCompare, fmtSize: fmtSize, iconOf: iconOf,
    fromInput: fromInput, validate: validate,
    renderSelected: renderSelected, renderSaved: renderSaved
  };
})();
