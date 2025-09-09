package com.httpserver.core;

import java.nio.charset.StandardCharsets;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class HttpResponse {
    private final HttpVersion version;
    private final HttpStatus status;
    private final HttpHeaders headers;
    private final byte[] body;
    
    private HttpResponse(HttpVersion version, HttpStatus status, HttpHeaders headers, byte[] body) {
        this.version = version;
        this.status = status;
        this.headers = headers;
        this.body = body != null ? body.clone() : new byte[0];
    }
    
    public HttpVersion getVersion() {
        return version;
    }
    
    public HttpStatus getStatus() {
        return status;
    }
    
    public HttpHeaders getHeaders() {
        return headers;
    }
    
    public byte[] getBody() {
        return body.clone();
    }
    
    public String getBodyAsString() {
        return new String(body, StandardCharsets.UTF_8);
    }
    
    public boolean hasBody() {
        return body.length > 0;
    }
    
    public String getHeader(String name) {
        return headers.getFirst(name);
    }
    
    public void addHeader(String name, String value) {
        // HttpResponse는 불변 객체로 설계되었지만, 
        // 연결 관리를 위해 헤더 추가를 허용하는 임시 메서드
        // 실제로는 Builder를 통해 처리하는 것이 더 좋은 설계
        headers.add(name, value);
    }
    
    public byte[] toBytes() {
        StringBuilder response = new StringBuilder();
        
        // Status line
        response.append(version.getVersion())
                .append(" ")
                .append(status.toString())
                .append("\r\n");
        
        // Headers
        response.append(headers.toString());
        
        // Empty line
        response.append("\r\n");
        
        // Convert header part to bytes
        byte[] headerBytes = response.toString().getBytes(StandardCharsets.UTF_8);
        
        // Combine header and body
        byte[] result = new byte[headerBytes.length + body.length];
        System.arraycopy(headerBytes, 0, result, 0, headerBytes.length);
        System.arraycopy(body, 0, result, headerBytes.length, body.length);
        
        return result;
    }
    
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append(version.getVersion()).append(" ").append(status.toString()).append("\r\n");
        sb.append(headers.toString());
        sb.append("\r\n");
        if (hasBody()) {
            sb.append(getBodyAsString());
        }
        return sb.toString();
    }
    
    public static Builder builder() {
        return new Builder();
    }
    
    public static class Builder {
        private HttpVersion version = HttpVersion.HTTP_1_1;
        private HttpStatus status = HttpStatus.OK;
        private List<String> headerLines = new ArrayList<>();
        private byte[] body = new byte[0];
        
        public Builder version(HttpVersion version) {
            this.version = version;
            return this;
        }
        
        public Builder status(HttpStatus status) {
            this.status = status;
            return this;
        }
        
        public Builder header(String name, String value) {
            headerLines.add(name + ": " + value);
            return this;
        }
        
        public Builder contentType(String contentType) {
            return header("Content-Type", contentType);
        }
        
        public Builder contentLength(long length) {
            return header("Content-Length", String.valueOf(length));
        }
        
        public Builder body(String body) {
            this.body = body.getBytes(StandardCharsets.UTF_8);
            return contentLength(this.body.length);
        }
        
        public Builder body(byte[] body) {
            this.body = body != null ? body.clone() : new byte[0];
            return contentLength(this.body.length);
        }
        
        public Builder date() {
            String dateStr = ZonedDateTime.now().format(DateTimeFormatter.RFC_1123_DATE_TIME);
            return header("Date", dateStr);
        }
        
        public Builder server(String serverName) {
            return header("Server", serverName);
        }
        
        public HttpResponse build() {
            try {
                // Always add Date header if not present
                boolean hasDate = headerLines.stream()
                    .anyMatch(h -> h.toLowerCase().startsWith("date:"));
                if (!hasDate) {
                    date();
                }
                
                // Always add Server header if not present
                boolean hasServer = headerLines.stream()
                    .anyMatch(h -> h.toLowerCase().startsWith("server:"));
                if (!hasServer) {
                    server("NioHttpServer/1.0");
                }
                
                HttpHeaders headers = HttpHeaders.parse(headerLines);
                return new HttpResponse(version, status, headers, body);
            } catch (Exception e) {
                throw new RuntimeException("Failed to build HTTP response", e);
            }
        }
    }
}