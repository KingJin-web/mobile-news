package com.example.news.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 统一解析应用数据根目录，避免相对路径受启动时工作目录影响。
 *
 * <p>问题背景：SQLite 打开连接时不会自动创建目录，且 "jdbc:sqlite:./data/news.db"
 * 这类相对路径相对的是进程工作目录——部署时若工作目录不是项目根（例如 target/），
 * 就会报 "path ... does not exist"。</p>
 *
 * <p>根目录解析优先级：
 * <ol>
 *   <li>环境变量 MOBILE_NEWS_HOME</li>
 *   <li>系统属性 app.home（-Dapp.home=...）</li>
 *   <li>进程工作目录（默认，与 java -jar 的启动目录一致）</li>
 * </ol>
 * 目录不存在时自动创建。</p>
 */
public final class AppPaths {

    private static final Path HOME = resolveHome();

    private AppPaths() {
    }

    private static Path resolveHome() {
        String home = System.getenv("MOBILE_NEWS_HOME");
        if (home == null || home.isBlank()) {
            home = System.getProperty("app.home");
        }
        Path base = (home == null || home.isBlank())
                ? Paths.get("").toAbsolutePath().normalize()
                : Paths.get(home).toAbsolutePath().normalize();
        try {
            Files.createDirectories(base.resolve("data"));
            Files.createDirectories(base.resolve("uploads"));
        } catch (IOException e) {
            throw new IllegalStateException("无法创建数据目录: " + base, e);
        }
        return base;
    }

    /** 应用数据根目录（绝对路径） */
    public static Path home() {
        return HOME;
    }

    /**
     * SQLite 数据库连接 URL（绝对路径）。
     *
     * <p>并发相关参数：</p>
     * <ul>
     *   <li>{@code journal_mode=WAL}：写不阻塞读，读不阻塞写，配合下面的 busy_timeout
     *       可以支撑小量并发（默认的 delete 日志模式下读写互斥，并发写立即报 database is locked）</li>
     *   <li>{@code busy_timeout=5000}：遇到写锁时最多等 5 秒再失败，而不是立刻抛 SQLITE_BUSY</li>
     *   <li>{@code synchronous=NORMAL}：WAL 下的安全档位，比 FULL 快很多</li>
     * </ul>
     */
    public static String dbUrl() {
        return "jdbc:sqlite:" + HOME.resolve("data").resolve("news.db")
                + "?journal_mode=WAL"
                + "&synchronous=NORMAL"
                + "&busy_timeout=5000";
    }

    /** 上传文件目录（绝对路径） */
    public static String uploadsDir() {
        return HOME.resolve("uploads").toString();
    }

    /** 上传文件目录的 file URI（带结尾斜杠，供静态资源映射使用） */
    public static String uploadsUri() {
        String uri = HOME.resolve("uploads").toUri().toString();
        return uri.endsWith("/") ? uri : uri + "/";
    }
}
