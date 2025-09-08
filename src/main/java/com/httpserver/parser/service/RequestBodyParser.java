package com.httpserver.parser.service;

import com.httpserver.core.HttpHeaders;
import com.httpserver.parser.HttpParseException;
import java.util.List;

public abstract class RequestBodyParser {
    
    public abstract RequestBodyParseResult parseBody(String content, StringBuilder buffer, HttpHeaders headers) throws HttpParseException;
    
    public static class RequestBodyParseResult {
        private final RequestBodyParseStatus status;
        private final byte[] bodyData;
        private final List<String> trailerLines;
        
        public enum RequestBodyParseStatus {
            INCOMPLETE, COMPLETE, CONTINUE_CHUNKED, TRAILER_NEEDED
        }
        
        private RequestBodyParseResult(RequestBodyParseStatus status, byte[] bodyData, List<String> trailerLines) {
            this.status = status;
            this.bodyData = bodyData;
            this.trailerLines = trailerLines;
        }
        
        public static RequestBodyParseResult incomplete() {
            return new RequestBodyParseResult(RequestBodyParseStatus.INCOMPLETE, null, null);
        }
        
        public static RequestBodyParseResult complete(byte[] bodyData) {
            return new RequestBodyParseResult(RequestBodyParseStatus.COMPLETE, bodyData, null);
        }
        
        public static RequestBodyParseResult complete(byte[] bodyData, List<String> trailerLines) {
            return new RequestBodyParseResult(RequestBodyParseStatus.COMPLETE, bodyData, trailerLines);
        }
        
        public static RequestBodyParseResult continueChunked() {
            return new RequestBodyParseResult(RequestBodyParseStatus.CONTINUE_CHUNKED, null, null);
        }
        
        public static RequestBodyParseResult trailerNeeded() {
            return new RequestBodyParseResult(RequestBodyParseStatus.TRAILER_NEEDED, null, null);
        }
        
        public RequestBodyParseStatus getStatus() {
            return status;
        }
        
        public byte[] getBodyData() {
            return bodyData;
        }
        
        public List<String> getTrailerLines() {
            return trailerLines;
        }
        
        public boolean isIncomplete() {
            return status == RequestBodyParseStatus.INCOMPLETE;
        }
        
        public boolean isComplete() {
            return status == RequestBodyParseStatus.COMPLETE;
        }
        
        public boolean needsContinue() {
            return status == RequestBodyParseStatus.CONTINUE_CHUNKED;
        }
        
        public boolean needsTrailer() {
            return status == RequestBodyParseStatus.TRAILER_NEEDED;
        }
    }
}