/* 首页逻辑：分类标签 + 焦点图 + 头条 + 新闻列表（分页加载） */
(function () {
  var state = {
    category: new URLSearchParams(location.search).get('category') || '人民日报',
    page: 0,
    size: 10,
    loading: false,
    done: false
  };

  var $tabs = document.getElementById('tabs');
  var $list = document.getElementById('newsList');
  var $more = document.getElementById('loadMore');
  var $feat = document.getElementById('featured');
  var $top = document.getElementById('topItem');

  function fmtTime(dt) {
    if (!dt) return '';
    var parts = dt.split(' ');
    var d = parts[0].slice(5);       // MM-dd
    var t = parts[1] ? parts[1].slice(0, 5) : '';
    var today = new Date().toISOString().slice(0, 10);
    return parts[0] === today ? ('今天 ' + t) : (d + ' ' + t);
  }

  function esc(s) {
    return String(s == null ? '' : s)
      .replace(/&/g, '&amp;').replace(/</g, '&lt;')
      .replace(/>/g, '&gt;').replace(/"/g, '&quot;');
  }

  function itemHtml(n) {
    var hasPic = n.coverUrl && n.coverUrl !== '';
    var img = hasPic
      ? '<img class="thumb" src="' + esc(n.coverUrl) + '" loading="lazy" alt="">'
      : '';
    return '<div class="news-item' + (hasPic ? '' : ' no-pic') + '">' +
      '<a href="/detail.html?id=' + n.id + '">' +
      '<div class="info">' +
      '<div class="title">' + esc(n.title) + '</div>' +
      '<div class="meta"><span class="cat">' + esc(n.category) + '</span>' +
      esc(n.author || '') + ' · ' + fmtTime(n.createdAt) +
      (n.views ? ' · ' + n.views + '阅' : '') + '</div>' +
      '</div>' + img + '</a></div>';
  }

  function renderFeatured(list, featured) {
    // 焦点图：接口返回的 featured（有封面的最新一条）
    if (featured) {
      $feat.style.display = '';
      document.getElementById('featuredLink').href = '/detail.html?id=' + featured.id;
      document.getElementById('featuredImg').src = featured.coverUrl;
      document.getElementById('featuredTitle').textContent = featured.title;
    } else {
      $feat.style.display = 'none';
    }
    // 头条：置顶的那条（若有封面且已作为焦点图展示，仍然显示头条条目）
    var top = null;
    for (var i = 0; i < list.length; i++) {
      if (list[i].isTop) { top = list[i]; break; }
    }
    if (top) {
      $top.style.display = '';
      document.getElementById('topLink').href = '/detail.html?id=' + top.id;
      document.getElementById('topTitle').textContent = top.title;
    } else {
      $top.style.display = 'none';
    }
  }

  function load(reset) {
    if (state.loading || state.done) return;
    state.loading = true;
    if (reset) { state.page = 1; state.done = false; $list.innerHTML = ''; $more.textContent = '加载中…'; }
    else { state.page++; }

    var url = '/api/news?category=' + encodeURIComponent(state.category) +
      '&page=' + state.page + '&size=' + state.size;

    fetch(url).then(function (r) { return r.json(); }).then(function (data) {
      var list = data.list || [];
      if (state.page === 1) {
        renderFeatured(list, data.featured);
      }
      var html = '';
      for (var i = 0; i < list.length; i++) {
        // 头条条目已在上方单独展示，列表里仍然保留（与门户网站一致）
        html += itemHtml(list[i]);
      }
      $list.insertAdjacentHTML('beforeend', html);
      if (list.length < state.size) {
        state.done = true;
        $more.textContent = list.length === 0 && state.page === 1 ? '暂无新闻，点击底部「发布」添加' : '— 已经到底啦 —';
      } else {
        $more.textContent = '上拉或点击加载更多';
      }
      state.loading = false;
    }).catch(function () {
      $more.textContent = '加载失败，请刷新重试';
      state.loading = false;
    });
  }

  /* 分类标签：「全部」置最前，放得下的自动适配屏幕，放不下的收进「更多」下拉 */
  function renderTabs(cats) {
    var all = ['全部'].concat(cats || []);
    var W = $tabs.clientWidth || 375;

    // 估算每个标签宽度（中文字符约 16px + 左右内边距）
    function w(c) { return c.length * 16 + 28; }

    var total = 0;
    all.forEach(function (c) { total += w(c); });

    var MORE_W = 64; // 「更多 ▾」按钮预留宽度
    var shown = [], hidden = [];

    if (total <= W) {
      shown = all;
    } else {
      var used = 0;
      for (var i = 0; i < all.length; i++) {
        var c = all[i];
        // 至少保证「全部」+ 一个分类可见
        if (used + w(c) + MORE_W <= W || shown.length < 2) {
          shown.push(c);
          used += w(c);
        } else {
          hidden.push(c);
        }
      }
    }

    var html = '';
    shown.forEach(function (c) {
      var cls = c === state.category ? 'tab active' : 'tab';
      html += '<a class="' + cls + '" href="/?category=' + encodeURIComponent(c) + '">' + esc(c) + '</a>';
    });

    if (hidden.length) {
      var mActive = hidden.indexOf(state.category) > -1;
      html += '<button class="tab more-btn' + (mActive ? ' active' : '') + '" id="moreBtn" type="button">更多 ▾</button>';
    }
    $tabs.innerHTML = html;

    if (hidden.length) {
      var panel = document.createElement('div');
      panel.className = 'more-panel';
      var ph = '';
      hidden.forEach(function (c) {
        var cls = c === state.category ? 'active' : '';
        ph += '<a class="' + cls + '" href="/?category=' + encodeURIComponent(c) + '">' + esc(c) + '</a>';
      });
      panel.innerHTML = ph;
      $tabs.appendChild(panel);

      document.getElementById('moreBtn').addEventListener('click', function (e) {
        e.stopPropagation();
        panel.classList.toggle('open');
        this.classList.toggle('open');
      });
      document.addEventListener('click', function (e) {
        if (!e.target.closest('.tabs')) {
          panel.classList.remove('open');
          var btn = document.getElementById('moreBtn');
          if (btn) btn.classList.remove('open');
        }
      });
    }
  }

  // 初始化
  fetch('/api/categories').then(function (r) { return r.json(); }).then(function (cats) {
    renderTabs(cats && cats.length ? cats : ['人民日报']);
    if (cats && cats.indexOf(state.category) === -1) state.category = '人民日报';
  }).catch(function () {
    renderTabs(['人民日报']);
  });

  load(true);

  $more.addEventListener('click', function () { load(false); });
  window.addEventListener('scroll', function () {
    if (window.innerHeight + window.scrollY >= document.body.offsetHeight - 200) {
      load(false);
    }
  });
})();
