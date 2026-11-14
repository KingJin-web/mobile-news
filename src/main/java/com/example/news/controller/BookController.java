package com.example.news.controller;

import com.example.news.model.Book;
import com.example.news.service.BookService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 图书 REST 接口
 */
@RestController
@RequestMapping("/api/books")
@CrossOrigin
public class BookController {

    private final BookService service;

    public BookController(BookService service) {
        this.service = service;
    }

    /** 图书列表（书架） */
    @GetMapping
    public List<Book> list() {
        return service.findAll();
    }

    /** 图书详情 */
    @GetMapping("/{id}")
    public ResponseEntity<Book> detail(@PathVariable Long id) {
        Book b = service.findById(id);
        return b == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(b);
    }

    /** TXT 书籍全文（自动识别编码，统一返回 UTF-8） */
    @GetMapping("/{id}/text")
    public ResponseEntity<?> text(@PathVariable Long id) throws IOException {
        Book b = service.findById(id);
        if (b == null) {
            return ResponseEntity.notFound().build();
        }
        try {
            String text = service.readText(b);
            return ResponseEntity.ok()
                    .contentType(new MediaType("text", "plain", StandardCharsets.UTF_8))
                    .body(text);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** 上传图书：multipart（title 必填；author、cover 可选；file 必填 pdf/txt） */
    @PostMapping
    public ResponseEntity<?> upload(@RequestParam String title,
                                    @RequestParam(defaultValue = "") String author,
                                    @RequestParam(required = false) MultipartFile cover,
                                    @RequestParam(required = false) MultipartFile file) throws IOException {
        if (title == null || title.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "书名不能为空"));
        }
        try {
            return ResponseEntity.ok(service.upload(title.trim(), author, cover, file));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** 编辑图书（title/author 可改；cover/file 不传则保留） */
    @PutMapping("/{id}")
    public ResponseEntity<?> update(@PathVariable Long id,
                                    @RequestParam(required = false) String title,
                                    @RequestParam(required = false) String author,
                                    @RequestParam(required = false) MultipartFile cover,
                                    @RequestParam(required = false) MultipartFile file) throws IOException {
        try {
            Book b = service.update(id, title, author, cover, file);
            return b == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(b);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** 删除图书（同时清理磁盘文件） */
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, Object>> delete(@PathVariable Long id) {
        Book b = service.delete(id);
        if (b == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(Map.of("deleted", true, "id", id, "title", b.getTitle()));
    }
}
