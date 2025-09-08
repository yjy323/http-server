package com.httpserver.parser;

import com.httpserver.core.HttpHeaders;
import com.httpserver.core.HttpRequest;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class HttpRequestParser {
    private enum State {
        REQUEST_LINE, HEADERS, COMPLETE
    }
    
    private State currentState = State.REQUEST_LINE;
    private StringBuilder buffer = new StringBuilder();
    private RequestLine requestLine = null;
    private List<String> headerLines = new ArrayList<>();
    
    public ParseResult parse(ByteBuffer input) {
        try {
            // ByteBuffer의 데이터를 문자열로 변환하여 버퍼에 추가
            if (input.hasRemaining()) {
                byte[] bytes = new byte[input.remaining()];
                input.get(bytes);
                String data = new String(bytes, StandardCharsets.UTF_8);
                buffer.append(data);
            }
            
            return processBuffer();
        } catch (Exception e) {
            if (e instanceof HttpParseException) {
                return ParseResult.error((HttpParseException) e);
            }
            return ParseResult.error(new HttpParseException("Parsing error: " + e.getMessage(), 400));
        }
    }
    
    private ParseResult processBuffer() throws HttpParseException {
        String content = buffer.toString();
        
        while (true) {
            switch (currentState) {
                case REQUEST_LINE:
                    if (!content.contains("\r\n")) {
                        return ParseResult.incomplete(); // 요청라인이 완전하지 않음
                    }
                    
                    int firstCrLf = content.indexOf("\r\n");
                    String requestLineStr = content.substring(0, firstCrLf);
                    
                    // 요청라인 파싱
                    requestLine = RequestLine.parse(requestLineStr);
                    
                    // 버퍼에서 처리된 부분 제거
                    buffer.delete(0, firstCrLf + 2);
                    content = buffer.toString();
                    currentState = State.HEADERS;
                    break;
                    
                case HEADERS:
                    // 헤더 끝(\r\n\r\n) 또는 빈 헤더(\r\n) 찾기
                    if (content.equals("\r\n")) {
                        // 빈 헤더인 경우 - headerLines는 이미 빈 상태
                        currentState = State.COMPLETE;
                    } else if (content.contains("\r\n\r\n")) {
                        // 정상적인 헤더 종료 패턴 발견
                        int headersEnd = content.indexOf("\r\n\r\n");
                        String headersStr = content.substring(0, headersEnd);
                        if (!headersStr.trim().isEmpty()) {
                            String[] lines = headersStr.split("\r\n");
                            headerLines.addAll(Arrays.asList(lines));
                        }
                        
                        // 헤더 부분과 구분자를 버퍼에서 제거
                        buffer.delete(0, headersEnd + 4);
                        content = buffer.toString();
                        
                        currentState = State.COMPLETE;
                    } else {
                        return ParseResult.incomplete(); // 헤더가 완전하지 않음
                    }
                    break;
                    
                case COMPLETE:
                    // HttpHeaders 파싱 및 검증 (Host 헤더 검증 포함)
                    HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
                    
                    // Content-Length 체크하여 바디 파싱
                    String contentLengthStr = headers.getFirst("content-length");
                    byte[] bodyData = new byte[0]; // 기본값: 빈 바디
                    
                    if (contentLengthStr != null) {
                        try {
                            int contentLength = Integer.parseInt(contentLengthStr);
                            if (contentLength > 0) {
                                // 현재 버퍼에 바디 데이터가 충분한지 확인
                                String remainingContent = buffer.toString();
                                byte[] remainingBytes = remainingContent.getBytes(StandardCharsets.UTF_8);
                                
                                if (remainingBytes.length < contentLength) {
                                    // 바디 데이터가 부족함
                                    return ParseResult.incomplete();
                                }
                                
                                // 필요한 바디 데이터만 추출
                                bodyData = new byte[contentLength];
                                System.arraycopy(remainingBytes, 0, bodyData, 0, contentLength);
                                
                                // 처리된 바디 데이터를 버퍼에서 제거
                                String bodyStr = new String(bodyData, StandardCharsets.UTF_8);
                                if (buffer.toString().startsWith(bodyStr)) {
                                    buffer.delete(0, bodyStr.length());
                                }
                            }
                        } catch (NumberFormatException e) {
                            throw new HttpParseException("Invalid Content-Length header", 400);
                        }
                    }
                    
                    // 완전한 HttpRequest 객체 생성 (바디 포함)
                    HttpRequest request = new HttpRequest(requestLine, headers, bodyData);
                    return ParseResult.complete(request);
                    
            }
        }
    }
    
    public void reset() {
        currentState = State.REQUEST_LINE;
        buffer.setLength(0);
        requestLine = null;
        headerLines.clear();
    }
}