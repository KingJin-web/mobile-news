package com.example.news.repository;

import com.example.news.model.Book;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 图书数据访问层
 */
@Repository
public class BookRepository {

    private static final DateTimeFormatter DTF = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JdbcTemplate jdbc;

    private static final RowMapper<Book> MAPPER = (rs, rowNum) -> {
        Book b = new Book();
        b.setId(rs.getLong("id"));
        b.setTitle(rs.getString("title"));
        b.setAuthor(rs.getString("author"));
        b.setCoverUrl(rs.getString("cover_url"));
        b.setFileUrl(rs.getString("file_url"));
        b.setFileType(rs.getString("file_type"));
        b.setFileName(rs.getString("file_name"));
        b.setFileSize(rs.getLong("file_size"));
        Timestamp ts = rs.getTimestamp("created_at");
        b.setCreatedAt(ts == null ? null : ts.toLocalDateTime().format(DTF));
        return b;
    };

    public BookRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 初始化表结构（幂等） */
    public void initSchema() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS book (
                    id         INTEGER PRIMARY KEY AUTOINCREMENT,
                    title      TEXT    NOT NULL,
                    author     TEXT    DEFAULT '',
                    cover_url  TEXT,
                    file_url   TEXT    NOT NULL,
                    file_type  TEXT    NOT NULL,
                    file_name  TEXT,
                    file_size  INTEGER DEFAULT 0,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """);
    }

    public long count() {
        Long c = jdbc.queryForObject("SELECT COUNT(*) FROM book", Long.class);
        return c == null ? 0 : c;
    }

    /** 列表：最新上传在前 */
    public List<Book> findAll() {
        return jdbc.query("SELECT * FROM book ORDER BY id DESC", MAPPER);
    }

    public Book findById(Long id) {
        List<Book> list = jdbc.query("SELECT * FROM book WHERE id = ?", MAPPER, id);
        return list.isEmpty() ? null : list.get(0);
    }

    public Book insert(Book b) {
        KeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(conn -> {
            PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO book(title, author, cover_url, file_url, file_type, file_name, file_size, created_at) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, b.getTitle());
            ps.setString(2, b.getAuthor());
            ps.setString(3, b.getCoverUrl());
            ps.setString(4, b.getFileUrl());
            ps.setString(5, b.getFileType());
            ps.setString(6, b.getFileName());
            ps.setLong(7, b.getFileSize() == null ? 0 : b.getFileSize());
            ps.setTimestamp(8, Timestamp.valueOf(LocalDateTime.now().format(DTF)));
            return ps;
        }, kh);
        Number key = kh.getKey();
        if (key != null) {
            b.setId(key.longValue());
        }
        b.setCreatedAt(LocalDateTime.now().format(DTF));
        return b;
    }

    /** 更新（不修改 created_at） */
    public int update(Book b) {
        return jdbc.update(
                "UPDATE book SET title = ?, author = ?, cover_url = ?, file_url = ?, " +
                        "file_type = ?, file_name = ?, file_size = ? WHERE id = ?",
                b.getTitle(), b.getAuthor(), b.getCoverUrl(), b.getFileUrl(),
                b.getFileType(), b.getFileName(), b.getFileSize(), b.getId());
    }

    public int delete(Long id) {
        return jdbc.update("DELETE FROM book WHERE id = ?", id);
    }
}
