package com.example.news.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Stream;

/**
 * 上传文件存储。
 *
 * <p>针对小量并发做的几点保证：</p>
 * <ol>
 *   <li><b>流式落盘</b>：直接从 MultipartFile 输入流复制到磁盘，不把整个文件读进堆，
 *       避免并发上传大 PDF 时 OOM。</li>
 *   <li><b>原子替换</b>：先写入同分区的临时文件，写完再原子 move 到正式路径，
 *       读取方永远不会看到"半截文件"；进程崩溃也不会留下损坏的正式文件。</li>
 *   <li><b>唯一命名</b>：时间戳 + 16 位随机十六进制，并发下不会互相覆盖。</li>
 *   <li><b>可回收</b>：提供按 URL 删除的能力，供发布失败补偿、编辑换文件、删除新闻时清理。</li>
 * </ol>
 *
 * <p>临时文件目录位于 uploads 的同级隐藏目录（{@code .uploads-tmp}），不在
 * {@code /uploads/**} 静态映射范围内，外部无法访问。</p>
 */
@Component
public class FileStorage {

    private static final Logger log = LoggerFactory.getLogger(FileStorage.class);

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    /** 封面图允许的扩展名 */
    public static final List<String> IMAGE_EXTS = List.of(".jpg", ".png", ".gif", ".webp");

    /** 报纸版面允许的扩展名 */
    public static final List<String> PAPER_EXTS = List.of(".pdf", ".jpg", ".png", ".gif", ".webp");

    /** 图书允许的扩展名 */
    public static final List<String> BOOK_EXTS = List.of(".pdf", ".txt");

    private final Path root;
    private final Path tmpDir;

    public FileStorage(@Value("${app.uploads.dir}") String uploadsDir) throws IOException {
        this.root = Path.of(uploadsDir).toAbsolutePath().normalize();
        // 与 uploads 同级，避免临时文件被静态资源映射暴露
        this.tmpDir = root.resolveSibling(".uploads-tmp");
        Files.createDirectories(root);
        Files.createDirectories(tmpDir);
        cleanLeftovers();
    }

    /** 已保存文件的描述 */
    public record Stored(String url, String originalName, String ext, long size) {
        public boolean isPdf() {
            return ".pdf".equals(ext);
        }
    }

    /**
     * 保存上传文件。
     *
     * @param file       上传文件，为空返回 null
     * @param subdir     相对 uploads 的子目录（空串表示根目录，如 "papers"）
     * @param allowedExt 允许的扩展名小写列表（含点）
     */
    public Stored save(MultipartFile file, String subdir, List<String> allowedExt) throws IOException {
        return save(file, subdir, allowedExt, null);
    }

