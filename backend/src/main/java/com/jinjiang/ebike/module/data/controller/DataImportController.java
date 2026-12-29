package com.jinjiang.ebike.module.data.controller;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ApiResponse;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.common.web.ApiPaths;
import com.jinjiang.ebike.module.data.dto.ImportResultVO;
import com.jinjiang.ebike.module.data.service.DataImportService;
import com.jinjiang.ebike.security.LoginUser;
import com.jinjiang.ebike.security.PermissionService;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/import")
public class DataImportController {

	private static final String XLSX_CONTENT_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

	private final DataImportService dataImportService;

	private final PermissionService permissionService;

	public DataImportController(DataImportService dataImportService, PermissionService permissionService) {
		this.dataImportService = dataImportService;
		this.permissionService = permissionService;
	}

	@GetMapping("/templates/{type}")
	public ResponseEntity<byte[]> template(@PathVariable String type, @AuthenticationPrincipal LoginUser loginUser) {
		requirePermission(type);
		byte[] content = this.dataImportService.template(type, loginUser.id());
		String filename = "template-" + type + ".xlsx";
		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.parseMediaType(XLSX_CONTENT_TYPE));
		headers
			.setContentDisposition(ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build());
		return ResponseEntity.ok().headers(headers).body(content);
	}

	@PostMapping("/{type}")
	@PreAuthorize("@permissionService.hasAnyPermission('vehicle:manage', 'battery:manage', 'sys:user:create')")
	public ApiResponse<ImportResultVO> importFile(@PathVariable String type, @RequestParam("file") MultipartFile file,
			@AuthenticationPrincipal LoginUser loginUser) {
		requirePermission(type);
		if (file == null || file.isEmpty()) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "导入文件不能为空");
		}
		String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
		if (!filename.endsWith(".xlsx")) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "仅支持 .xlsx 格式的 Excel 文件");
		}
		try (InputStream inputStream = file.getInputStream()) {
			ImportResultVO result = switch (type) {
				case "vehicle" -> this.dataImportService.importVehicles(inputStream, loginUser.id());
				case "battery" -> this.dataImportService.importBatteries(inputStream, loginUser.id());
				case "user" -> this.dataImportService.importUsers(inputStream, loginUser.id());
				default -> throw new BusinessException(ErrorCode.VALIDATION_ERROR, "不支持的导入类型");
			};
			return ApiResponse.success(result);
		}
		catch (IOException ex) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "读取导入文件失败");
		}
	}

	private void requirePermission(String type) {
		String permission = switch (type) {
			case "vehicle" -> "vehicle:manage";
			case "battery" -> "battery:manage";
			case "user" -> "sys:user:create";
			default -> throw new BusinessException(ErrorCode.VALIDATION_ERROR, "不支持的导入类型");
		};
		if (!this.permissionService.hasPermission(permission)) {
			throw new BusinessException(ErrorCode.FORBIDDEN, "无权限执行该导入");
		}
	}

}
