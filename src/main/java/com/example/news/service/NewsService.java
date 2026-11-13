package com.example.news.service;

import com.example.news.config.FileStorage;
import com.example.news.model.News;
import com.example.news.repository.NewsRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * 新闻业务层：建表、种子数据、分页查询、发布（含封面图保存）
 */
@Service
public class NewsService {

    private static final Logger log = LoggerFactory.getLogger(NewsService.class);

    private static final DateTimeFormatter DTF = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 固定分类（按顺序） */
    public static final List<String> CATEGORIES = List.of(
            "人民日报", "解放军报", "光明日报", "环球时报", "中国青年报", "学习时报", "中国国防报");

    private final NewsRepository repo;

    private final FileStorage storage;

    public NewsService(NewsRepository repo, FileStorage storage) {
        this.repo = repo;
        this.storage = storage;
    }

    /** 应用启动时初始化表结构并写入示例数据 */
    public void init() {
        repo.initSchema();
        if (repo.count() == 0) {
            seed();
            log.info("已写入 {} 条示例新闻", repo.count());
        }
    }

    public List<News> findPage(String category, int page, int size) {
        return repo.findPage(category, Math.max(page, 1), Math.max(size, 1));
    }

    public News findById(Long id) {
        return repo.findById(id);
    }

    public void increaseViews(Long id) {
        repo.increaseViews(id);
    }

    public News findLatestWithCover(String category) {
        return repo.findLatestWithCover(category);
    }

    public List<String> categories() {
        // 固定顺序的七大报分类在前，数据库中新增的其他分类追加在后
        List<String> cats = new java.util.ArrayList<>(CATEGORIES);
        for (String c : repo.findCategories()) {
            if (!cats.contains(c)) {
                cats.add(c);
            }
        }
        return cats;
    }

    public News delete(Long id) {
        News n = repo.findById(id);
        if (n == null) {
            return null;
        }
        // 先删库记录，再回收磁盘文件：即使文件删除失败，也不会出现"有文件无记录"以外的更坏情况
        repo.delete(id);
        storage.deleteByUrl(n.getCoverUrl());
        storage.deleteByUrl(n.getPaperUrl());
        return n;
    }

    // ---------------- 后台管理 ----------------

    public List<News> search(String keyword, String category, int page, int size) {
        return repo.search(keyword, category, Math.max(page, 1), Math.max(size, 1));
    }

    public long countByFilter(String keyword, String category) {
        return repo.countByFilter(keyword, category);
    }

    public Map<String, Object> stats() {
        return repo.stats();
    }

    /** 设置/取消头条 */
    public News setTop(Long id, boolean top) {
        News n = repo.findById(id);
        if (n == null) {
            return null;
        }
        repo.updateTop(id, top ? 1 : 0);
        n.setIsTop(top ? 1 : 0);
        return n;
    }

    /**
     * 编辑新闻；coverFile / paperFile 非空时替换封面图与报纸版面，不传则保留原文件。
     */
    public News update(Long id, String title, String category, String author,
                       String content, Integer isTop,
                       MultipartFile coverFile, MultipartFile paperFile) throws IOException {
        News n = repo.findById(id);
        if (n == null) {
            return null;
        }
        if (title != null && !title.isBlank()) {
            n.setTitle(title.trim());
        }
        if (category != null && !category.isBlank()) {
            n.setCategory(category.trim());
        }
        if (author != null) {
            n.setAuthor(author.trim().isEmpty() ? "本站编辑" : author.trim());
        }
        if (content != null) {
            n.setContent(content.trim());
        }
        n.setIsTop(isTop == null ? 0 : isTop);

        String oldCover = n.getCoverUrl();
        String oldPaper = n.getPaperUrl();
        FileStorage.Stored cover = null;
        FileStorage.Stored paper = null;
        try {
            cover = storage.save(coverFile, "", FileStorage.IMAGE_EXTS);
            paper = storage.save(paperFile, "papers", FileStorage.PAPER_EXTS);
            if (cover != null) {
                n.setCoverUrl(cover.url());
            }
            if (paper != null) {
                n.setPaperUrl(paper.url());
                n.setPaperType(paper.isPdf() ? "pdf" : "image");
                n.setPaperName(paper.originalName());
            }
            repo.update(n);
        } catch (IOException | RuntimeException e) {
            // 数据库更新失败时，回收刚写入的新文件，避免产生孤儿文件
            discard(cover);
            discard(paper);
            throw e;
        }

        // 替换成功后再删除旧文件，保证更新失败时旧文件仍然可用
        if (cover != null) {
            storage.deleteByUrl(oldCover);
        }
        if (paper != null) {
            storage.deleteByUrl(oldPaper);
        }
        return n;
    }

