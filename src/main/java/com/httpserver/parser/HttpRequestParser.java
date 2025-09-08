package com.httpserver.parser;

import com.httpserver.core.HttpHeaders;
import com.httpserver.core.HttpRequest;
import com.httpserver.parser.service.RequestLineParser;
import com.httpserver.parser.service.RequestHeaderParser;
import com.httpserver.parser.service.RequestBodyParser;
import com.httpserver.parser.service.ContentLengthRequestBodyParser;
import com.httpserver.parser.service.ChunkedRequestBodyParser;
import com.httpserver.parser.model.RequestLine;
import com.httpserver.parser.model.ParseResult;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class HttpRequestParser {
    private enum State {
        REQUEST_LINE, HEADERS, BODY, TRAILER, COMPLETE
    }
    
    private State currentState = State.REQUEST_LINE;
    private StringBuilder buffer = new StringBuilder();
    private RequestLine requestLine = null;
    private HttpHeaders headers = null;
    private RequestBodyParser bodyParser = null;
    private ChunkedRequestBodyParser chunkedParser = null;
    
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
                    RequestLineParser.RequestLineParseResult lineResult = RequestLineParser.parseRequestLine(content);
                    if (!lineResult.isComplete()) {
                        return ParseResult.incomplete();
                    }
                    
                    requestLine = lineResult.getRequestLine();
                    buffer.delete(0, lineResult.getConsumedBytes());
                    content = buffer.toString();
                    currentState = State.HEADERS;
                    break;
                    
                case HEADERS:
                    RequestHeaderParser.RequestHeaderParseResult headerResult = RequestHeaderParser.parseHeaders(content);
                    if (!headerResult.isComplete()) {
                        return ParseResult.incomplete();
                    }
                    
                    headers = headerResult.toHttpHeaders();
                    buffer.delete(0, headerResult.getConsumedBytes());
                    content = buffer.toString();
                    
                    // RFC 9112 우선순위: Transfer-Encoding이 있으면 chunked, 없으면 Content-Length
                    String transferEncoding = headers.getFirst("transfer-encoding");
                    if (transferEncoding != null && transferEncoding.toLowerCase().contains("chunked")) {
                        chunkedParser = new ChunkedRequestBodyParser();
                        currentState = State.BODY;
                    } else {
                        bodyParser = new ContentLengthRequestBodyParser();
                        currentState = State.BODY;
                    }
                    break;
                    
                case BODY:
                    if (chunkedParser != null) {
                        // Chunked 파싱
                        RequestBodyParser.RequestBodyParseResult bodyResult = chunkedParser.parseBody(content, buffer, headers);
                        if (bodyResult.isIncomplete()) {
                            return ParseResult.incomplete();
                        } else if (bodyResult.needsTrailer()) {
                            currentState = State.TRAILER;
                            content = buffer.toString();
                            break;
                        } else {
                            // 예상치 못한 상태
                            throw new HttpParseException("Unexpected chunked parsing state", 400);
                        }
                    } else {
                        // Content-Length 파싱
                        RequestBodyParser.RequestBodyParseResult bodyResult = bodyParser.parseBody(content, buffer, headers);
                        if (bodyResult.isIncomplete()) {
                            return ParseResult.incomplete();
                        } else if (bodyResult.isComplete()) {
                            HttpRequest request = new HttpRequest(requestLine, headers, bodyResult.getBodyData());
                            return ParseResult.complete(request);
                        }
                    }
                    break;
                    
                case TRAILER:
                    if (chunkedParser != null) {
                        RequestBodyParser.RequestBodyParseResult trailerResult = chunkedParser.parseTrailer(content, buffer);
                        if (trailerResult.isIncomplete()) {
                            return ParseResult.incomplete();
                        } else if (trailerResult.isComplete()) {
                            // 트레일러가 있으면 헤더에 추가
                            HttpHeaders finalHeaders = headers;
                            if (trailerResult.getTrailerLines() != null && !trailerResult.getTrailerLines().isEmpty()) {
                                List<String> combinedHeaders = new ArrayList<>(Arrays.asList(headers.toString().split("\n")));
                                combinedHeaders.addAll(trailerResult.getTrailerLines());
                                finalHeaders = HttpHeaders.parseAndValidate(combinedHeaders);
                            }
                            
                            HttpRequest request = new HttpRequest(requestLine, finalHeaders, trailerResult.getBodyData());
                            return ParseResult.complete(request);
                        }
                    }
                    break;
                    
            }
        }
    }
    
    public void reset() {
        currentState = State.REQUEST_LINE;
        buffer.setLength(0);
        requestLine = null;
        headers = null;
        bodyParser = null;
        if (chunkedParser != null) {
            chunkedParser.reset();
            chunkedParser = null;
        }
    }
}