package com.example.news.service;

import com.example.news.config.FileStorage;
import com.example.news.model.Book;
import com.example.news.repository.BookRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/**
 * 图书业务层：上传（PDF/TXT）、编辑、删除、TXT 内容读取（自动识别 UTF-8/GBK 编码）。
 */
@Service
public class BookService {

    private static final Logger log = LoggerFactory.getLogger(BookService.class);

    /** TXT 上限 20MB（再大浏览器端分页压力过高）；PDF 上限 100MB */
    private static final long MAX_TXT_BYTES = 20L * 1024 * 1024;
    private static final long MAX_PDF_BYTES = 100L * 1024 * 1024;
    private static final long MAX_COVER_BYTES = 10L * 1024 * 1024;

    private final BookRepository repo;
    private final FileStorage storage;

    public BookService(BookRepository repo, FileStorage storage) {
        this.repo = repo;
        this.storage = storage;
    }

    /** 启动初始化：建表 + 写入一本示例书 */
    public void init() {
        repo.initSchema();
        if (repo.count() == 0) {
            seed();
            log.info("已写入 {} 本示例图书", repo.count());
        }
    }

    public List<Book> findAll() {
        return repo.findAll();
    }

    public Book findById(Long id) {
        return repo.findById(id);
    }

    /**
     * 上传图书：bookFile 必填（PDF/TXT），coverFile 可选。
     */
    public Book upload(String title, String author, MultipartFile coverFile,
                       MultipartFile bookFile) throws IOException {
        if (bookFile == null || bookFile.isEmpty()) {
            throw new IllegalArgumentException("请选择书籍文件（PDF 或 TXT）");
        }
        String ext = bookExtOf(bookFile.getOriginalFilename());
        long max = ".txt".equals(ext) ? MAX_TXT_BYTES : MAX_PDF_BYTES;

        FileStorage.Stored cover = null;
        FileStorage.Stored file = null;
        try {
            cover = storage.save(coverFile, "books/covers", FileStorage.IMAGE_EXTS, MAX_COVER_BYTES);
            file = storage.save(bookFile, "books", FileStorage.BOOK_EXTS, max);

            Book b = new Book();
            b.setTitle(title.trim());
            b.setAuthor(author == null || author.isBlank() ? "佚名" : author.trim());
            if (cover != null) {
                b.setCoverUrl(cover.url());
            }
            b.setFileUrl(file.url());
            b.setFileType(file.isPdf() ? "pdf" : "txt");
            b.setFileName(file.originalName());
            b.setFileSize(file.size());
            return repo.insert(b);
        } catch (IOException | RuntimeException e) {
            discard(cover);
            discard(file);
            throw e;
        }
    }

    /**
     * 编辑图书：书名/作者直接改；coverFile / bookFile 非空时替换，替换成功后删除旧文件。
     */
    public Book update(Long id, String title, String author,
                       MultipartFile coverFile, MultipartFile bookFile) throws IOException {
        Book b = repo.findById(id);
        if (b == null) {
            return null;
        }
        if (title != null && !title.isBlank()) {
            b.setTitle(title.trim());
        }
        if (author != null) {
            b.setAuthor(author.trim().isEmpty() ? "佚名" : author.trim());
        }

        String oldCover = b.getCoverUrl();
        String oldFile = b.getFileUrl();
        FileStorage.Stored cover = null;
        FileStorage.Stored file = null;
        try {
            cover = storage.save(coverFile, "books/covers", FileStorage.IMAGE_EXTS, MAX_COVER_BYTES);
            if (bookFile != null && !bookFile.isEmpty()) {
                String ext = bookExtOf(bookFile.getOriginalFilename());
                long max = ".txt".equals(ext) ? MAX_TXT_BYTES : MAX_PDF_BYTES;
                file = storage.save(bookFile, "books", FileStorage.BOOK_EXTS, max);
            }
            if (cover != null) {
                b.setCoverUrl(cover.url());
            }
            if (file != null) {
                b.setFileUrl(file.url());
                b.setFileType(file.isPdf() ? "pdf" : "txt");
                b.setFileName(file.originalName());
                b.setFileSize(file.size());
            }
            repo.update(b);
        } catch (IOException | RuntimeException e) {
            discard(cover);
            discard(file);
            throw e;
        }

        if (cover != null) {
            storage.deleteByUrl(oldCover);
        }
        if (file != null) {
            storage.deleteByUrl(oldFile);
        }
        return b;
    }

    /** 删除图书并清理磁盘文件 */
    public Book delete(Long id) {
        Book b = repo.findById(id);
        if (b == null) {
            return null;
        }
        repo.delete(id);
        storage.deleteByUrl(b.getCoverUrl());
        storage.deleteByUrl(b.getFileUrl());
        return b;
    }

