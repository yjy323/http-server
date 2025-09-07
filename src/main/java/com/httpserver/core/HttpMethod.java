package com.httpserver.core;

import com.httpserver.parser.HttpParseException;

public enum HttpMethod {
    GET, POST, HEAD, DELETE, PUT, PATCH, OPTIONS, TRACE, CONNECT;
    
    public static HttpMethod fromString(String method) throws HttpParseException {
        if (method == null || method.trim().isEmpty()) {
            throw new HttpParseException("Empty HTTP method", 400);
        }
        
        try {
            return HttpMethod.valueOf(method.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new HttpParseException("Unsupported HTTP method: " + method, 405);
        }
    }
}