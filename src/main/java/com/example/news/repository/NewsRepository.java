package com.example.news.repository;

import com.example.news.model.News;
import com.example.news.model.Paper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.math.BigInteger;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 新闻数据访问层（基于 JdbcTemplate + SQLite）
 */
@Repository
public class NewsRepository {

    private final JdbcTemplate jdbc;

    private static final RowMapper<Paper> PAPER_MAPPER = (rs, rowNum) -> {
        Paper p = new Paper();
        p.setId(rs.getLong("id"));
        p.setNewsId(rs.getLong("news_id"));
        p.setUrl(rs.getString("url"));
        p.setType(rs.getString("type"));
        p.setName(rs.getString("name"));
        p.setSize(rs.getLong("size"));
        p.setCreatedAt(rs.getString("created_at"));
        return p;
    };

    /** 按上传时的文件名排序（数字感知：第2版 会排在 第10版 之前） */
    private static final Collator ZH_COLLATOR = Collator.getInstance(Locale.CHINA);
    private static final Comparator<Paper> PAPER_ORDER = (a, b) -> {
        int c = comparePaperName(a.getName(), b.getName());
        if (c != 0) {
            return c;
        }
        Long ia = a.getId(), ib = b.getId();
        return Long.compare(ia == null ? 0L : ia, ib == null ? 0L : ib);
    };

    /** 自然排序：把连续数字当作数值比较，其余片段按中文习惯比较，名称为空的排最后 */
    public static int comparePaperName(String a, String b) {
        String x = a == null ? "" : a, y = b == null ? "" : b;
        if (x.isEmpty() || y.isEmpty()) {
            return x.isEmpty() == y.isEmpty() ? 0 : (x.isEmpty() ? 1 : -1);
        }
        int i = 0, j = 0;
        while (i < x.length() && j < y.length()) {
            boolean dx = Character.isDigit(x.charAt(i)), dy = Character.isDigit(y.charAt(j));
            if (dx && dy) {
                int si = i, sj = j;
                while (i < x.length() && Character.isDigit(x.charAt(i))) i++;
                while (j < y.length() && Character.isDigit(y.charAt(j))) j++;
                int c = new BigInteger(x.substring(si, i)).compareTo(new BigInteger(y.substring(sj, j)));
                if (c != 0) return c;
            } else {
                int si = i, sj = j;
                while (i < x.length() && !Character.isDigit(x.charAt(i))) i++;
                while (j < y.length() && !Character.isDigit(y.charAt(j))) j++;
                int c = ZH_COLLATOR.compare(x.substring(si, i), y.substring(sj, j));
                if (c != 0) return c;
            }
        }
        return Integer.compare(x.length() - i, y.length() - j);
    }

    private static final RowMapper<News> MAPPER = (rs, rowNum) -> {
        News n = new News();
        n.setId(rs.getLong("id"));
        n.setTitle(rs.getString("title"));
        n.setCategory(rs.getString("category"));
        n.setAuthor(rs.getString("author"));
        n.setCoverUrl(rs.getString("cover_url"));
        n.setContent(rs.getString("content"));
        n.setPaperUrl(rs.getString("paper_url"));
        n.setPaperType(rs.getString("paper_type"));
        n.setPaperName(rs.getString("paper_name"));
        n.setViews(rs.getLong("views"));
        n.setIsTop(rs.getInt("is_top"));
        Timestamp ts = rs.getTimestamp("created_at");
        n.setCreatedAt(ts == null ? null : ts.toLocalDateTime()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        return n;
    };

    public NewsRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 初始化表结构 */
    public void initSchema() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS news (
                    id         INTEGER PRIMARY KEY AUTOINCREMENT,
                    title      TEXT    NOT NULL,
                    category   TEXT    NOT NULL DEFAULT '人民日报',
                    author     TEXT    DEFAULT '本站编辑',
                    cover_url  TEXT,
                    content    TEXT    DEFAULT '',
                    views      INTEGER DEFAULT 0,
                    is_top     INTEGER DEFAULT 0,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """);
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_news_category ON news(category)");
        // 报纸版面附件字段（旧库自动补列，仅用于兼容历史数据）
        addColumnIfMissing("paper_url", "TEXT");
        addColumnIfMissing("paper_type", "TEXT");
        addColumnIfMissing("paper_name", "TEXT");

        // 一条新闻可挂多个报纸版面
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS news_paper (
                    id         INTEGER PRIMARY KEY AUTOINCREMENT,
                    news_id    INTEGER NOT NULL,
                    url        TEXT    NOT NULL,
                    type       TEXT,
                    name       TEXT,
                    size       INTEGER DEFAULT 0,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """);
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_paper_news ON news_paper(news_id)");

        // 把旧版的单版面数据迁移进新表（NOT EXISTS 保证重复启动幂等）
        jdbc.execute("""
                INSERT INTO news_paper(news_id, url, type, name, created_at)
                SELECT id, paper_url, paper_type, paper_name, CURRENT_TIMESTAMP FROM news
                WHERE paper_url IS NOT NULL AND paper_url <> ''
                  AND NOT EXISTS (SELECT 1 FROM news_paper p WHERE p.news_id = news.id AND p.url = news.paper_url)
                """);
        jdbc.execute("""
                UPDATE news SET paper_url = NULL, paper_type = NULL, paper_name = NULL
                WHERE paper_url IS NOT NULL AND paper_url <> ''
                  AND EXISTS (SELECT 1 FROM news_paper p WHERE p.news_id = news.id AND p.url = news.paper_url)
                """);
    }

