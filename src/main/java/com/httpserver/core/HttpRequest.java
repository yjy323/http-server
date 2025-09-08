package com.httpserver.core;

import com.httpserver.parser.model.RequestLine;

public class HttpRequest {
    private final RequestLine requestLine;
    private final HttpHeaders headers;
    private final byte[] body;
    
    public HttpRequest(RequestLine requestLine, HttpHeaders headers) {
        this(requestLine, headers, new byte[0]);
    }
    
    public HttpRequest(RequestLine requestLine, HttpHeaders headers, byte[] body) {
        this.requestLine = requestLine;
        this.headers = headers;
        this.body = body != null ? body.clone() : new byte[0];
    }
    
    public RequestLine getRequestLine() {
        return requestLine;
    }
    
    public HttpHeaders getHeaders() {
        return headers;
    }
    
    // 편의 메서드들
    public HttpMethod getMethod() {
        return requestLine.getMethod();
    }
    
    public String getPath() {
        return requestLine.getRequestTarget();
    }
    
    public HttpVersion getVersion() {
        return requestLine.getVersion();
    }
    
    public String getHeader(String name) {
        return headers.getFirst(name);
    }
    
    public boolean hasHeader(String name) {
        return headers.contains(name);
    }
    
    public byte[] getBody() {
        return body.clone();
    }
    
    public String getBodyAsString() {
        return new String(body, java.nio.charset.StandardCharsets.UTF_8);
    }
    
    public boolean hasBody() {
        return body.length > 0;
    }
    
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append(requestLine.toString()).append("\r\n");
        sb.append(headers.toString());
        sb.append("\r\n");
        return sb.toString();
    }
}