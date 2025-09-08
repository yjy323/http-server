package com.httpserver.parser.service;

import com.httpserver.core.HttpHeaders;
import com.httpserver.parser.HttpParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class RequestHeaderParser {
    
    public static RequestHeaderParseResult parseHeaders(String content) throws HttpParseException {
        // 빈 헤더(\r\n) 찾기
        if (content.equals("\r\n")) {
            return RequestHeaderParseResult.complete(new ArrayList<>(), 2);
        } 
        // 헤더 끝(\r\n\r\n) 찾기
        else if (content.contains("\r\n\r\n")) {
            int headersEnd = content.indexOf("\r\n\r\n");
            String headersStr = content.substring(0, headersEnd);
            List<String> headerLines = new ArrayList<>();
            
            if (!headersStr.trim().isEmpty()) {
                String[] lines = headersStr.split("\r\n");
                headerLines.addAll(Arrays.asList(lines));
            }
            
            return RequestHeaderParseResult.complete(headerLines, headersEnd + 4);
        } else {
            return RequestHeaderParseResult.incomplete();
        }
    }
    
    public static class RequestHeaderParseResult {
        private final boolean complete;
        private final List<String> headerLines;
        private final int consumedBytes;
        
        private RequestHeaderParseResult(boolean complete, List<String> headerLines, int consumedBytes) {
            this.complete = complete;
            this.headerLines = headerLines;
            this.consumedBytes = consumedBytes;
        }
        
        public static RequestHeaderParseResult complete(List<String> headerLines, int consumedBytes) {
            return new RequestHeaderParseResult(true, headerLines, consumedBytes);
        }
        
        public static RequestHeaderParseResult incomplete() {
            return new RequestHeaderParseResult(false, null, 0);
        }
        
        public boolean isComplete() {
            return complete;
        }
        
        public List<String> getHeaderLines() {
            return headerLines;
        }
        
        public int getConsumedBytes() {
            return consumedBytes;
        }
        
        public HttpHeaders toHttpHeaders() throws HttpParseException {
            return HttpHeaders.parseAndValidate(headerLines);
        }
    }
}