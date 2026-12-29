package com.jinjiang.ebike.config;

import java.util.Arrays;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Allowed browser origins for the SPA frontend, configured through CORS_ALLOWED_ORIGINS.
 */
@ConfigurationProperties(prefix = "app.cors")
public record CorsProperties(String allowedOrigins) {

	public CorsProperties {
		if (allowedOrigins == null || allowedOrigins.isBlank()) {
			allowedOrigins = "http://localhost:5173";
		}
	}

	public List<String> originList() {
		return Arrays.stream(this.allowedOrigins.split(","))
			.map(String::trim)
			.filter(origin -> !origin.isEmpty())
			.toList();
	}

}