    /**
     * 保存上传文件（带大小上限）。
     *
     * @param maxBytes 允许的最大字节数，null 表示不限（仅受全局 multipart 上限约束）
     */
    public Stored save(MultipartFile file, String subdir, List<String> allowedExt,
                       Long maxBytes) throws IOException {
        if (file == null || file.isEmpty()) {
            return null;
        }
        if (maxBytes != null && file.getSize() > maxBytes) {
            throw new IllegalArgumentException(
                    "文件过大：" + file.getOriginalFilename() + "（上限 " + (maxBytes / 1024 / 1024) + "MB）");
        }
        return store(cleanName(file.getOriginalFilename()), subdir, allowedExt, tmp -> {
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
            }
        });
    }

    /**
     * 保存内存中的字节内容（用于内置示例数据等场景）。
     */
    public Stored saveBytes(byte[] data, String originalName, String subdir,
                            List<String> allowedExt, Long maxBytes) throws IOException {
        if (data == null || data.length == 0) {
            return null;
        }
        if (maxBytes != null && data.length > maxBytes) {
            throw new IllegalArgumentException("文件过大（上限 " + (maxBytes / 1024 / 1024) + "MB）");
        }
        return store(cleanName(originalName), subdir, allowedExt,
                tmp -> Files.write(tmp, data));
    }

    @FunctionalInterface
    private interface TmpWriter {
        void write(Path tmp) throws IOException;
    }

    private Stored store(String original, String subdir, List<String> allowedExt,
                         TmpWriter writer) throws IOException {
        String ext = extOf(original);
        if (!allowedExt.contains(ext)) {
            throw new IllegalArgumentException(
                    "不支持的文件类型：" + original + "（仅支持 " + String.join(" / ", allowedExt) + "）");
        }
        Path dir = resolveDir(subdir);

        Path tmp = Files.createTempFile(tmpDir, "up-", ".part");
        try {
            // 流式复制：字节不经过堆内存
            writer.write(tmp);
            long size = Files.size(tmp);
            if (size <= 0) {
                throw new IllegalArgumentException("上传文件内容为空：" + original);
            }
            Path target = dir.resolve(nextName(ext));
            moveAtomically(tmp, target);
            log.debug("已保存上传文件 {} -> {} ({} bytes)", original, target, size);
            String prefix = (subdir == null || subdir.isBlank()) ? "" : subdir.trim() + "/";
            return new Stored("/uploads/" + prefix + target.getFileName(), original, ext, size);
        } finally {
            // move 成功后临时文件已不存在，这里兜底清理复制失败的情况
            Files.deleteIfExists(tmp);
        }
    }

    /**
     * 按访问 URL 删除文件。非本服务管理下的路径（如内置示例图 img/cover1.svg）会被忽略，
     * 且做路径穿越校验，删除范围绝不会越出 uploads 目录。
     */
    public boolean deleteByUrl(String url) {
        Path p = pathOf(url);
        if (p == null) {
            return false;
        }
        try {
            boolean deleted = Files.deleteIfExists(p);
            if (deleted) {
                log.debug("已删除上传文件 {}", p);
            }
            return deleted;
        } catch (IOException e) {
            // 删除失败不影响主流程（例如文件仍被读取），仅告警
            log.warn("删除上传文件失败 {}: {}", p, e.getMessage());
            return false;
        }
    }

    /**
     * 按访问 URL 读取文件内容（含路径穿越校验）。文件不存在时返回 null。
     */
    public byte[] readByUrl(String url) throws IOException {
        Path p = pathOf(url);
        if (p == null || !Files.exists(p)) {
            return null;
        }
        return Files.readAllBytes(p);
    }

    private Path pathOf(String url) {
        if (url == null) {
            return null;
        }
        String prefix = "/uploads/";
        int idx = url.indexOf(prefix);
        if (idx < 0) {
            return null;
        }
        String rel = url.substring(idx + prefix.length());
        int q = rel.indexOf('?');
        if (q >= 0) {
            rel = rel.substring(0, q);
        }
        if (rel.isBlank()) {
            return null;
        }
        Path p = root.resolve(rel).normalize();
        // 必须在 uploads 目录之内，防止 ../../ 穿越
        return (p.startsWith(root) && !p.equals(root)) ? p : null;
    }

    private Path resolveDir(String subdir) throws IOException {
        Path dir = (subdir == null || subdir.isBlank())
                ? root
                : root.resolve(subdir.trim()).normalize();
        if (!dir.startsWith(root)) {
            throw new IllegalArgumentException("非法的存储目录: " + subdir);
        }
        Files.createDirectories(dir);
        return dir;
    }

    /** 时间戳 + 16 位随机十六进制，并发下不会重名 */
    private String nextName(String ext) {
        String rand = String.format("%016x", ThreadLocalRandom.current().nextLong());
        return LocalDateTime.now().format(STAMP) + "-" + rand + ext;
    }

    private void moveAtomically(Path tmp, Path target) throws IOException {
        try {
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            // 极端情况下（跨文件系统）退化为普通移动
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** 去掉客户端可能带上的路径，只保留文件名 */
    private String cleanName(String name) {
        if (name == null || name.isBlank()) {
            return "file";
        }
        String s = name.replace('\\', '/');
        int slash = s.lastIndexOf('/');
        if (slash >= 0) {
            s = s.substring(slash + 1);
        }
        s = s.trim();
        return s.isEmpty() ? "file" : s;
    }

    /** 取小写扩展名，.jpeg 统一归一为 .jpg；无扩展名返回空串 */
    private String extOf(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return "";
        }
        String ext = name.substring(dot).toLowerCase(Locale.ROOT);
        return ".jpeg".equals(ext) ? ".jpg" : ext;
    }

    /** 启动时清掉上次进程异常退出遗留的临时文件 */
    private void cleanLeftovers() {
        int removed = 0;
        try (Stream<Path> files = Files.list(tmpDir)) {
            for (Path p : (Iterable<Path>) files::iterator) {
                String n = p.getFileName().toString();
                if (n.endsWith(".part") || n.startsWith("up-")) {
                    try {
                        if (Files.deleteIfExists(p)) {
                            removed++;
                        }
                    } catch (IOException ignored) {
                        // 忽略单个文件的清理失败
                    }
                }
            }
        } catch (IOException e) {
            log.warn("清理临时上传目录失败: {}", e.getMessage());
        }
        if (removed > 0) {
            log.info("已清理 {} 个遗留的临时上传文件", removed);
        }
    }
}
