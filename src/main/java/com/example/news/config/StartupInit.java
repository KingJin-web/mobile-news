package com.example.news.controller;

import com.example.news.service.NewsService;
import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Configuration;

/**
 * 启动时初始化数据库（建表 + 种子数据）
 */
@Configuration
public class StartupInit {

    private final NewsService newsService;

    public StartupInit(NewsService newsService) {
        this.newsService = newsService;
    }

    @PostConstruct
    public void init() {
        newsService.init();
    }
}
