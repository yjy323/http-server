package com.httpserver.parser.service;

import com.httpserver.parser.HttpParseException;
import com.httpserver.parser.model.RequestLine;

public class RequestLineParser {
    
    public static RequestLineParseResult parseRequestLine(String content) throws HttpParseException {
        if (!content.contains("\r\n")) {
            return RequestLineParseResult.incomplete();
        }
        
        int firstCrLf = content.indexOf("\r\n");
        String requestLineStr = content.substring(0, firstCrLf);
        
        // RFC S-REQLINE-HEADER-GAP-001: 요청라인과 헤더 사이에 빈 줄이 있으면 안됨
        if (content.length() > firstCrLf + 2) {
            String afterRequestLine = content.substring(firstCrLf + 2);
            if (afterRequestLine.startsWith("\r\n")) {
                throw new HttpParseException("Empty line between request line and headers not allowed", 400);
            }
        }
        
        RequestLine requestLine = RequestLine.parse(requestLineStr);
        
        return RequestLineParseResult.complete(requestLine, firstCrLf + 2);
    }
    
    public static class RequestLineParseResult {
        private final boolean complete;
        private final RequestLine requestLine;
        private final int consumedBytes;
        
        private RequestLineParseResult(boolean complete, RequestLine requestLine, int consumedBytes) {
            this.complete = complete;
            this.requestLine = requestLine;
            this.consumedBytes = consumedBytes;
        }
        
        public static RequestLineParseResult complete(RequestLine requestLine, int consumedBytes) {
            return new RequestLineParseResult(true, requestLine, consumedBytes);
        }
        
        public static RequestLineParseResult incomplete() {
            return new RequestLineParseResult(false, null, 0);
        }
        
        public boolean isComplete() {
            return complete;
        }
        
        public RequestLine getRequestLine() {
            return requestLine;
        }
        
        public int getConsumedBytes() {
            return consumedBytes;
        }
    }
}