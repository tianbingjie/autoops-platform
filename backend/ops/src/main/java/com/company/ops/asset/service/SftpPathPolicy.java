package com.company.ops.asset.service;

import com.company.ops.common.exception.ApiException;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import org.springframework.http.HttpStatus;

final class SftpPathPolicy {
    private SftpPathPolicy() { }

    static String requireAbsolute(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + "不能为空");
        }
        String path = value.trim();
        if (path.length() > 1024 || path.charAt(0) != '/' || containsControl(path) || path.indexOf('\\') >= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + "必须是合法的 Linux 绝对路径");
        }
        ArrayDeque<String> parts = new ArrayDeque<>();
        for (String part : path.split("/")) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..")) {
                throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + "不能包含 .. 路径跳转");
            }
            parts.add(part);
        }
        return parts.isEmpty() ? "/" : "/" + String.join("/", parts);
    }

    static String safeFilename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "上传文件名不能为空");
        }
        String normalized = originalFilename.trim().replace('\\', '/');
        String filename = normalized.substring(normalized.lastIndexOf('/') + 1);
        if (filename.isBlank() || filename.equals(".") || filename.equals("..") || filename.length() > 255
                || containsControl(filename)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "上传文件名不合法");
        }
        return filename;
    }

    static List<String> parseRoots(String configured) {
        List<String> roots = Arrays.stream(configured == null ? new String[0] : configured.split(","))
                .map(String::trim).filter(value -> !value.isEmpty())
                .map(value -> requireAbsolute(value, "SFTP 允许目录"))
                .distinct().toList();
        if (roots.isEmpty()) {
            throw new IllegalArgumentException("SFTP 允许目录至少需要配置一项");
        }
        return roots;
    }

    static boolean isWithin(String canonicalPath, String canonicalRoot) {
        String path = stripTrailingSlash(canonicalPath);
        String root = stripTrailingSlash(canonicalRoot);
        return root.equals("/") || path.equals(root) || path.startsWith(root + "/");
    }

    private static String stripTrailingSlash(String value) {
        return value.length() > 1 && value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private static boolean containsControl(String value) {
        return value.codePoints().anyMatch(Character::isISOControl);
    }
}
