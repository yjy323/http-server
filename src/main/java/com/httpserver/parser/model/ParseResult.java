package com.httpserver.parser.model;

import com.httpserver.core.HttpRequest;
import com.httpserver.parser.HttpParseException;

public class ParseResult {
    public enum Status { INCOMPLETE, COMPLETE, ERROR }
    
    private final Status status;
    private final HttpRequest request;      // COMPLETE인 경우
    private final HttpParseException error; // ERROR인 경우
    
    private ParseResult(Status status, HttpRequest request, HttpParseException error) {
        this.status = status;
        this.request = request;
        this.error = error;
    }
    
    public static ParseResult incomplete() {
        return new ParseResult(Status.INCOMPLETE, null, null);
    }
    
    public static ParseResult complete(HttpRequest request) {
        return new ParseResult(Status.COMPLETE, request, null);
    }
    
    public static ParseResult error(HttpParseException error) {
        return new ParseResult(Status.ERROR, null, error);
    }
    
    public Status getStatus() {
        return status;
    }
    
    public HttpRequest getRequest() {
        return request;
    }
    
    public HttpParseException getError() {
        return error;
    }
    
    public boolean isComplete() {
        return status == Status.COMPLETE;
    }
    
    public boolean isIncomplete() {
        return status == Status.INCOMPLETE;
    }
    
    public boolean isError() {
        return status == Status.ERROR;
    }
}