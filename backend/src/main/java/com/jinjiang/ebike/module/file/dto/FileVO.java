package com.jinjiang.ebike.module.file.dto;

import java.time.LocalDateTime;

public record FileVO(Long id, String originalName, String contentType, Long sizeBytes, LocalDateTime createdAt) {
}
