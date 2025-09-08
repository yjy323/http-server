import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import static org.junit.jupiter.api.Assertions.*;

import com.httpserver.core.HttpMethod;
import com.httpserver.core.HttpRequest;
import com.httpserver.core.HttpVersion;
import com.httpserver.parser.HttpRequestParser;
import com.httpserver.parser.model.ParseResult;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * 기존 HttpRequestParserTest - 호환성을 위해 유지
 * 새로운 단위 테스트들은 별도 파일들로 분리됨:
 * - LineParserTest
 * - HttpHeaderParserTest  
 * - ContentLengthBodyParserTest
 * - ChunkedBodyParserTest
 * - HttpRequestParserIntegrationTest
 */
public class HttpRequestParserTest {
    
    private HttpRequestParser parser;
    
    @BeforeEach
    void setUp() {
        parser = new HttpRequestParser();
    }
    
    @Test
    void testCompleteHttpRequestParsing() {
        String httpRequest = "GET / HTTP/1.1\r\nHost: example.com\r\n\r\n";
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isComplete());
        HttpRequest request = result.getRequest();
        assertEquals(HttpMethod.GET, request.getMethod());
        assertEquals("/", request.getPath());
        assertEquals(HttpVersion.HTTP_1_1, request.getVersion());
        assertEquals("example.com", request.getHeader("Host"));
    }
    
    @Test
    void testCompletePostRequestParsing() {
        String httpRequest = "POST /items HTTP/1.1\r\nHost: api.com\r\nContent-Type: application/json\r\n\r\n";
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isComplete());
        HttpRequest request = result.getRequest();
        assertEquals(HttpMethod.POST, request.getMethod());
        assertEquals("/items", request.getPath());
        assertEquals("api.com", request.getHeader("Host"));
        assertEquals("application/json", request.getHeader("Content-Type"));
    }
    
    @Test
    void testCustomHeaderParsing() {
        String httpRequest = "GET / HTTP/1.1\r\nHost: test.com\r\nX-Custom: custom-value\r\n\r\n";
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isComplete());
        HttpRequest request = result.getRequest();
        assertEquals("test.com", request.getHeader("Host"));
        assertEquals("custom-value", request.getHeader("X-Custom"));
    }
    
    @Test
    void testHeadMethodParsing() {
        String httpRequest = "HEAD /status HTTP/1.1\r\nHost: health.com\r\n\r\n";
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isComplete());
        HttpRequest request = result.getRequest();
        assertEquals(HttpMethod.HEAD, request.getMethod());
        assertEquals("/status", request.getPath());
        assertEquals("health.com", request.getHeader("Host"));
    }
    
    @Test
    void testIncompleteRequestParsing() {
        String incompleteRequest = "GET / HTTP/1.1\r\nHost:";
        ByteBuffer buffer = ByteBuffer.wrap(incompleteRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isIncomplete());
    }
    
    @Test
    void testInvalidRequestLineError() {
        String invalidRequest = "INVALID / HTTP/1.1\r\nHost: example.com\r\n\r\n";
        ByteBuffer buffer = ByteBuffer.wrap(invalidRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isError());
        assertEquals(405, result.getError().getHttpStatus());
    }
    
    @Test
    void testMissingHostHeaderError() {
        String requestWithoutHost = "GET / HTTP/1.1\r\n\r\n";
        ByteBuffer buffer = ByteBuffer.wrap(requestWithoutHost.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isError());
        assertEquals(400, result.getError().getHttpStatus());
        assertTrue(result.getError().getMessage().contains("Host"));
    }
    
    @Test
    void testUnsupportedHttpVersionError() {
        String requestWithBadVersion = "GET / HTTP/1.2\r\nHost: example.com\r\n\r\n";
        ByteBuffer buffer = ByteBuffer.wrap(requestWithBadVersion.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isError());
        assertEquals(505, result.getError().getHttpStatus());
    }
    
    @Test
    void testPostRequestWithBody() {
        String httpRequest = "POST /api HTTP/1.1\r\n" +
                           "Host: example.com\r\n" +
                           "Content-Type: application/json\r\n" +
                           "Content-Length: 13\r\n" +
                           "\r\n" +
                           "Hello, World!";
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isComplete());
        HttpRequest request = result.getRequest();
        assertEquals(HttpMethod.POST, request.getMethod());
        assertEquals("/api", request.getPath());
        assertEquals("example.com", request.getHeader("Host"));
        assertEquals("application/json", request.getHeader("Content-Type"));
        assertEquals("13", request.getHeader("Content-Length"));
        
        assertTrue(request.hasBody());
        assertEquals("Hello, World!", request.getBodyAsString());
        assertEquals(13, request.getBody().length);
    }
    
    @Test
    void testPutRequestWithJsonBody() {
        String jsonBody = "{\"name\":\"test\",\"value\":42}";
        String httpRequest = "PUT /items/123 HTTP/1.1\r\n" +
                           "Host: api.example.com\r\n" +
                           "Content-Type: application/json\r\n" +
                           "Content-Length: " + jsonBody.length() + "\r\n" +
                           "\r\n" +
                           jsonBody;
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isComplete());
        HttpRequest request = result.getRequest();
        assertEquals(HttpMethod.PUT, request.getMethod());
        assertEquals("/items/123", request.getPath());
        assertEquals(jsonBody, request.getBodyAsString());
        assertEquals(jsonBody.length(), request.getBody().length);
    }
    
    @Test
    void testPostRequestWithZeroContentLength() {
        String httpRequest = "POST /submit HTTP/1.1\r\n" +
                           "Host: example.com\r\n" +
                           "Content-Length: 0\r\n" +
                           "\r\n";
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isComplete());
        HttpRequest request = result.getRequest();
        assertEquals(HttpMethod.POST, request.getMethod());
        assertEquals("/submit", request.getPath());
        assertFalse(request.hasBody());
        assertEquals("", request.getBodyAsString());
        assertEquals(0, request.getBody().length);
    }
    
    @Test
    void testIncompleteBodyRequest() {
        String httpRequest = "POST /data HTTP/1.1\r\n" +
                           "Host: example.com\r\n" +
                           "Content-Length: 20\r\n" +
                           "\r\n" +
                           "Only 10 char"; // 20바이트 중 13바이트만
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isIncomplete());
    }
    
    @Test
    void testChunkedTransferEncodingSimple() {
        String httpRequest = "POST /upload HTTP/1.1\r\n" +
                           "Host: example.com\r\n" +
                           "Transfer-Encoding: chunked\r\n" +
                           "\r\n" +
                           "5\r\n" +
                           "Hello\r\n" +
                           "0\r\n" +
                           "\r\n";
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isComplete());
        HttpRequest request = result.getRequest();
        assertEquals(HttpMethod.POST, request.getMethod());
        assertEquals("/upload", request.getPath());
        assertEquals("chunked", request.getHeader("Transfer-Encoding"));
        assertTrue(request.hasBody());
        assertEquals("Hello", request.getBodyAsString());
        assertEquals(5, request.getBody().length);
    }
    
    @Test
    void testChunkedTransferEncodingMultiple() {
        String httpRequest = "POST /data HTTP/1.1\r\n" +
                           "Host: api.example.com\r\n" +
                           "Transfer-Encoding: chunked\r\n" +
                           "\r\n" +
                           "7\r\n" +
                           "Mozilla\r\n" +
                           "9\r\n" +
                           "Developer\r\n" +
                           "7\r\n" +
                           "Network\r\n" +
                           "0\r\n" +
                           "\r\n";
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isComplete());
        HttpRequest request = result.getRequest();
        assertEquals(HttpMethod.POST, request.getMethod());
        assertEquals("MozillaDeveloperNetwork", request.getBodyAsString());
        assertEquals(23, request.getBody().length);
    }
    
    @Test
    void testChunkedTransferEncodingWithTrailer() {
        String httpRequest = "POST /api HTTP/1.1\r\n" +
                           "Host: example.com\r\n" +
                           "Transfer-Encoding: chunked\r\n" +
                           "\r\n" +
                           "4\r\n" +
                           "test\r\n" +
                           "0\r\n" +
                           "Expires: Wed, 21 Oct 2015 07:28:00 GMT\r\n" +
                           "\r\n";
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isComplete());
        HttpRequest request = result.getRequest();
        assertEquals("test", request.getBodyAsString());
        assertEquals("Wed, 21 Oct 2015 07:28:00 GMT", request.getHeader("Expires"));
    }
    
    @Test
    void testChunkedTransferEncodingWithExtensions() {
        String httpRequest = "POST /upload HTTP/1.1\r\n" +
                           "Host: example.com\r\n" +
                           "Transfer-Encoding: chunked\r\n" +
                           "\r\n" +
                           "5;charset=utf-8\r\n" +
                           "Hello\r\n" +
                           "0\r\n" +
                           "\r\n";
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isComplete());
        HttpRequest request = result.getRequest();
        assertEquals("Hello", request.getBodyAsString());
    }
    
    @Test
    void testChunkedTransferEncodingIncomplete() {
        String httpRequest = "POST /data HTTP/1.1\r\n" +
                           "Host: example.com\r\n" +
                           "Transfer-Encoding: chunked\r\n" +
                           "\r\n" +
                           "A\r\n" +
                           "Hello"; // 10바이트 중 5바이트만
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isIncomplete());
    }
    
    @Test
    void testInvalidChunkSize() {
        String httpRequest = "POST /data HTTP/1.1\r\n" +
                           "Host: example.com\r\n" +
                           "Transfer-Encoding: chunked\r\n" +
                           "\r\n" +
                           "INVALID\r\n" +
                           "Hello\r\n";
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isError());
        assertEquals(400, result.getError().getHttpStatus());
    }
    
    @Test
    void testTransferEncodingPriorityOverContentLength() {
        String httpRequest = "POST /data HTTP/1.1\r\n" +
                           "Host: example.com\r\n" +
                           "Content-Length: 100\r\n" +
                           "Transfer-Encoding: chunked\r\n" +
                           "\r\n" +
                           "4\r\n" +
                           "test\r\n" +
                           "0\r\n" +
                           "\r\n";
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isComplete());
        HttpRequest request = result.getRequest();
        assertEquals("test", request.getBodyAsString());
        assertEquals(4, request.getBody().length); // chunked가 우선, Content-Length 무시
    }
}