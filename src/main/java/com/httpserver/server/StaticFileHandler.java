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
            
            // Check if file exists
            if (!file.exists()) {
                return createNotFoundResponse();
            }
            
            // If it's a directory, generate directory listing
            if (file.isDirectory()) {
                return generateDirectoryListing(file, requestPath);
            }
            
            // If it's not a file or not readable
            if (!file.isFile() || !file.canRead()) {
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
    
    private HttpResponse generateDirectoryListing(File directory, String requestPath) {
        try {
            File[] files = directory.listFiles();
            if (files == null) {
                return createNotFoundResponse();
            }
            
            // Sort files: directories first, then by name
            java.util.Arrays.sort(files, (a, b) -> {
                if (a.isDirectory() && !b.isDirectory()) return -1;
                if (!a.isDirectory() && b.isDirectory()) return 1;
                return a.getName().compareToIgnoreCase(b.getName());
            });
            
            StringBuilder html = new StringBuilder();
            html.append("<!DOCTYPE html>\n");
            html.append("<html>\n");
            html.append("<head>\n");
            html.append("<title>Directory listing for ").append(escapeHtml(requestPath)).append("</title>\n");
            html.append("<meta charset=\"utf-8\">\n");
            html.append("<style>\n");
            html.append("body { font-family: Arial, sans-serif; margin: 40px; }\n");
            html.append("h1 { border-bottom: 2px solid #ddd; padding-bottom: 10px; }\n");
            html.append("table { border-collapse: collapse; width: 100%; }\n");
            html.append("th, td { text-align: left; padding: 8px 12px; border-bottom: 1px solid #ddd; }\n");
            html.append("th { background-color: #f5f5f5; font-weight: bold; }\n");
            html.append("tr:hover { background-color: #f9f9f9; }\n");
            html.append("a { text-decoration: none; color: #0066cc; }\n");
            html.append("a:hover { text-decoration: underline; }\n");
            html.append(".directory { color: #0066cc; font-weight: bold; }\n");
            html.append(".file { color: #333; }\n");
            html.append(".size { text-align: right; font-family: monospace; }\n");
            html.append(".date { font-family: monospace; }\n");
            html.append("</style>\n");
            html.append("</head>\n");
            html.append("<body>\n");
            html.append("<h1>Directory listing for ").append(escapeHtml(requestPath)).append("</h1>\n");
            html.append("<table>\n");
            html.append("<thead>\n");
            html.append("<tr><th>Name</th><th>Size</th><th>Modified</th></tr>\n");
            html.append("</thead>\n");
            html.append("<tbody>\n");
            
            // Add parent directory link if not root
            if (!"/".equals(requestPath)) {
                String parentPath = requestPath.endsWith("/") ? requestPath + ".." : requestPath + "/..";
                html.append("<tr>\n");
                html.append("<td><a href=\"").append(escapeHtml(parentPath)).append("\" class=\"directory\">[Parent Directory]</a></td>\n");
                html.append("<td class=\"size\">-</td>\n");
                html.append("<td class=\"date\">-</td>\n");
                html.append("</tr>\n");
            }
            
            // Add files and directories
            for (File file : files) {
                String fileName = file.getName();
                String filePath = requestPath.endsWith("/") ? requestPath + fileName : requestPath + "/" + fileName;
                
                if (file.isDirectory()) {
                    filePath += "/";
                }
                
                html.append("<tr>\n");
                html.append("<td><a href=\"").append(escapeHtml(filePath)).append("\" class=\"")
                    .append(file.isDirectory() ? "directory" : "file").append("\">");
                
                if (file.isDirectory()) {
                    html.append("[").append(escapeHtml(fileName)).append("/]");
                } else {
                    html.append(escapeHtml(fileName));
                }
                
                html.append("</a></td>\n");
                html.append("<td class=\"size\">");
                
                if (file.isDirectory()) {
                    html.append("-");
                } else {
                    html.append(formatFileSize(file.length()));
                }
                
                html.append("</td>\n");
                html.append("<td class=\"date\">").append(formatHttpDate(file.lastModified())).append("</td>\n");
                html.append("</tr>\n");
            }
            
            html.append("</tbody>\n");
            html.append("</table>\n");
            html.append("<hr>\n");
            html.append("<address>NioHttpServer/1.0</address>\n");
            html.append("</body>\n");
            html.append("</html>");
            
            return HttpResponse.builder()
                .status(HttpStatus.OK)
                .contentType("text/html; charset=utf-8")
                .body(html.toString())
                .build();
                
        } catch (Exception e) {
            return HttpResponse.builder()
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .contentType("text/plain; charset=utf-8")
                .body("500 Internal Server Error: " + e.getMessage())
                .build();
        }
    }
    
    private String escapeHtml(String text) {
        return text.replace("&", "&amp;")
                  .replace("<", "&lt;")
                  .replace(">", "&gt;")
                  .replace("\"", "&quot;")
                  .replace("'", "&#x27;");
    }
    
    private String formatFileSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        if (bytes < 1024 * 1024 * 1024) return String.format("%.1f MB", bytes / (1024.0 * 1024.0));
        return String.format("%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }
}