package com.httpserver.core;

import com.httpserver.parser.HttpParseException;

public enum HttpVersion {
    HTTP_1_1("HTTP/1.1"),
    HTTP_1_0("HTTP/1.0");
    
    private final String version;
    
    HttpVersion(String version) {
        this.version = version;
    }
    
    public String getVersion() {
        return version;
    }
    
    public static HttpVersion fromString(String version) throws HttpParseException {
        if (version == null || version.trim().isEmpty()) {
            throw new HttpParseException("Empty HTTP version", 400);
        }
        
        for (HttpVersion httpVersion : HttpVersion.values()) {
            if (httpVersion.version.equals(version)) {
                return httpVersion;
            }
        }
        
        throw new HttpParseException("Unsupported HTTP version: " + version, 505);
    }
}