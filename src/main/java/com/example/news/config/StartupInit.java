package com.example.news.config;

import com.example.news.service.BookService;
import com.example.news.service.NewsService;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;

/**
 * 启动时初始化数据库（建表 + 种子数据）
 */
@Configuration
public class StartupInit {

    private static final Logger log = LoggerFactory.getLogger(StartupInit.class);

    private final NewsService newsService;
    private final BookService bookService;

    public StartupInit(NewsService newsService, BookService bookService) {
        this.newsService = newsService;
        this.bookService = bookService;
    }

    @PostConstruct
    public void init() {
        // 打印实际生效的数据目录，便于部署时排查路径问题
        log.info("数据根目录: {}（数据库: data/news.db，上传目录: uploads/）", AppPaths.home());
        newsService.init();
        bookService.init();
    }
}
