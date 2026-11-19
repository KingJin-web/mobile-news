package com.example.news.model;

/**
 * 一条新闻下的一个报纸版面文件（对应 SQLite 表 news_paper）
 */
public class Paper {

    private Long id;
    private Long newsId;
    private String url;    // 访问 URL
    private String type;   // pdf / image
    private String name;   // 上传时的原始文件名
    private Long size;     // 字节数
    private String createdAt;

    public Paper() {
    }

    public Paper(String url, String type, String name, Long size) {
        this.url = url;
        this.type = type;
        this.name = name;
        this.size = size;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getNewsId() {
        return newsId;
    }

    public void setNewsId(Long newsId) {
        this.newsId = newsId;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Long getSize() {
        return size;
    }

    public void setSize(Long size) {
        this.size = size;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }
}
