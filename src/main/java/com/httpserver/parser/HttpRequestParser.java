package com.httpserver.parser;

import com.httpserver.core.HttpHeaders;
import com.httpserver.core.HttpRequest;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class HttpRequestParser {
    private enum State {
        REQUEST_LINE, HEADERS, CHUNKED_BODY, TRAILER, COMPLETE
    }
    
    private State currentState = State.REQUEST_LINE;
    private StringBuilder buffer = new StringBuilder();
    private RequestLine requestLine = null;
    private List<String> headerLines = new ArrayList<>();
    private List<byte[]> chunkData = new ArrayList<>();
    private List<String> trailerLines = new ArrayList<>();
    private int currentChunkSize = -1;
    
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
                        
                        // Transfer-Encoding 체크하여 상태 결정
                        HttpHeaders tempHeaders = HttpHeaders.parseAndValidate(headerLines);
                        String transferEncoding = tempHeaders.getFirst("transfer-encoding");
                        if (transferEncoding != null && transferEncoding.toLowerCase().contains("chunked")) {
                            currentState = State.CHUNKED_BODY;
                        } else {
                            currentState = State.COMPLETE;
                        }
                    } else {
                        return ParseResult.incomplete(); // 헤더가 완전하지 않음
                    }
                    break;
                    
                case CHUNKED_BODY:
                    return parseChunkedBody(content);
                    
                case TRAILER:
                    return parseTrailer(content);
                    
                case COMPLETE:
                    // HttpHeaders 파싱 및 검증 (Host 헤더 검증 포함)
                    HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
                    
                    // RFC 9112 우선순위: Transfer-Encoding이 있으면 chunked, 없으면 Content-Length
                    String transferEncoding = headers.getFirst("transfer-encoding");
                    if (transferEncoding != null && transferEncoding.toLowerCase().contains("chunked")) {
                        // 청크된 바디 데이터 결합
                        byte[] bodyData = combineChunkedData();
                        
                        // 트레일러가 있으면 헤더에 추가
                        if (!trailerLines.isEmpty()) {
                            headers = HttpHeaders.parseAndValidate(combineHeadersWithTrailer());
                        }
                        
                        HttpRequest request = new HttpRequest(requestLine, headers, bodyData);
                        return ParseResult.complete(request);
                    } else {
                        // 기존 Content-Length 기반 파싱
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
    }
    
    public void reset() {
        currentState = State.REQUEST_LINE;
        buffer.setLength(0);
        requestLine = null;
        headerLines.clear();
        chunkData.clear();
        trailerLines.clear();
        currentChunkSize = -1;
    }
    
    private ParseResult parseChunkedBody(String content) throws HttpParseException {
        while (true) {
            if (currentChunkSize == -1) {
                // 청크 크기 읽기
                if (!content.contains("\r\n")) {
                    return ParseResult.incomplete(); // 청크 크기 라인이 완전하지 않음
                }
                
                int crlfPos = content.indexOf("\r\n");
                String chunkSizeLine = content.substring(0, crlfPos);
                
                // 청크 확장자 무시 (예: "5;charset=utf-8" -> "5")
                String chunkSizeStr = chunkSizeLine.split(";")[0].trim();
                
                try {
                    currentChunkSize = Integer.parseInt(chunkSizeStr, 16); // 16진수 파싱
                } catch (NumberFormatException e) {
                    throw new HttpParseException("Invalid chunk size: " + chunkSizeStr, 400);
                }
                
                // 청크 크기 라인과 CRLF 제거
                buffer.delete(0, crlfPos + 2);
                content = buffer.toString();
                
                if (currentChunkSize == 0) {
                    // 종료 청크 - 트레일러로 전환
                    currentState = State.TRAILER;
                    return processBuffer(); // 트레일러 파싱으로 넘어감
                }
            }
            
            // 청크 데이터 + CRLF 읽기
            int totalNeeded = currentChunkSize + 2; // 데이터 + \r\n
            byte[] contentBytes = content.getBytes(StandardCharsets.UTF_8);
            
            if (contentBytes.length < totalNeeded) {
                return ParseResult.incomplete(); // 청크 데이터가 완전하지 않음
            }
            
            // 청크 데이터 추출 (CRLF 제외)
            byte[] chunkBytes = new byte[currentChunkSize];
            System.arraycopy(contentBytes, 0, chunkBytes, 0, currentChunkSize);
            chunkData.add(chunkBytes);
            
            // CRLF 검증
            if (contentBytes[currentChunkSize] != '\r' || contentBytes[currentChunkSize + 1] != '\n') {
                throw new HttpParseException("Invalid chunk format: missing CRLF after chunk data", 400);
            }
            
            // 처리된 청크 데이터와 CRLF를 버퍼에서 제거
            buffer.delete(0, totalNeeded);
            content = buffer.toString();
            
            // 다음 청크를 위해 리셋
            currentChunkSize = -1;
        }
    }
    
    private ParseResult parseTrailer(String content) throws HttpParseException {
        // 트레일러 헤더 파싱 (빈 라인으로 종료)
        if (content.equals("\r\n")) {
            // 빈 트레일러 - 파싱 완료
            buffer.delete(0, 2);
            currentState = State.COMPLETE;
            return processBuffer();
        } else if (content.contains("\r\n\r\n")) {
            // 트레일러 헤더들이 있음
            int trailerEnd = content.indexOf("\r\n\r\n");
            String trailerStr = content.substring(0, trailerEnd);
            if (!trailerStr.trim().isEmpty()) {
                String[] lines = trailerStr.split("\r\n");
                trailerLines.addAll(Arrays.asList(lines));
            }
            
            // 트레일러 부분과 구분자를 버퍼에서 제거
            buffer.delete(0, trailerEnd + 4);
            currentState = State.COMPLETE;
            return processBuffer();
        } else {
            return ParseResult.incomplete(); // 트레일러가 완전하지 않음
        }
    }
    
    private byte[] combineChunkedData() {
        if (chunkData.isEmpty()) {
            return new byte[0];
        }
        
        // 전체 크기 계산
        int totalSize = 0;
        for (byte[] chunk : chunkData) {
            totalSize += chunk.length;
        }
        
        // 모든 청크 데이터 결합
        byte[] combined = new byte[totalSize];
        int offset = 0;
        for (byte[] chunk : chunkData) {
            System.arraycopy(chunk, 0, combined, offset, chunk.length);
            offset += chunk.length;
        }
        
        return combined;
    }
    
    private List<String> combineHeadersWithTrailer() {
        List<String> combined = new ArrayList<>(headerLines);
        combined.addAll(trailerLines);
        return combined;
    }
}