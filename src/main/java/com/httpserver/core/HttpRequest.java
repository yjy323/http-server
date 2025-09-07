package com.httpserver.core;

import com.httpserver.parser.RequestLine;

public class HttpRequest {
    private final RequestLine requestLine;
    private final HttpHeaders headers;
    
    public HttpRequest(RequestLine requestLine, HttpHeaders headers) {
        this.requestLine = requestLine;
        this.headers = headers;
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
    
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append(requestLine.toString()).append("\r\n");
        sb.append(headers.toString());
        sb.append("\r\n");
        return sb.toString();
    }
}