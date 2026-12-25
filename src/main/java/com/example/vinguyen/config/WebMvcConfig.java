package com.example.vinguyen.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;
import java.nio.file.Paths;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final String localDir;
    private final String rootImagesDir;

    public WebMvcConfig(
            @Value("${unitrade.storage.local-dir:./uploads}") String localDir,
            @Value("${unitrade.images.root-dir:./images}") String rootImagesDir) {
        this.localDir = localDir;
        this.rootImagesDir = rootImagesDir;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // 1. User-uploaded listing/avatar photos
        Path uploadPath = Paths.get(localDir).toAbsolutePath().normalize();
        String uploadLocation = toDirUri(uploadPath);
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(uploadLocation)
                .setCachePeriod(3600);

        // 2. Serve product & hero images directly from project ROOT ./images/ folder (100% offline)
        Path imagesPath = Paths.get(rootImagesDir).toAbsolutePath().normalize();
        String imagesLocation = toDirUri(imagesPath);
        registry.addResourceHandler("/images/**")
                .addResourceLocations(imagesLocation, "classpath:/static/images/")
                .setCachePeriod(3600);
    }

    private static String toDirUri(Path path) {
        String uri = path.toUri().toString();
        return uri.endsWith("/") ? uri : uri + "/";
    }
}
