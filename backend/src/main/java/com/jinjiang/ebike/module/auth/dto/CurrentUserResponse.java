package com.jinjiang.ebike.module.auth.dto;

import java.util.List;

public record CurrentUserResponse(UserVO user, List<String> roles, List<String> permissions) {
}
