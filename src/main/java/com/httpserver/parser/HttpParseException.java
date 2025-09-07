package com.httpserver.parser;

public class HttpParseException extends Exception {
    private final int httpStatus;
    
    public HttpParseException(String message, int httpStatus) {
        super(message);
        this.httpStatus = httpStatus;
    }
    
    public int getHttpStatus() {
        return httpStatus;
    }
    
    @Override
    public String toString() {
        return String.format("HttpParseException: %s (HTTP %d)", getMessage(), httpStatus);
    }
}