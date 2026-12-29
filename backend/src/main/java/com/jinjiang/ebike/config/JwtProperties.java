package com.jinjiang.ebike.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT configuration (secret from environment, lifetime in minutes).
 */
@ConfigurationProperties(prefix = "app.security.jwt")
public record JwtProperties(String secret, long expirationMinutes) {

	public JwtProperties {
		if (secret == null) {
			secret = "";
		}
		if (expirationMinutes <= 0) {
			expirationMinutes = 120;
		}
	}

}