    /** 旧数据库自动补齐新增字段（SQLite 不支持 ADD COLUMN IF NOT EXISTS） */
    private void addColumnIfMissing(String column, String type) {
        List<Map<String, Object>> cols = jdbc.queryForList("PRAGMA table_info(news)");
        for (Map<String, Object> c : cols) {
            if (column.equalsIgnoreCase(String.valueOf(c.get("name")))) {
                return;
            }
        }
        jdbc.execute("ALTER TABLE news ADD COLUMN " + column + " " + type);
    }

    public long count() {
        Long c = jdbc.queryForObject("SELECT COUNT(*) FROM news", Long.class);
        return c == null ? 0 : c;
    }

    /** 分页查询，可按分类过滤；置顶新闻排最前，其余按时间倒序 */
    public List<News> findPage(String category, int page, int size) {
        StringBuilder sql = new StringBuilder(
                "SELECT * FROM news");
        Object[] args;
        if (category != null && !category.isBlank() && !"全部".equals(category)) {
            sql.append(" WHERE category = ?");
            args = new Object[]{category};
        } else {
            args = new Object[]{};
        }
        sql.append(" ORDER BY is_top DESC, id DESC LIMIT ? OFFSET ?");
        Object[] full = new Object[args.length + 2];
        System.arraycopy(args, 0, full, 0, args.length);
        full[args.length] = size;
        full[args.length + 1] = (long) (page - 1) * size;
        List<News> list = jdbc.query(sql.toString(), MAPPER, full);
        fillPapers(list);
        return list;
    }

    /** 有封面的最新一条（焦点图） */
    public News findLatestWithCover(String category) {
        String sql = "SELECT * FROM news WHERE cover_url IS NOT NULL AND cover_url != ''";
        Object[] args;
        if (category != null && !category.isBlank() && !"全部".equals(category)) {
            sql += " AND category = ?";
            args = new Object[]{category};
        } else {
            args = new Object[]{};
        }
        sql += " ORDER BY id DESC LIMIT 1";
        List<News> list = jdbc.query(sql, MAPPER, args);
        fillPapers(list);
        return list.isEmpty() ? null : list.get(0);
    }

    public News findById(Long id) {
        List<News> list = jdbc.query("SELECT * FROM news WHERE id = ?", MAPPER, id);
        fillPapers(list);
        return list.isEmpty() ? null : list.get(0);
    }

    public List<String> findCategories() {
        return jdbc.queryForList(
                "SELECT category FROM news GROUP BY category ORDER BY MIN(id)", String.class);
    }

