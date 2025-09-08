package com.httpserver.core;

import java.util.HashMap;
import java.util.Map;

public class MimeType {
    private static final Map<String, String> MIME_TYPES = new HashMap<>();
    
    static {
        // Text types
        MIME_TYPES.put("txt", "text/plain; charset=utf-8");
        MIME_TYPES.put("html", "text/html; charset=utf-8");
        MIME_TYPES.put("htm", "text/html; charset=utf-8");
        MIME_TYPES.put("css", "text/css; charset=utf-8");
        MIME_TYPES.put("js", "text/javascript; charset=utf-8");
        MIME_TYPES.put("json", "application/json; charset=utf-8");
        MIME_TYPES.put("xml", "text/xml; charset=utf-8");
        
        // Image types
        MIME_TYPES.put("jpg", "image/jpeg");
        MIME_TYPES.put("jpeg", "image/jpeg");
        MIME_TYPES.put("png", "image/png");
        MIME_TYPES.put("gif", "image/gif");
        MIME_TYPES.put("ico", "image/x-icon");
        MIME_TYPES.put("svg", "image/svg+xml");
        
        // Application types
        MIME_TYPES.put("pdf", "application/pdf");
        MIME_TYPES.put("zip", "application/zip");
        MIME_TYPES.put("tar", "application/x-tar");
        MIME_TYPES.put("gz", "application/gzip");
        
        // Font types
        MIME_TYPES.put("woff", "font/woff");
        MIME_TYPES.put("woff2", "font/woff2");
        MIME_TYPES.put("ttf", "font/ttf");
        MIME_TYPES.put("otf", "font/otf");
    }
    
    public static String getContentType(String filename) {
        if (filename == null || !filename.contains(".")) {
            return "application/octet-stream";
        }
        
        String extension = filename.substring(filename.lastIndexOf('.') + 1).toLowerCase();
        return MIME_TYPES.getOrDefault(extension, "application/octet-stream");
    }
    
    public static boolean isTextType(String contentType) {
        return contentType != null && 
               (contentType.startsWith("text/") || 
                contentType.startsWith("application/json") ||
                contentType.startsWith("application/xml"));
    }
    
    public static void addMimeType(String extension, String contentType) {
        MIME_TYPES.put(extension.toLowerCase(), contentType);
    }
}