package com.jinjiang.ebike.module.dispatch.dto;

import java.util.List;

public record DispatchGenerateRequest(List<Long> areaIds, DispatchRuleOverrides ruleOverrides) {
}
