package com.example.news.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 新闻实体（对应 SQLite 表 news）
 */
public class News {

    private Long id;
    private String title;
    private String category;   // 分类：人民日报/解放军报/光明日报/环球时报/中国青年报/学习时报/中国国防报
    private String author;     // 来源/作者
    private String coverUrl;   // 封面图 URL（可为空 = 无图新闻）
    private String content;    // 正文（多段以空行分隔）
    private String paperUrl;   // 报纸版面文件 URL（PDF 或图片，可为空）
    private String paperType;  // 版面文件类型：pdf / image
    private String paperName;  // 版面文件原始名称（展示用，兼容旧单文件数据）
    private List<Paper> papers = new ArrayList<>();  // 多个报纸版面（按文件名排序）
    private Long views;        // 浏览量
    private Integer isTop;     // 是否头条 1=是 0=否
    private String createdAt;  // 创建时间 yyyy-MM-dd HH:mm:ss

    public News() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author;
    }

    public String getCoverUrl() {
        return coverUrl;
    }

    public void setCoverUrl(String coverUrl) {
        this.coverUrl = coverUrl;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getPaperUrl() {
        return paperUrl;
    }

    public void setPaperUrl(String paperUrl) {
        this.paperUrl = paperUrl;
    }

    public String getPaperType() {
        return paperType;
    }

    public void setPaperType(String paperType) {
        this.paperType = paperType;
    }

    public String getPaperName() {
        return paperName;
    }

    public void setPaperName(String paperName) {
        this.paperName = paperName;
    }

    public List<Paper> getPapers() {
        return papers;
    }

    public void setPapers(List<Paper> papers) {
        this.papers = papers == null ? new ArrayList<>() : papers;
    }

    public Long getViews() {
        return views;
    }

    public void setViews(Long views) {
        this.views = views;
    }

    public Integer getIsTop() {
        return isTop;
    }

    public void setIsTop(Integer isTop) {
        this.isTop = isTop;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }
}
