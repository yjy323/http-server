package com.httpserver.server;

import com.httpserver.core.HttpMethod;
import com.httpserver.core.HttpRequest;
import com.httpserver.core.HttpResponse;
import com.httpserver.core.HttpStatus;
import com.httpserver.core.MimeType;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

public class StaticFileHandler {
    
    private final String documentRoot;
    
    public StaticFileHandler(String documentRoot) {
        this.documentRoot = documentRoot != null ? documentRoot : "src/main/resources";
    }
    
    public HttpResponse handleRequest(HttpRequest request) {
        HttpMethod method = request.getMethod();
        
        // Only support GET and HEAD methods
        if (method != HttpMethod.GET && method != HttpMethod.HEAD) {
            return HttpResponse.builder()
                .status(HttpStatus.METHOD_NOT_ALLOWED)
                .header("Allow", "GET, HEAD")
                .contentType("text/plain; charset=utf-8")
                .body("405 Method Not Allowed")
                .build();
        }
        
        try {
            String requestPath = request.getPath();
            
            // Handle root path
            if ("/".equals(requestPath)) {
                requestPath = "/index.html";
            }
            
            // RFC S-URI-DOTSEG-PAIR-001: URI 정규화 (dot segments 처리)
            requestPath = normalizePath(requestPath);
            
            // Security: prevent directory traversal after normalization
            if (requestPath.contains("..") || requestPath.contains("//")) {
                return HttpResponse.builder()
                    .status(HttpStatus.BAD_REQUEST)
                    .contentType("text/plain; charset=utf-8")
                    .body("400 Bad Request: Invalid path")
                    .build();
            }
            
            // Remove leading slash and construct file path
            String relativePath = requestPath.startsWith("/") ? requestPath.substring(1) : requestPath;
            Path filePath = Paths.get(documentRoot, relativePath);
            File file = filePath.toFile();
            
            // Check if file exists and is readable
            if (!file.exists() || !file.isFile() || !file.canRead()) {
                return createNotFoundResponse();
            }
            
            // Get file metadata
            long fileSize = file.length();
            long lastModified = file.lastModified();
            String contentType = MimeType.getContentType(file.getName());
            
            // Create response builder
            HttpResponse.Builder responseBuilder = HttpResponse.builder()
                .status(HttpStatus.OK)
                .contentType(contentType)
                .header("Last-Modified", formatHttpDate(lastModified));
            
            // Add ETag for caching
            String etag = generateETag(file);
            responseBuilder.header("ETag", "\"" + etag + "\"");
            
            // Check conditional requests
            String ifNoneMatch = request.getHeader("If-None-Match");
            if (ifNoneMatch != null && ifNoneMatch.contains(etag)) {
                return HttpResponse.builder()
                    .status(HttpStatus.NOT_MODIFIED)
                    .header("ETag", "\"" + etag + "\"")
                    .header("Last-Modified", formatHttpDate(lastModified))
                    .build();
            }
            
            String ifModifiedSince = request.getHeader("If-Modified-Since");
            if (ifModifiedSince != null) {
                try {
                    ZonedDateTime clientDate = ZonedDateTime.parse(ifModifiedSince, DateTimeFormatter.RFC_1123_DATE_TIME);
                    ZonedDateTime fileDate = ZonedDateTime.ofInstant(Instant.ofEpochMilli(lastModified), ZoneOffset.UTC);
                    
                    if (!fileDate.isAfter(clientDate)) {
                        return HttpResponse.builder()
                            .status(HttpStatus.NOT_MODIFIED)
                            .header("ETag", "\"" + etag + "\"")
                            .header("Last-Modified", formatHttpDate(lastModified))
                            .build();
                    }
                } catch (Exception e) {
                    // Invalid date format, ignore
                }
            }
            
            // For HEAD requests, don't include body
            if (method == HttpMethod.HEAD) {
                return responseBuilder.build();
            }
            
            // Read file content for GET requests
            byte[] content = Files.readAllBytes(filePath);
            return responseBuilder.body(content).build();
            
        } catch (IOException e) {
            return HttpResponse.builder()
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .contentType("text/plain; charset=utf-8")
                .body("500 Internal Server Error: " + e.getMessage())
                .build();
        }
    }
    
    private HttpResponse createNotFoundResponse() {
        String notFoundHtml = "<!DOCTYPE html>\n" +
            "<html>\n" +
            "<head><title>404 Not Found</title></head>\n" +
            "<body>\n" +
            "<h1>404 Not Found</h1>\n" +
            "<p>The requested resource was not found on this server.</p>\n" +
            "<hr>\n" +
            "<address>NioHttpServer/1.0</address>\n" +
            "</body>\n" +
            "</html>";
            
        return HttpResponse.builder()
            .status(HttpStatus.NOT_FOUND)
            .contentType("text/html; charset=utf-8")
            .body(notFoundHtml)
            .build();
    }
    
    private String formatHttpDate(long timestamp) {
        ZonedDateTime dateTime = ZonedDateTime.ofInstant(Instant.ofEpochMilli(timestamp), ZoneOffset.UTC);
        return dateTime.format(DateTimeFormatter.RFC_1123_DATE_TIME);
    }
    
    private String generateETag(File file) {
        try {
            String input = file.getName() + file.length() + file.lastModified();
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] hash = md.digest(input.getBytes());
            
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }
            
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            // Fallback to simple hash
            return String.valueOf(file.getName().hashCode() + file.length() + file.lastModified());
        }
    }
    
    private String normalizePath(String path) {
        // RFC 3986 dot-segment 처리: /a/b/../c -> /a/c
        if (!path.contains("./")) {
            return path; // 최적화: dot segment가 없으면 그대로 반환
        }
        
        String[] segments = path.split("/");
        java.util.List<String> normalizedSegments = new java.util.ArrayList<>();
        
        for (String segment : segments) {
            if (segment.equals("..")) {
                // 상위 디렉토리로 이동 (가능한 경우)
                if (!normalizedSegments.isEmpty() && !normalizedSegments.get(normalizedSegments.size() - 1).equals("..")) {
                    normalizedSegments.remove(normalizedSegments.size() - 1);
                }
            } else if (!segment.equals(".") && !segment.isEmpty()) {
                // 현재 디렉토리(.)와 빈 세그먼트 제외하고 추가
                normalizedSegments.add(segment);
            }
        }
        
        // 정규화된 경로 재구성
        StringBuilder result = new StringBuilder();
        if (path.startsWith("/")) {
            result.append("/");
        }
        
        for (int i = 0; i < normalizedSegments.size(); i++) {
            if (i > 0) {
                result.append("/");
            }
            result.append(normalizedSegments.get(i));
        }
        
        return result.toString();
    }
}