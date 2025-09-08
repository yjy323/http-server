package com.httpserver.parser.service;

import com.httpserver.core.HttpHeaders;
import com.httpserver.parser.HttpParseException;
import java.nio.charset.StandardCharsets;

public class ContentLengthRequestBodyParser extends RequestBodyParser {
    
    @Override
    public RequestBodyParseResult parseBody(String content, StringBuilder buffer, HttpHeaders headers) throws HttpParseException {
        String contentLengthStr = headers.getFirst("content-length");
        
        if (contentLengthStr == null) {
            // Content-Length가 없으면 빈 바디
            return RequestBodyParseResult.complete(new byte[0]);
        }
        
        try {
            int contentLength = Integer.parseInt(contentLengthStr);
            if (contentLength <= 0) {
                return RequestBodyParseResult.complete(new byte[0]);
            }
            
            // 현재 버퍼에 바디 데이터가 충분한지 확인
            String remainingContent = buffer.toString();
            byte[] remainingBytes = remainingContent.getBytes(StandardCharsets.UTF_8);
            
            if (remainingBytes.length < contentLength) {
                // 바디 데이터가 부족함
                return RequestBodyParseResult.incomplete();
            }
            
            // 필요한 바디 데이터만 추출
            byte[] bodyData = new byte[contentLength];
            System.arraycopy(remainingBytes, 0, bodyData, 0, contentLength);
            
            // 처리된 바디 데이터를 버퍼에서 제거
            String bodyStr = new String(bodyData, StandardCharsets.UTF_8);
            if (buffer.toString().startsWith(bodyStr)) {
                buffer.delete(0, bodyStr.length());
            }
            
            return RequestBodyParseResult.complete(bodyData);
            
        } catch (NumberFormatException e) {
            throw new HttpParseException("Invalid Content-Length header", 400);
        }
    }
}