package com.jinjiang.ebike.module.area.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AreaSaveRequest(@NotBlank(message = "区域名称不能为空") @Size(max = 100, message = "区域名称过长") String name,

		@NotBlank(message = "区域类型不能为空") @Size(max = 20, message = "区域类型过长") String areaType,

		@NotNull(message = "边界不能为空") @Size(min = 3, message = "边界至少需要 3 个顶点") List<@Valid GeoPoint> boundary,

		@Min(value = 0, message = "容量不能为负数") Integer capacity,

		@Min(value = 0, message = "状态只能为 0 或 1") @Max(value = 1, message = "状态只能为 0 或 1") Integer status,

		Integer sortOrder) {
}
