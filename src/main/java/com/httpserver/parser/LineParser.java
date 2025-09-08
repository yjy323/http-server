package com.httpserver.parser;

public class LineParser {
    
    public static LineParseResult parseRequestLine(String content) throws HttpParseException {
        if (!content.contains("\r\n")) {
            return LineParseResult.incomplete();
        }
        
        int firstCrLf = content.indexOf("\r\n");
        String requestLineStr = content.substring(0, firstCrLf);
        
        RequestLine requestLine = RequestLine.parse(requestLineStr);
        
        return LineParseResult.complete(requestLine, firstCrLf + 2);
    }
    
    public static class LineParseResult {
        private final boolean complete;
        private final RequestLine requestLine;
        private final int consumedBytes;
        
        private LineParseResult(boolean complete, RequestLine requestLine, int consumedBytes) {
            this.complete = complete;
            this.requestLine = requestLine;
            this.consumedBytes = consumedBytes;
        }
        
        public static LineParseResult complete(RequestLine requestLine, int consumedBytes) {
            return new LineParseResult(true, requestLine, consumedBytes);
        }
        
        public static LineParseResult incomplete() {
            return new LineParseResult(false, null, 0);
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