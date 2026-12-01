package com.example.eventmanager.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class FileStorageService {

    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024; // 10 MB

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "pdf", "docx", "xlsx", "png", "jpg", "jpeg", "zip");

    private final Path storageDir;

    public FileStorageService(@Value("${app.file-storage-dir:uploads}") String dir) throws IOException {
        this.storageDir = Paths.get(dir).toAbsolutePath().normalize();
        Files.createDirectories(this.storageDir);
    }

    /** Validates type/size, sanitizes name, stores the file and returns metadata parts. */
    public StoredFile store(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please choose a file to upload.");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("File exceeds the 10 MB size limit.");
        }
        String original = file.getOriginalFilename() == null ? "file" : file.getOriginalFilename();
        String cleanOriginal = sanitize(original);
        String ext = extension(cleanOriginal);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new IllegalArgumentException("Unsupported file type. Allowed: PDF, DOCX, XLSX, PNG, JPG, ZIP.");
        }
        String storedName = UUID.randomUUID() + "-" + cleanOriginal;
        Path target = storageDir.resolve(storedName).normalize();
        // guard against path traversal
        if (!target.startsWith(storageDir)) {
            throw new IllegalArgumentException("Invalid file path.");
        }
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return new StoredFile(cleanOriginal, storedName, contentType(ext), file.getSize());
    }

    public Path resolve(String storedFileName) {
        Path p = storageDir.resolve(storedFileName).normalize();
        if (!p.startsWith(storageDir)) {
            throw new IllegalArgumentException("Invalid file path.");
        }
        return p;
    }

    public void delete(String storedFileName) {
        try {
            resolve(storedFileName);
            Files.deleteIfExists(storageDir.resolve(storedFileName));
        } catch (Exception ignored) {
            // file may already be gone; metadata deletion proceeds
        }
    }

    private String contentType(String ext) {
        return switch (ext) {
            case "pdf" -> "application/pdf";
            case "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            case "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            case "zip" -> "application/zip";
            default -> "application/octet-stream";
        };
    }

    /** Strips directories and anything except alphanumerics, dash, underscore, dot. */
    public static String sanitize(String name) {
        String base = Paths.get(name).getFileName().toString();
        String cleaned = base.replaceAll("[^A-Za-z0-9._-]", "_")
                .replaceAll("_{2,}", "_");
        if (cleaned.isBlank() || cleaned.equals(".")) cleaned = "file";
        return cleaned;
    }

    private static String extension(String name) {
        int i = name.lastIndexOf('.');
        return i < 0 ? "" : name.substring(i + 1).toLowerCase(Locale.ROOT);
    }

    public record StoredFile(String originalFileName, String storedFileName, String fileType, long size) {}
}
