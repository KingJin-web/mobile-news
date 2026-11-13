package com.example.news.controller;

import com.example.news.model.News;
import com.example.news.service.NewsService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 新闻 REST 接口
 */
@RestController
@RequestMapping("/api")
@CrossOrigin
public class NewsController {

    private final NewsService service;

    public NewsController(NewsService service) {
        this.service = service;
    }

    /** 分类列表（要闻置顶） */
    @GetMapping("/categories")
    public List<String> categories() {
        return service.categories();
    }

    /** 新闻列表：/api/news?category=要闻&keyword=xx&page=1&size=10 */
    @GetMapping("/news")
    public Map<String, Object> list(@RequestParam(required = false) String category,
                                    @RequestParam(required = false) String keyword,
                                    @RequestParam(defaultValue = "1") int page,
                                    @RequestParam(defaultValue = "10") int size) {
        List<News> list = service.search(keyword, category, page, size);
        News featured = page == 1 ? service.findLatestWithCover(category) : null;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("page", page);
        result.put("size", size);
        result.put("list", list);
        result.put("total", service.countByFilter(keyword, category));
        result.put("featured", featured);
        return result;
    }

    /** 新闻详情（自增浏览量） */
    @GetMapping("/news/{id}")
    public ResponseEntity<News> detail(@PathVariable Long id) {
        News n = service.findById(id);
        if (n == null) {
            return ResponseEntity.notFound().build();
        }
        service.increaseViews(id);
        n.setViews((n.getViews() == null ? 0 : n.getViews()) + 1);
        return ResponseEntity.ok(n);
    }

    /** 上传/发布新闻：multipart 表单（cover 封面图、paper 报纸版面 PDF/图片，均可选） */
    @PostMapping("/news")
    public ResponseEntity<?> publish(@RequestParam String title,
                                     @RequestParam(defaultValue = "人民日报") String category,
                                     @RequestParam(defaultValue = "本站编辑") String author,
                                     @RequestParam(defaultValue = "") String content,
                                     @RequestParam(defaultValue = "0") Integer isTop,
                                     @RequestParam(required = false) MultipartFile cover,
                                     @RequestParam(required = false) MultipartFile paper) throws IOException {
        if (title == null || title.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "标题不能为空"));
        }
        try {
            News n = service.publish(title.trim(), category, author.trim(), content.trim(),
                    isTop, cover, paper);
            return ResponseEntity.ok(n);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** 删除新闻 */
    @DeleteMapping("/news/{id}")
    public ResponseEntity<Map<String, Object>> delete(@PathVariable Long id) {
        News n = service.delete(id);
        if (n == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(Map.of("deleted", true, "id", id, "title", n.getTitle()));
    }

    // ---------------- 后台管理 ----------------

    /** 看板统计 */
    @GetMapping("/stats")
    public Map<String, Object> stats() {
        return service.stats();
    }

    /** 编辑新闻（multipart，cover / paper 可选，不传则保留原文件） */
    @PutMapping("/news/{id}")
    public ResponseEntity<?> update(@PathVariable Long id,
                                    @RequestParam(required = false) String title,
                                    @RequestParam(required = false) String category,
                                    @RequestParam(required = false) String author,
                                    @RequestParam(required = false) String content,
                                    @RequestParam(defaultValue = "0") Integer isTop,
                                    @RequestParam(required = false) MultipartFile cover,
                                    @RequestParam(required = false) MultipartFile paper) throws IOException {
        try {
            News n = service.update(id, title, category, author, content, isTop, cover, paper);
            if (n == null) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.ok(n);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** 设置/取消头条：/api/news/{id}/top?isTop=1 */
    @PutMapping("/news/{id}/top")
    public ResponseEntity<Map<String, Object>> setTop(@PathVariable Long id,
                                                      @RequestParam(defaultValue = "1") Integer isTop) {
        News n = service.setTop(id, isTop != null && isTop == 1);
        if (n == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(Map.of("id", id, "isTop", n.getIsTop()));
    }
}