    /**
     * 读取 TXT 书籍全文：自动识别 UTF-8 / GBK 编码（中文 TXT 小说常见 GBK）。
     */
    public String readText(Book b) throws IOException {
        if (b == null || !"txt".equals(b.getFileType())) {
            throw new IllegalArgumentException("该书籍不是 TXT 格式");
        }
        byte[] data = storage.readByUrl(b.getFileUrl());
        if (data == null) {
            throw new IOException("书籍文件不存在：" + b.getFileUrl());
        }
        String text = decode(data);
        // 去掉 UTF-8 BOM
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
            text = text.substring(1);
        }
        return text;
    }

    /** 优先按 UTF-8 严格解码，失败则按 GBK 解码 */
    static String decode(byte[] data) {
        try {
            StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(data));
            return new String(data, StandardCharsets.UTF_8);
        } catch (CharacterCodingException e) {
            return new String(data, Charset.forName("GBK"));
        }
    }

    /** 书籍文件后缀校验：仅支持 pdf / txt */
    private String bookExtOf(String filename) {
        String lower = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pdf")) {
            return ".pdf";
        }
        if (lower.endsWith(".txt")) {
            return ".txt";
        }
        throw new IllegalArgumentException("书籍仅支持 PDF / TXT 格式");
    }

    private void discard(FileStorage.Stored... files) {
        for (FileStorage.Stored f : files) {
            if (f != null) {
                storage.deleteByUrl(f.url());
            }
        }
    }

    // ---------------- 种子数据 ----------------

    /** 写入一本示例 TXT 书，便于开箱体验翻书效果 */
    private void seed() {
        StringBuilder sb = new StringBuilder();
        sb.append("哨位笔记（示例）\n\n");
        sb.append("本书为系统内置的演示内容，用于展示 TXT 书籍的在线翻书阅读效果。\n\n");
        String[][] chapters = {
                {"第一章 上岗", "熄灯号吹过之后，营区安静下来。", "我裹紧大衣走上哨位，夜风从山口灌进来，带着初冬的凉意。",
                        "探照灯扫过铁丝网，光柱在雾气里像一把缓缓移动的刀。", "远处村庄只剩零星的灯火，狗吠声断断续续。",
                        "班长说，哨位就是眼睛，眼睛不能眨。", "我把这句话记在本子的第一页。",
                        "换岗的战友拍了拍我的肩膀，什么也没说，脚步声很快被夜色吞没。", "第一班岗，时间过得很慢，慢到能听见自己的心跳。"},
                {"第二章 风雪", "半夜开始下雪，先是细碎的雪粒，后来成了团。", "帽檐上很快积了白白的一层，呼出的气在睫毛上结了霜。",
                        "按照条令，恶劣天气要提高警惕，我跺了跺冻得发麻的脚。", "对讲机里传来查铺查哨的口令，我一一应答。",
                        "雪落无声，却把整个世界都覆盖了。", "天亮时分，雪停了，山口露出青灰色的轮廓。",
                        "接岗的战友带来一壶热水，那口热水从喉咙一直暖到胃里。", "下哨的路上，我在本子上写：今夜无情况。"},
                {"第三章 归队", "连队的早晨从出操的口号声里开始。", "队列、体能、战术，日子像上了发条一样规整。",
                        "训练间隙，大家围坐在台阶上晒太阳，讲各自的家乡。", "有人说起家里的麦田，有人说起山那边的集市。",
                        "我把哨位上记下的零碎念给他们听，笑声惊起了屋檐下的麻雀。", "指导员说，兵的生活就是这样，平凡里有分量。",
                        "晚上收好笔记本，我知道明天还要上哨。", "哨位依旧，风依旧，而我渐渐站成了自己想要的样子。"}
        };
        for (String[] ch : chapters) {
            sb.append('\n').append(ch[0]).append("\n\n");
            for (int i = 1; i < ch.length; i++) {
                sb.append(ch[i]).append("\n\n");
            }
        }
        sb.append("（示例内容完）\n");

        try {
            FileStorage.Stored file = storage.saveBytes(
                    sb.toString().getBytes(StandardCharsets.UTF_8),
                    "哨位笔记（示例）.txt", "books", FileStorage.BOOK_EXTS, null);
            Book b = new Book();
            b.setTitle("哨位笔记（示例）");
            b.setAuthor("本站示例");
            b.setFileUrl(file.url());
            b.setFileType("txt");
            b.setFileName(file.originalName());
            b.setFileSize(file.size());
            repo.insert(b);
        } catch (IOException e) {
            log.warn("写入示例图书失败: {}", e.getMessage());
        }
    }
}