    /** 回滚已落盘但未入库的文件 */
    private void discard(FileStorage.Stored... files) {
        for (FileStorage.Stored f : files) {
            if (f != null) {
                storage.deleteByUrl(f.url());
            }
        }
    }

    /**
     * 发布新闻。coverFile / paperFile 不为空时分别保存封面图与报纸版面。
     */
    public News publish(String title, String category, String author,
                        String content, Integer isTop,
                        MultipartFile coverFile, MultipartFile paperFile) throws IOException {
        FileStorage.Stored cover = null;
        FileStorage.Stored paper = null;
        try {
            cover = storage.save(coverFile, "", FileStorage.IMAGE_EXTS);
            paper = storage.save(paperFile, "papers", FileStorage.PAPER_EXTS);

            News n = new News();
            n.setTitle(title);
            n.setCategory(category);
            n.setAuthor(author);
            n.setContent(content);
            n.setIsTop(isTop == null ? 0 : isTop);
            n.setViews(0L);
            if (cover != null) {
                n.setCoverUrl(cover.url());
            }
            if (paper != null) {
                n.setPaperUrl(paper.url());
                n.setPaperType(paper.isPdf() ? "pdf" : "image");
                n.setPaperName(paper.originalName());
            }
            return repo.insert(n);
        } catch (IOException | RuntimeException e) {
            // 入库失败（如数据库忙、磁盘满）时把已写入的文件回滚，避免孤儿文件堆积
            discard(cover);
            discard(paper);
            throw e;
        }
    }

    // ---------------- 种子数据 ----------------

    private void seed() {
        insertSeed("国产大飞机 C919 累计交付突破百架，商业运营航线持续扩容",
                "人民日报", "本站编辑", "头条",
                "img/cover1.svg", 3862L);
        insertSeed("新一代人工智能开放平台上线，中小企业可免费调用基础模型能力",
                "解放军报", "科技日报", null,
                "img/cover2.svg", 1520L);
        insertSeed("多地秋季校园招聘启动，数字经济岗位需求同比增长两成",
                "光明日报", "教育新闻", null,
                "img/cover3.svg", 863L);
        insertSeed("全国铁路秋季调图后新增多条旅游专线，助力假日出行",
                "环球时报", "交通发布", null, null, 431L);
        insertSeed("沪深两市三大指数集体收涨，科技板块领涨两市",
                "中国青年报", "证券时报", null,
                "img/cover4.svg", 1204L);
        insertSeed("城市马拉松赛季开启，超十万人报名周末赛事",
                "学习时报", "体育周报", null, null, 675L);
        insertSeed("多地博物馆推出夜场特展，沉浸式体验受年轻人追捧",
                "中国国防报", "文化观察", null,
                "img/cover5.svg", 928L);
        insertSeed("量子计算原型机完成新一轮升级，求解速度再提升一个数量级",
                "人民日报", "科学快讯", null,
                "img/cover6.svg", 2107L);
    }

    private void insertSeed(String title, String category, String author,
                            String tag, String cover, Long views) {
        News n = new News();
        n.setTitle(title);
        n.setCategory(category);
        n.setAuthor(author);
        n.setCoverUrl(cover);
        n.setViews(views);
        n.setIsTop("头条".equals(tag) ? 1 : 0);
        n.setContent(String.format(
                "%s。这是示例新闻正文，用于演示手机版新闻页面的排版效果。\n\n"
                        + "据相关负责人介绍，今年以来相关领域进展显著，多项关键指标创历史新高。"
                        + "业内专家表示，随着政策支持力度持续加大、产业链协同不断深化，"
                        + "未来还将有更多成果落地。\n\n"
                        + "报道指出，下一步将围绕高质量发展要求，聚焦关键技术攻关与场景应用推广，"
                        + "让更多成果惠及广大群众。\n\n（本文为演示用途的示例内容）",
                title));
        n.setCreatedAt(LocalDateTime.now().minusHours(repo.count() * 5 + 3).format(DTF));
        repo.insert(n);
    }
}
