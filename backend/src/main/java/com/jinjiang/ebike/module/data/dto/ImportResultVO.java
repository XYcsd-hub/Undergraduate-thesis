package com.jinjiang.ebike.module.data.dto;

import java.util.List;

public record ImportResultVO(int total, int success, int failed, List<ImportErrorVO> errors) {
}
