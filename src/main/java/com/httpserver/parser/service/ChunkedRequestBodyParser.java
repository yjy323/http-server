package com.httpserver.parser.service;

import com.httpserver.core.HttpHeaders;
import com.httpserver.parser.HttpParseException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ChunkedRequestBodyParser extends RequestBodyParser {
    
    private List<byte[]> chunkData = new ArrayList<>();
    private List<String> trailerLines = new ArrayList<>();
    private int currentChunkSize = -1;
    
    @Override
    public RequestBodyParseResult parseBody(String content, StringBuilder buffer, HttpHeaders headers) throws HttpParseException {
        while (true) {
            if (currentChunkSize == -1) {
                // 청크 크기 읽기
                if (!content.contains("\r\n")) {
                    return RequestBodyParseResult.incomplete();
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
                    // 종료 청크 - 트레일러 파싱 필요
                    return RequestBodyParseResult.trailerNeeded();
                }
            }
            
            // 청크 데이터 + CRLF 읽기
            int totalNeeded = currentChunkSize + 2; // 데이터 + \r\n
            byte[] contentBytes = content.getBytes(StandardCharsets.UTF_8);
            
            if (contentBytes.length < totalNeeded) {
                return RequestBodyParseResult.incomplete();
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
    
    public RequestBodyParseResult parseTrailer(String content, StringBuilder buffer) throws HttpParseException {
        // 트레일러 헤더 파싱 (빈 라인으로 종료)
        if (content.equals("\r\n")) {
            // 빈 트레일러 - 파싱 완료
            buffer.delete(0, 2);
            return RequestBodyParseResult.complete(combineChunkedData(), trailerLines);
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
            return RequestBodyParseResult.complete(combineChunkedData(), trailerLines);
        } else {
            return RequestBodyParseResult.incomplete();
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
    
    public void reset() {
        chunkData.clear();
        trailerLines.clear();
        currentChunkSize = -1;
    }
}