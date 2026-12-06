package com.jasaks.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * CORS settings that let the browser client app call the API.
 */
@Configuration(proxyBeanMethods = false)
public final class CorsConfig {

    /**
     * Allows the client app's origin to call the /api endpoints with the
     * methods and headers it uses.
     *
     * @return a configurer that registers the CORS mappings
     */
    @Bean
    public WebMvcConfigurer corsConfigurer() {
        return new WebMvcConfigurer() {

            @Override
            public void addCorsMappings(final CorsRegistry registry) {
                registry.addMapping("/api/**")
                        .allowedOrigins(
                            "http://localhost:3000"
                        )
                        .allowedMethods(
                            "GET",
                            "POST",
                            "PUT",
                            "PATCH",
                            "DELETE",
                            "OPTIONS"
                        )
                        .allowedHeaders(
                            "Content-Type",
                            "X-Client-ID",
                            "X-API-Key"
                        );
            }
        };
    }
}
