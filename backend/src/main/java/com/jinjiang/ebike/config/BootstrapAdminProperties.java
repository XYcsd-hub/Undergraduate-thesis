package com.jinjiang.ebike.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Optional first-admin bootstrap credentials. Leave blank to skip bootstrap.
 */
@ConfigurationProperties(prefix = "app.bootstrap.admin")
public record BootstrapAdminProperties(String username, String password, String displayName) {

	public BootstrapAdminProperties {
		if (username == null) {
			username = "";
		}
		if (password == null) {
			password = "";
		}
		if (displayName == null || displayName.isBlank()) {
			displayName = "管理员";
		}
	}

}
