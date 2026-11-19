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
    var paperCount = (n.papers && n.papers.length) || (n.paperUrl ? 1 : 0);
    var paper = paperCount
      ? '<span class="badge-paper">📰 报纸' + (paperCount > 1 ? ' ' + paperCount + '版' : '') + '</span>'
      : '';
    return '<div class="news-item' + (hasPic ? '' : ' no-pic') + '">' +
      '<a href="/detail.html?id=' + n.id + '">' +
      '<div class="info">' +
      '<div class="title">' + paper + esc(n.title) + '</div>' +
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

  /* 「每日阅读」：特殊入口，排在最后一个分类之后，点击进入图书室，不参与新闻筛选 */
  var READ_TAB = '每日阅读';

  function tabHref(c) {
    return c === READ_TAB ? '/books.html' : '/?category=' + encodeURIComponent(c);
  }
  function tabLabel(c) {
    return c === READ_TAB ? '每日阅读' : esc(c);
  }
  /* 图书室入口内容：窄屏只留 📖 图标（样式控制），宽屏显示完整文字 */
  function readTabInner() {
    return '<span class="rd-ico">📖</span><span class="rd-txt">每日阅读</span>';
  }
  function tabClass(c) {
    var cls = 'tab';
    if (c === READ_TAB) cls += ' tab-read';
    if (c === state.category) cls += ' active';
    return cls;
  }

  /* 分类标签：「全部」置最前，放得下的自动适配屏幕，放不下的收进「更多」下拉；
     「每日阅读」常驻最右侧（不参与溢出计算，窄屏也始终可见） */
  function renderTabs(cats) {
    var all = ['全部'].concat(cats || []);
    var W = $tabs.clientWidth || 375;

    // 第一步：全部渲染一遍，实测每个标签的真实宽度（避免估算误差撑破布局）
    var probe = '';
    all.forEach(function (c) {
      probe += '<a class="tab tab-probe" href="#">' + esc(c) + '</a>';
    });
    probe += '<a class="tab tab-read tab-probe" href="#">' + readTabInner() + '</a>';
    probe += '<button class="tab more-btn tab-probe" type="button">更多 ▾</button>';
    $tabs.innerHTML = probe;

    var nodes = $tabs.querySelectorAll('.tab-probe');
    var widths = [], total = 0, readW = 0, moreW = 0;
    for (var i = 0; i < nodes.length; i++) {
      var w = nodes[i].offsetWidth;
      if (i < all.length) { widths.push(w); total += w; }
      else if (i === all.length) { readW = w; }
      else { moreW = w; }
    }

    var shown = [], hidden = [];
    if (total + readW <= W) {
      shown = all;
    } else {
      // 给「每日阅读」和可能出现的「更多」留出位置
      var avail = W - readW - moreW;
      var used = 0;
      for (var j = 0; j < all.length; j++) {
        // 至少保证「全部」+ 一个分类可见
        if (used + widths[j] <= avail || shown.length < 2) {
          shown.push(all[j]);
          used += widths[j];
        } else {
          hidden.push(all[j]);
        }
      }
    }

    var html = '';
    shown.forEach(function (c) {
      html += '<a class="' + tabClass(c) + '" href="' + tabHref(c) + '">' + tabLabel(c) + '</a>';
    });
    // 常驻入口：始终排在最右（「更多」之前）
    html += '<a class="tab tab-read" href="/books.html" title="每日阅读 · 图书室">' + readTabInner() + '</a>';

    if (hidden.length) {
      var mActive = hidden.indexOf(state.category) > -1;
      html += '<button class="tab more-btn' + (mActive ? ' active' : '') + '" id="moreBtn" type="button">更多 ▾</button>';
    }
    $tabs.innerHTML = html;

    if (hidden.length) {
      var panel = document.createElement('div');
      panel.className = 'more-panel';      var ph = '';
      hidden.forEach(function (c) {
        var cls = c === state.category ? 'active' : '';
        ph += '<a class="' + cls + '" href="' + tabHref(c) + '">' + tabLabel(c) + '</a>';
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

  // 初始化：先渲染标签，再加载列表（避免「全部」被错误重置为第一个分类）
  var ready = fetch('/api/categories').then(function (r) { return r.json(); }).then(function (cats) {
    var list = (cats && cats.length) ? cats : ['人民日报'];
    renderTabs(list);
    // 「全部」是合法分类，只有真正的非法分类才回退到第一个
    if (state.category !== '全部' && list.indexOf(state.category) === -1) {
      state.category = list[0];
    }
    state.tabsReady = true;
  }).catch(function () {
    renderTabs(['人民日报']);
  });

  ready.then(function () { load(true); });

  $more.addEventListener('click', function () { load(false); });
  window.addEventListener('scroll', function () {
    if (window.innerHeight + window.scrollY >= document.body.offsetHeight - 200) {
      load(false);
    }
  });
})();
