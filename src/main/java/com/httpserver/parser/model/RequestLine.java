package com.httpserver.parser.model;

import com.httpserver.core.HttpMethod;
import com.httpserver.core.HttpVersion;
import com.httpserver.parser.HttpParseException;

public class RequestLine {
    private final HttpMethod method;
    private final String requestTarget;
    private final HttpVersion version;
    
    public RequestLine(HttpMethod method, String requestTarget, HttpVersion version) {
        this.method = method;
        this.requestTarget = requestTarget;
        this.version = version;
    }
    
    public HttpMethod getMethod() {
        return method;
    }
    
    public String getRequestTarget() {
        return requestTarget;
    }
    
    public HttpVersion getVersion() {
        return version;
    }
    
    @Override
    public String toString() {
        return String.format("%s %s %s", method, requestTarget, version.getVersion());
    }
    
    public static RequestLine parse(String line) throws HttpParseException {
        if (line == null || line.trim().isEmpty()) {
            throw new HttpParseException("Empty request line", 400);
        }
        
        // RFC R-REQLINE-001: 요청라인은 'method SP request-target SP HTTP/1.1' 형식
        // 탭이나 다른 공백 문자 금지
        if (line.contains("\t") || line.contains("\r") || line.contains("\n")) {
            throw new HttpParseException("Invalid characters in request line", 400);
        }
        
        // 정확히 공백으로 3개 부분으로 분할
        String[] parts = line.split(" ");
        if (parts.length != 3) {
            throw new HttpParseException("Invalid request line format", 400);
        }
        
        // 공백이 2개가 아닌 경우 (연속 공백 등)
        String reconstructed = parts[0] + " " + parts[1] + " " + parts[2];
        if (!reconstructed.equals(line)) {
            throw new HttpParseException("Invalid spacing in request line", 400);
        }
        
        try {
            HttpMethod method = HttpMethod.fromString(parts[0]);
            String requestTarget = parts[1];
            HttpVersion version = HttpVersion.fromString(parts[2]);
            
            return new RequestLine(method, requestTarget, version);
        } catch (HttpParseException e) {
            // HttpMethod나 HttpVersion에서 발생한 예외를 그대로 전파
            throw e;
        }
    }
}