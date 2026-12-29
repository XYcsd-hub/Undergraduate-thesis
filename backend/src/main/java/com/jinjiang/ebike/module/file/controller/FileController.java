package com.jinjiang.ebike.module.file.controller;

import java.nio.charset.StandardCharsets;

import org.springframework.core.io.Resource;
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

import com.jinjiang.ebike.common.response.ApiResponse;
import com.jinjiang.ebike.common.web.ApiPaths;
import com.jinjiang.ebike.module.file.dto.FileVO;
import com.jinjiang.ebike.module.file.service.FileService;
import com.jinjiang.ebike.security.LoginUser;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/files")
public class FileController {

	private final FileService fileService;

	public FileController(FileService fileService) {
		this.fileService = fileService;
	}

	@PostMapping
	@PreAuthorize("@permissionService.hasPermission('file:upload')")
	public ApiResponse<FileVO> upload(@RequestParam("file") MultipartFile file,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.fileService.store(file, loginUser.id()));
	}

	@GetMapping("/{id}")
	@PreAuthorize("@permissionService.hasPermission('file:read')")
	public ResponseEntity<Resource> download(@PathVariable Long id) {
		FileService.StoredFile stored = this.fileService.load(id);
		MediaType mediaType = MediaType.parseMediaType(stored.record().getContentType());
		ContentDisposition disposition = ContentDisposition.attachment()
			.filename(stored.record().getOriginalName(), StandardCharsets.UTF_8)
			.build();
		return ResponseEntity.ok()
			.contentType(mediaType)
			.header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
			.body(stored.resource());
	}

}