    public News insert(News n) {
        KeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(conn -> {
            PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO news(title, category, author, cover_url, content, views, is_top, created_at) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, n.getTitle());
            ps.setString(2, n.getCategory());
            ps.setString(3, n.getAuthor());
            ps.setString(4, n.getCoverUrl());
            ps.setString(5, n.getContent());
            ps.setLong(6, n.getViews() == null ? 0 : n.getViews());
            ps.setInt(7, n.getIsTop() == null ? 0 : n.getIsTop());
            ps.setTimestamp(8, Timestamp.valueOf(java.time.LocalDateTime.now()
                    .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))));
            return ps;
        }, kh);
        Number key = kh.getKey();
        if (key != null) {
            n.setId(key.longValue());
        }
        if (n.getCreatedAt() == null) {
            n.setCreatedAt(java.time.LocalDateTime.now().format(
                    java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        }
        insertPapers(n.getId(), n.getPapers());
        return n;
    }

    public int delete(Long id) {
        jdbc.update("DELETE FROM news_paper WHERE news_id = ?", id);
        return jdbc.update("DELETE FROM news WHERE id = ?", id);
    }

    public void increaseViews(Long id) {
        jdbc.update("UPDATE news SET views = views + 1 WHERE id = ?", id);
    }

    // ---------------- 报纸版面 ----------------

    /** 批量补齐新闻的版面列表（一次 IN 查询，避免列表页 N+1），结果按文件名自然排序 */
    private void fillPapers(List<News> newsList) {
        if (newsList == null || newsList.isEmpty()) {
            return;
        }
        Map<Long, News> byId = new LinkedHashMap<>();
        for (News n : newsList) {
            n.setPapers(new ArrayList<>());
            if (n.getId() != null) {
                byId.put(n.getId(), n);
            }
        }
        if (!byId.isEmpty()) {
            String marks = String.join(",", Collections.nCopies(byId.size(), "?"));
            List<Paper> papers = jdbc.query(
                    "SELECT * FROM news_paper WHERE news_id IN (" + marks + ")",
                    PAPER_MAPPER, byId.keySet().toArray());
            papers.sort(PAPER_ORDER);
            for (Paper p : papers) {
                News n = byId.get(p.getNewsId());
                if (n != null) {
                    n.getPapers().add(p);
                }
            }
        }
        for (News n : newsList) {
            // 兜底：尚未迁移的历史单版面数据
            if (n.getPapers().isEmpty() && n.getPaperUrl() != null && !n.getPaperUrl().isBlank()) {
                n.getPapers().add(new Paper(n.getPaperUrl(), n.getPaperType(), n.getPaperName(), null));
            }
            // 旧字段回填首版面，兼容仍读取 paperUrl 的调用方
            if (!n.getPapers().isEmpty()) {
                Paper first = n.getPapers().get(0);
                n.setPaperUrl(first.getUrl());
                n.setPaperType(first.getType());
                n.setPaperName(first.getName());
            }
        }
    }

    public List<Paper> findPapers(Long newsId) {
        List<Paper> papers = jdbc.query("SELECT * FROM news_paper WHERE news_id = ?", PAPER_MAPPER, newsId);
        papers.sort(PAPER_ORDER);
        return papers;
    }

    public Paper findPaper(Long newsId, Long paperId) {
        List<Paper> list = jdbc.query(
                "SELECT * FROM news_paper WHERE news_id = ? AND id = ?", PAPER_MAPPER, newsId, paperId);
        return list.isEmpty() ? null : list.get(0);
    }

    /** 新增版面（发布或编辑追加），成功后回填自增 id */
    public void insertPapers(Long newsId, List<Paper> papers) {
        if (newsId == null || papers == null || papers.isEmpty()) {
            return;
        }
        for (Paper p : papers) {
            KeyHolder kh = new GeneratedKeyHolder();
            jdbc.update(conn -> {
                PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO news_paper(news_id, url, type, name, size, created_at) " +
                                "VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP)",
                        Statement.RETURN_GENERATED_KEYS);
                ps.setLong(1, newsId);
                ps.setString(2, p.getUrl());
                ps.setString(3, p.getType());
                ps.setString(4, p.getName());
                ps.setLong(5, p.getSize() == null ? 0L : p.getSize());
                return ps;
            }, kh);
            Number key = kh.getKey();
            if (key != null) {
                p.setId(key.longValue());
            }
            p.setNewsId(newsId);
        }
    }

    /** 删除单个版面；返回被删记录（供上层回收磁盘文件） */
    public Paper deletePaper(Long newsId, Long paperId) {
        Paper p = findPaper(newsId, paperId);
        if (p != null) {
            jdbc.update("DELETE FROM news_paper WHERE news_id = ? AND id = ?", newsId, paperId);
        }
        return p;
    }

    public List<String> findPaperUrls(Long newsId) {
        return jdbc.queryForList("SELECT url FROM news_paper WHERE news_id = ?", String.class, newsId);
    }

    // ---------------- 后台管理 ----------------

    /** 组装筛选条件（分类 + 关键词） */
    private List<Object> buildWhere(StringBuilder where, String keyword, String category) {
        List<Object> args = new ArrayList<>();
        if (category != null && !category.isBlank() && !"全部".equals(category)) {
            where.append(" AND category = ?");
            args.add(category.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (title LIKE ? OR content LIKE ? OR author LIKE ?)");
            String kw = "%" + keyword.trim() + "%";
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        return args;
    }

    /** 后台检索：分类 + 关键词 + 分页 */
    public List<News> search(String keyword, String category, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = buildWhere(where, keyword, category);
        args.add(size);
        args.add((long) (page - 1) * size);
        List<News> list = jdbc.query("SELECT * FROM news" + where +
                " ORDER BY is_top DESC, id DESC LIMIT ? OFFSET ?", MAPPER, args.toArray());
        fillPapers(list);
        return list;
    }

    /** 后台检索总数（与 search 同条件） */
    public long countByFilter(String keyword, String category) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = buildWhere(where, keyword, category);
        Long c = jdbc.queryForObject("SELECT COUNT(*) FROM news" + where, Long.class, args.toArray());
        return c == null ? 0 : c;
    }

    /** 更新新闻（不修改 views 与 created_at） */
    public int update(News n) {
        return jdbc.update(
                "UPDATE news SET title = ?, category = ?, author = ?, cover_url = ?, content = ?, " +
                        "is_top = ? WHERE id = ?",
                n.getTitle(), n.getCategory(), n.getAuthor(), n.getCoverUrl(), n.getContent(),
                n.getIsTop() == null ? 0 : n.getIsTop(), n.getId());
    }

    /** 设置/取消头条 */
    public int updateTop(Long id, int isTop) {
        return jdbc.update("UPDATE news SET is_top = ? WHERE id = ?", isTop, id);
    }

    /** 看板统计数据 */
    public Map<String, Object> stats() {
        Map<String, Object> m = new LinkedHashMap<>();
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM news", Long.class);
        Long views = jdbc.queryForObject("SELECT IFNULL(SUM(views),0) FROM news", Long.class);
        Long topCnt = jdbc.queryForObject("SELECT COUNT(*) FROM news WHERE is_top = 1", Long.class);
        Long withCover = jdbc.queryForObject(
                "SELECT COUNT(*) FROM news WHERE cover_url IS NOT NULL AND cover_url != ''", Long.class);
        Long catCnt = jdbc.queryForObject("SELECT COUNT(DISTINCT category) FROM news", Long.class);
        Long today = jdbc.queryForObject(
                "SELECT COUNT(*) FROM news WHERE date(created_at/1000, 'unixepoch', 'localtime') = date('now', 'localtime')", Long.class);
        m.put("totalNews", total == null ? 0 : total);
        m.put("totalViews", views == null ? 0 : views);
        m.put("topCount", topCnt == null ? 0 : topCnt);
        m.put("withCover", withCover == null ? 0 : withCover);
        m.put("categoryCount", catCnt == null ? 0 : catCnt);
        m.put("todayCount", today == null ? 0 : today);

        // 分类分布
        List<Map<String, Object>> cats = jdbc.query(
                "SELECT category, COUNT(*) AS cnt, IFNULL(SUM(views),0) AS views " +
                        "FROM news GROUP BY category ORDER BY cnt DESC",
                (rs, i) -> {
                    Map<String, Object> c = new LinkedHashMap<String, Object>();
                    c.put("category", rs.getString("category"));
                    c.put("count", rs.getLong("cnt"));
                    c.put("views", rs.getLong("views"));
                    return c;
                });
        m.put("categoryStats", cats);

        // 近 7 天发布趋势（按日期升序）
        List<Map<String, Object>> trend = jdbc.query(
                "SELECT date(created_at/1000, 'unixepoch', 'localtime') AS d, COUNT(*) AS cnt FROM news " +
                        "WHERE date(created_at/1000, 'unixepoch', 'localtime') >= date('now', 'localtime', '-6 days') " +
                        "GROUP BY d ORDER BY d",
                (rs, i) -> {
                    Map<String, Object> t = new LinkedHashMap<String, Object>();
                    t.put("date", rs.getString("d"));
                    t.put("count", rs.getLong("cnt"));
                    return t;
                });
        m.put("publishTrend", trend);

        // 阅读量 Top5
        m.put("topViewed", jdbc.query("SELECT * FROM news ORDER BY views DESC, id DESC LIMIT 5", MAPPER));

        // 最新发布 5 条
        m.put("latest", jdbc.query("SELECT * FROM news ORDER BY id DESC LIMIT 5", MAPPER));
        return m;
    }
}
