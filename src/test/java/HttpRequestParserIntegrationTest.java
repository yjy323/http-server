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

public class HttpRequestParserIntegrationTest {
    
    private HttpRequestParser parser;
    
    @BeforeEach
    void setUp() {
        parser = new HttpRequestParser();
    }
    
    @Test
    void testCompleteGetRequestIntegration() {
        String httpRequest = "GET / HTTP/1.1\r\nHost: example.com\r\n\r\n";
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isComplete());
        HttpRequest request = result.getRequest();
        assertEquals(HttpMethod.GET, request.getMethod());
        assertEquals("/", request.getPath());
        assertEquals(HttpVersion.HTTP_1_1, request.getVersion());
        assertEquals("example.com", request.getHeader("Host"));
        assertFalse(request.hasBody());
    }
    
    @Test
    void testPostRequestWithContentLengthIntegration() {
        String httpRequest = "POST /api HTTP/1.1\r\n" +
                           "Host: example.com\r\n" +
                           "Content-Type: application/json\r\n" +
                           "Content-Length: 27\r\n" +
                           "\r\n" +
                           "{\"name\":\"test\",\"value\":123}";
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isComplete());
        HttpRequest request = result.getRequest();
        assertEquals(HttpMethod.POST, request.getMethod());
        assertEquals("/api", request.getPath());
        assertEquals("example.com", request.getHeader("Host"));
        assertEquals("application/json", request.getHeader("Content-Type"));
        assertEquals("27", request.getHeader("Content-Length"));
        assertTrue(request.hasBody());
        assertEquals("{\"name\":\"test\",\"value\":123}", request.getBodyAsString());
    }
    
    @Test
    void testChunkedRequestIntegration() {
        String httpRequest = "POST /upload HTTP/1.1\r\n" +
                           "Host: example.com\r\n" +
                           "Transfer-Encoding: chunked\r\n" +
                           "\r\n" +
                           "5\r\n" +
                           "Hello\r\n" +
                           "6\r\n" +
                           " World\r\n" +
                           "1\r\n" +
                           "!\r\n" +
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
        assertEquals("Hello World!", request.getBodyAsString());
    }
    
    @Test
    void testChunkedRequestWithTrailerIntegration() {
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
    void testTransferEncodingPriorityOverContentLengthIntegration() {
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
    
    @Test
    void testIncompleteRequestIntegration() {
        String httpRequest = "GET / HTTP/1.1\r\nHost: exam"; // 불완전한 요청
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isIncomplete());
    }
    
    @Test
    void testInvalidMethodIntegration() {
        String httpRequest = "INVALID / HTTP/1.1\r\nHost: example.com\r\n\r\n";
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isError());
        assertEquals(405, result.getError().getHttpStatus());
    }
    
    @Test
    void testMissingHostHeaderIntegration() {
        String httpRequest = "GET / HTTP/1.1\r\n\r\n"; // Host 헤더 누락
        ByteBuffer buffer = ByteBuffer.wrap(httpRequest.getBytes(StandardCharsets.UTF_8));
        
        ParseResult result = parser.parse(buffer);
        
        assertTrue(result.isError());
        assertEquals(400, result.getError().getHttpStatus());
    }
}