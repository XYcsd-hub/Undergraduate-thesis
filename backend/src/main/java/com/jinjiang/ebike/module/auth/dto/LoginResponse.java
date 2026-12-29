package com.jinjiang.ebike.module.auth.dto;

import java.time.Instant;
import java.util.List;

public record LoginResponse(String token, Instant expiresAt, UserVO user, List<String> roles,
		List<String> permissions) {
}
