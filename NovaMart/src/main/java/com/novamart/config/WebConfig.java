package com.novamart.config;

import com.novamart.service.ImageStorageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

// Phục vụ ảnh đã tải lên tại /uploads/**
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Autowired
    private ImageStorageService imageStorageService;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(imageStorageService.getDirectory().toUri().toString());
    }
}
