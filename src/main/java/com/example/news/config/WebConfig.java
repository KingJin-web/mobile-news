package com.example.news.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 静态资源映射：/uploads/** -> 上传目录（绝对路径，由 AppPaths 在启动时解析）
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Value("${app.uploads.uri}")
    private String uploadsUri;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(uploadsUri)
                .setCachePeriod(3600);
    }
}
