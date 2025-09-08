package com.httpserver.parser;

import com.httpserver.core.HttpHeaders;
import java.util.List;

public abstract class BodyParser {
    
    public abstract BodyParseResult parseBody(String content, StringBuilder buffer, HttpHeaders headers) throws HttpParseException;
    
    public static class BodyParseResult {
        private final BodyParseStatus status;
        private final byte[] bodyData;
        private final List<String> trailerLines;
        
        public enum BodyParseStatus {
            INCOMPLETE, COMPLETE, CONTINUE_CHUNKED, TRAILER_NEEDED
        }
        
        private BodyParseResult(BodyParseStatus status, byte[] bodyData, List<String> trailerLines) {
            this.status = status;
            this.bodyData = bodyData;
            this.trailerLines = trailerLines;
        }
        
        public static BodyParseResult incomplete() {
            return new BodyParseResult(BodyParseStatus.INCOMPLETE, null, null);
        }
        
        public static BodyParseResult complete(byte[] bodyData) {
            return new BodyParseResult(BodyParseStatus.COMPLETE, bodyData, null);
        }
        
        public static BodyParseResult complete(byte[] bodyData, List<String> trailerLines) {
            return new BodyParseResult(BodyParseStatus.COMPLETE, bodyData, trailerLines);
        }
        
        public static BodyParseResult continueChunked() {
            return new BodyParseResult(BodyParseStatus.CONTINUE_CHUNKED, null, null);
        }
        
        public static BodyParseResult trailerNeeded() {
            return new BodyParseResult(BodyParseStatus.TRAILER_NEEDED, null, null);
        }
        
        public BodyParseStatus getStatus() {
            return status;
        }
        
        public byte[] getBodyData() {
            return bodyData;
        }
        
        public List<String> getTrailerLines() {
            return trailerLines;
        }
        
        public boolean isIncomplete() {
            return status == BodyParseStatus.INCOMPLETE;
        }
        
        public boolean isComplete() {
            return status == BodyParseStatus.COMPLETE;
        }
        
        public boolean needsContinue() {
            return status == BodyParseStatus.CONTINUE_CHUNKED;
        }
        
        public boolean needsTrailer() {
            return status == BodyParseStatus.TRAILER_NEEDED;
        }
    }
}