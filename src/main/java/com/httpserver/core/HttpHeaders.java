package com.httpserver.core;

import com.httpserver.parser.HttpParseException;
import java.util.*;

public class HttpHeaders {
    private final Map<String, List<String>> headers;
    
    public HttpHeaders() {
        this.headers = new LinkedHashMap<>();
    }
    
    private HttpHeaders(Map<String, List<String>> headers) {
        this.headers = new LinkedHashMap<>(headers);
    }
    
    public String getFirst(String name) {
        List<String> values = headers.get(name.toLowerCase());
        return values != null && !values.isEmpty() ? values.getFirst() : null;
    }
    
    public List<String> getAll(String name) {
        List<String> values = headers.get(name.toLowerCase());
        return values != null ? new ArrayList<>(values) : new ArrayList<>();
    }
    
    public boolean contains(String name) {
        return headers.containsKey(name.toLowerCase());
    }
    
    public Set<String> getNames() {
        return new HashSet<>(headers.keySet());
    }
    
    public int size() {
        return headers.size();
    }
    
    public boolean isEmpty() {
        return headers.isEmpty();
    }
    
    public void add(String name, String value) {
        /*
            안전한 다중 값 헤더 처리

            [요청 구조]
            Content-Type: text/html
            Set-Cookie: id=123
            Set-Cookie: theme=dark

            [저장 구조]
            {
              "content-type" : ["text/html"],
              "set-cookie"   : ["id=123", "theme=dark"]
            }
         */
        String lowerName = name.toLowerCase();
        headers.computeIfAbsent(lowerName, k -> new ArrayList<>()).add(value);
    }
    
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            for (String value : entry.getValue()) {
                sb.append(entry.getKey()).append(": ").append(value).append("\r\n");
            }
        }
        return sb.toString();
    }
    
    public static HttpHeaders parse(List<String> headerLines) throws HttpParseException {
        HttpHeaders headers = new HttpHeaders();
        
        for (String line : headerLines) {
            if (line == null || line.trim().isEmpty()) {
                continue;
            }
            
            // RFC S-OBS-FOLD-REQUEST-001: Obsolete line folding 거부
            if (line.startsWith(" ") || line.startsWith("\t")) {
                throw new HttpParseException("Obsolete line folding not allowed", 400);
            }
            
            // RFC S-BARE-CR-REQUEST-001: Bare CR 검증
            // split("\r\n")으로 분리된 라인은 이미 CRLF가 제거된 상태이므로 \r이 있으면 안됨
            if (line.contains("\r")) {
                throw new HttpParseException("Bare CR not allowed in header", 400);
            }
            
            // 콜론 위치 찾기
            int colonIndex = line.indexOf(':');
            if (colonIndex == -1) {
                throw new HttpParseException("Invalid header format: missing colon", 400);
            }
            
            String name = line.substring(0, colonIndex);
            
            // 헤더명과 콜론 사이에 공백이 있는지 확인
            if (name.endsWith(" ") || name.endsWith("\t")) {
                throw new HttpParseException("Whitespace not allowed between header name and colon", 400);
            }
            
            // 헤더명이 비어있는지 확인
            if (name.trim().isEmpty()) {
                throw new HttpParseException("Empty header name", 400);
            }
            
            // 헤더값 추출 (콜론 뒤의 모든 내용, 앞뒤 공백 제거)
            String value = line.substring(colonIndex + 1).trim();
            
            headers.add(name.trim(), value);
        }
        
        return headers;
    }
    
    private static void validateHostHeader(HttpHeaders headers) throws HttpParseException {
        // RFC R-HOST-001: HTTP/1.1 요청은 Host 헤더를 단일로 포함해야 한다
        List<String> hostHeaders = headers.getAll("host");
        
        if (hostHeaders.isEmpty()) {
            throw new HttpParseException("Missing required Host header", 400);
        }
        
        if (hostHeaders.size() > 1) {
            throw new HttpParseException("Multiple Host headers not allowed", 400);
        }
    }
    
    public static HttpHeaders parseAndValidate(List<String> headerLines) throws HttpParseException {
        HttpHeaders headers = parse(headerLines);
        validateHostHeader(headers);
        return headers;
    }
}