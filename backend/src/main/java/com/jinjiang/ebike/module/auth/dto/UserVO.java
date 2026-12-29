package com.jinjiang.ebike.module.auth.dto;

import java.time.LocalDateTime;
import java.util.List;

public record UserVO(Long id, String username, String displayName, Integer status, List<RoleVO> roles,
		LocalDateTime lastLoginAt) {
}
