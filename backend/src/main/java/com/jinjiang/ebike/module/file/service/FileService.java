package com.jinjiang.ebike.module.file.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.module.file.dto.FileVO;
import com.jinjiang.ebike.module.file.entity.SysFile;
import com.jinjiang.ebike.module.file.mapper.SysFileMapper;

/**
 * Local file storage (ADR-010). Accepts image uploads only for the current stage; limits
 * are provisional Q-15 values.
 */
@Service
public class FileService {

	private static final long MAX_SIZE_BYTES = 5L * 1024 * 1024;

	private static final List<String> ALLOWED_CONTENT_TYPES = List.of("image/jpeg", "image/png", "image/webp");

	private static final DateTimeFormatter DIRECTORY_FORMAT = DateTimeFormatter.ofPattern("yyyy/MM");

	private final SysFileMapper fileMapper;

	private final Path rootDirectory;

	public FileService(SysFileMapper fileMapper, @Value("${app.file.root:./data/files}") String root) {
		this.fileMapper = fileMapper;
		this.rootDirectory = Paths.get(root).toAbsolutePath().normalize();
	}

	@Transactional
	public FileVO store(MultipartFile file, Long uploaderId) {
		if (file == null || file.isEmpty()) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "上传文件不能为空");
		}
		if (file.getSize() > MAX_SIZE_BYTES) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "上传文件不能超过 5MB");
		}
		String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
		if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "仅支持 JPEG、PNG、WEBP 图片");
		}
		String detectedType = detectImageType(file);
		if (detectedType == null) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "文件内容不是有效的 JPEG、PNG 或 WEBP 图片");
		}
		if (!detectedType.equals(contentType)) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "文件内容与声明的图片类型不符");
		}
		String originalName = file.getOriginalFilename() == null ? "image"
				: Paths.get(file.getOriginalFilename()).getFileName().toString();
		String extension = "image/jpeg".equals(detectedType) ? ".jpg"
				: "image/png".equals(detectedType) ? ".png" : ".webp";
		String storageName = UUID.randomUUID().toString().replace("-", "") + extension;
		String relativePath = LocalDate.now().format(DIRECTORY_FORMAT) + "/" + storageName;
		Path target = this.rootDirectory.resolve(relativePath).normalize();
		if (!target.startsWith(this.rootDirectory)) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "非法文件路径");
		}
		try {
			Files.createDirectories(target.getParent());
			try (InputStream inputStream = file.getInputStream()) {
				Files.copy(inputStream, target, StandardCopyOption.REPLACE_EXISTING);
			}
		}
		catch (IOException ex) {
			throw new BusinessException(ErrorCode.INTERNAL_ERROR, "文件保存失败");
		}
		SysFile record = new SysFile();
		record.setOriginalName(originalName);
		record.setStorageName(storageName);
		record.setRelativePath(relativePath);
		record.setContentType(contentType);
		record.setSizeBytes(file.getSize());
		record.setUploaderId(uploaderId);
		this.fileMapper.insert(record);
		return new FileVO(record.getId(), record.getOriginalName(), record.getContentType(), record.getSizeBytes(),
				record.getCreatedAt());
	}

	public StoredFile load(Long id) {
		SysFile record = this.fileMapper.selectById(id);
		if (record == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "文件不存在");
		}
		Path path = this.rootDirectory.resolve(record.getRelativePath()).normalize();
		if (!path.startsWith(this.rootDirectory) || !Files.isRegularFile(path)) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "文件不存在");
		}
		return new StoredFile(record, new FileSystemResource(path));
	}

	private String detectImageType(MultipartFile file) {
		byte[] header = new byte[12];
		int read;
		try (InputStream inputStream = file.getInputStream()) {
			read = inputStream.readNBytes(header, 0, header.length);
		}
		catch (IOException ex) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "无法读取上传文件");
		}
		if (read >= 3 && (header[0] & 0xFF) == 0xFF && (header[1] & 0xFF) == 0xD8 && (header[2] & 0xFF) == 0xFF) {
			return "image/jpeg";
		}
		if (read >= 8 && (header[0] & 0xFF) == 0x89 && header[1] == 0x50 && header[2] == 0x4E && header[3] == 0x47
				&& header[4] == 0x0D && header[5] == 0x0A && header[6] == 0x1A && header[7] == 0x0A) {
			return "image/png";
		}
		if (read >= 12 && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
				&& header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P') {
			return "image/webp";
		}
		return null;
	}

	public record StoredFile(SysFile record, Resource resource) {
	}

}
