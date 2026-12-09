package com.los.config;

import org.springframework.context.annotation.*;
import org.springframework.web.servlet.config.annotation.*;

@Configuration
public class CorsConfig implements WebMvcConfigurer {
	@Override
	public void addCorsMappings(CorsRegistry registry) {
		registry.addMapping("/api/**").allowedOrigins(
				"http://localhost:3000",
				"http://localhost:8443",
				"https://skads-develop.web.app",
				"https://develop.skadsmangalore.com")
				.allowedMethods("GET", "POST", "PATCH", "PUT", "DELETE", "OPTIONS").allowedHeaders("*")
				.allowCredentials(true);
	}
}
