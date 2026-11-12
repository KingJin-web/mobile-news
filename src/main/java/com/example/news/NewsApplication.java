package com.example.news;

import com.example.news.config.AppPaths;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class NewsApplication {

    public static void main(String[] args) {
        // 在 Spring 上下文启动前确定数据目录（数据库/上传），
        // 避免 "jdbc:sqlite:./data/news.db" 相对路径受工作目录影响
        System.setProperty("app.sqlite.url", AppPaths.dbUrl());
        System.setProperty("app.uploads.uri", AppPaths.uploadsUri());
        System.setProperty("app.uploads.dir", AppPaths.uploadsDir());
        SpringApplication.run(NewsApplication.class, args);
    }
}
