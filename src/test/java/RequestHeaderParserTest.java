import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import com.httpserver.core.HttpHeaders;
import com.httpserver.parser.service.RequestHeaderParser;
import com.httpserver.parser.HttpParseException;
import java.util.List;

public class RequestHeaderParserTest {
    
    @Test
    void testEmptyHeaders() throws HttpParseException {
        String content = "\r\n";
        
        RequestHeaderParser.RequestHeaderParseResult result = RequestHeaderParser.parseHeaders(content);
        
        assertTrue(result.isComplete());
        assertEquals(2, result.getConsumedBytes()); // "\r\n"
        assertTrue(result.getHeaderLines().isEmpty());
        
        // 빈 헤더는 Host가 없어서 검증 시 예외 발생
        assertThrows(HttpParseException.class, () -> {
            result.toHttpHeaders();
        });
    }
    
    @Test
    void testSingleHeader() throws HttpParseException {
        String content = "Host: example.com\r\n\r\n";
        
        RequestHeaderParser.RequestHeaderParseResult result = RequestHeaderParser.parseHeaders(content);
        
        assertTrue(result.isComplete());
        assertEquals(21, result.getConsumedBytes()); // "Host: example.com\r\n\r\n"
        assertEquals(1, result.getHeaderLines().size());
        assertEquals("Host: example.com", result.getHeaderLines().get(0));
        
        HttpHeaders headers = result.toHttpHeaders();
        assertEquals("example.com", headers.getFirst("Host"));
    }
    
    @Test
    void testMultipleHeaders() throws HttpParseException {
        String content = "Host: api.example.com\r\n" +
                        "Content-Type: application/json\r\n" +
                        "Content-Length: 25\r\n" +
                        "\r\n";
        
        RequestHeaderParser.RequestHeaderParseResult result = RequestHeaderParser.parseHeaders(content);
        
        assertTrue(result.isComplete());
        assertEquals(3, result.getHeaderLines().size());
        assertEquals("Host: api.example.com", result.getHeaderLines().get(0));
        assertEquals("Content-Type: application/json", result.getHeaderLines().get(1));
        assertEquals("Content-Length: 25", result.getHeaderLines().get(2));
        
        HttpHeaders headers = result.toHttpHeaders();
        assertEquals("api.example.com", headers.getFirst("Host"));
        assertEquals("application/json", headers.getFirst("Content-Type"));
        assertEquals("25", headers.getFirst("Content-Length"));
    }
    
    @Test
    void testIncompleteHeaders() throws HttpParseException {
        String content = "Host: example.com\r\nContent-Type: text/plain"; // \r\n\r\n이 없음
        
        RequestHeaderParser.RequestHeaderParseResult result = RequestHeaderParser.parseHeaders(content);
        
        assertFalse(result.isComplete());
        assertEquals(0, result.getConsumedBytes());
        assertNull(result.getHeaderLines());
    }
    
    @Test
    void testHeadersWithWhitespace() throws HttpParseException {
        String content = "Host: example.com\r\n" +
                        "User-Agent:   Mozilla/5.0   \r\n" +
                        "Accept:*/*\r\n" +
                        "\r\n";
        
        RequestHeaderParser.RequestHeaderParseResult result = RequestHeaderParser.parseHeaders(content);
        
        assertTrue(result.isComplete());
        assertEquals(3, result.getHeaderLines().size());
        
        HttpHeaders headers = result.toHttpHeaders();
        assertEquals("example.com", headers.getFirst("Host"));
        assertEquals("Mozilla/5.0", headers.getFirst("User-Agent"));
        assertEquals("*/*", headers.getFirst("Accept"));
    }
    
    @Test
    void testTransferEncodingHeader() throws HttpParseException {
        String content = "Host: localhost:8080\r\n" +
                        "Transfer-Encoding: chunked\r\n" +
                        "\r\n";
        
        RequestHeaderParser.RequestHeaderParseResult result = RequestHeaderParser.parseHeaders(content);
        
        assertTrue(result.isComplete());
        assertEquals(2, result.getHeaderLines().size());
        
        HttpHeaders headers = result.toHttpHeaders();
        assertEquals("localhost:8080", headers.getFirst("Host"));
        assertEquals("chunked", headers.getFirst("Transfer-Encoding"));
    }
    
    @Test
    void testMissingHostHeader() throws HttpParseException {
        String content = "Content-Type: application/json\r\n\r\n";
        
        RequestHeaderParser.RequestHeaderParseResult result = RequestHeaderParser.parseHeaders(content);
        
        assertTrue(result.isComplete());
        
        // Host 헤더 검증은 HttpHeaders.parseAndValidate에서 수행됨
        assertThrows(HttpParseException.class, () -> {
            result.toHttpHeaders();
        });
    }
    
    @Test
    void testCaseInsensitiveHeaders() throws HttpParseException {
        String content = "host: example.com\r\n" +
                        "CONTENT-TYPE: application/json\r\n" +
                        "content-length: 10\r\n" +
                        "\r\n";
        
        RequestHeaderParser.RequestHeaderParseResult result = RequestHeaderParser.parseHeaders(content);
        
        assertTrue(result.isComplete());
        assertEquals(3, result.getHeaderLines().size());
        
        HttpHeaders headers = result.toHttpHeaders();
        assertEquals("example.com", headers.getFirst("host"));
        assertEquals("application/json", headers.getFirst("content-type"));
        assertEquals("10", headers.getFirst("content-length"));
    }
}