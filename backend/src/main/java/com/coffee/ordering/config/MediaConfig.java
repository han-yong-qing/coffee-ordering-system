package com.coffee.ordering.config;
import com.coffee.ordering.service.ImageStorage;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import java.time.Duration;
@Configuration
public class MediaConfig implements WebMvcConfigurer {
    private final ImageStorage images;
    public MediaConfig(ImageStorage images) { this.images=images; }
    @Override public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location=images.root().toUri().toString();
        registry.addResourceHandler("/media/**").addResourceLocations(location.endsWith("/")?location:location+"/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePublic());
    }
}
