package com.achlys20.LifeLog.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        // Vite's default dev port is 5173, CRA's is 3000 — covering both since
        // you haven't told me which you'll scaffold the frontend with yet.
        // Update this to your actual deployed frontend origin once you're past
        // local dev — wide-open localhost origins are fine now, not in production.
        registry.addMapping("/api/**")
                .allowedOrigins("http://localhost:5173", "http://localhost:3000")
                .allowedMethods("GET", "POST", "PATCH", "DELETE")
                .allowedHeaders("*");
    }
}