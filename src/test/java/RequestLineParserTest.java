import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import com.httpserver.core.HttpMethod;
import com.httpserver.core.HttpVersion;
import com.httpserver.parser.service.RequestLineParser;
import com.httpserver.parser.model.RequestLine;
import com.httpserver.parser.HttpParseException;

public class RequestLineParserTest {
    
    @Test
    void testCompleteRequestLineParsing() throws HttpParseException {
        String content = "GET / HTTP/1.1\r\nHost: example.com\r\n";
        
        RequestLineParser.RequestLineParseResult result = RequestLineParser.parseRequestLine(content);
        
        assertTrue(result.isComplete());
        assertEquals(16, result.getConsumedBytes()); // "GET / HTTP/1.1\r\n"
        
        RequestLine requestLine = result.getRequestLine();
        assertEquals(HttpMethod.GET, requestLine.getMethod());
        assertEquals("/", requestLine.getRequestTarget());
        assertEquals(HttpVersion.HTTP_1_1, requestLine.getVersion());
    }
    
    @Test
    void testPostRequestLineParsing() throws HttpParseException {
        String content = "POST /api/items HTTP/1.1\r\nContent-Type: application/json\r\n";
        
        RequestLineParser.RequestLineParseResult result = RequestLineParser.parseRequestLine(content);
        
        assertTrue(result.isComplete());
        assertEquals(26, result.getConsumedBytes()); // "POST /api/items HTTP/1.1\r\n"
        
        RequestLine requestLine = result.getRequestLine();
        assertEquals(HttpMethod.POST, requestLine.getMethod());
        assertEquals("/api/items", requestLine.getRequestTarget());
        assertEquals(HttpVersion.HTTP_1_1, requestLine.getVersion());
    }
    
    @Test
    void testIncompleteRequestLine() throws HttpParseException {
        String content = "GET / HTTP/1.1"; // \r\n이 없음
        
        RequestLineParser.RequestLineParseResult result = RequestLineParser.parseRequestLine(content);
        
        assertFalse(result.isComplete());
        assertEquals(0, result.getConsumedBytes());
        assertNull(result.getRequestLine());
    }
    
    @Test
    void testInvalidMethod() {
        String content = "INVALID / HTTP/1.1\r\n";
        
        assertThrows(HttpParseException.class, () -> {
            RequestLineParser.parseRequestLine(content);
        });
    }
    
    @Test
    void testInvalidHttpVersion() {
        String content = "GET / HTTP/2.0\r\n";
        
        assertThrows(HttpParseException.class, () -> {
            RequestLineParser.parseRequestLine(content);
        });
    }
    
    @Test
    void testMalformedRequestLine() {
        String content = "GET\r\n"; // 경로와 버전이 없음
        
        assertThrows(HttpParseException.class, () -> {
            RequestLineParser.parseRequestLine(content);
        });
    }
    
    @Test
    void testRequestLineWithQuery() throws HttpParseException {
        String content = "GET /search?q=test&limit=10 HTTP/1.1\r\n";
        
        RequestLineParser.RequestLineParseResult result = RequestLineParser.parseRequestLine(content);
        
        assertTrue(result.isComplete());
        RequestLine requestLine = result.getRequestLine();
        assertEquals(HttpMethod.GET, requestLine.getMethod());
        assertEquals("/search?q=test&limit=10", requestLine.getRequestTarget());
        assertEquals(HttpVersion.HTTP_1_1, requestLine.getVersion());
    }
    
    @Test
    void testRequestLineWithLongPath() throws HttpParseException {
        String longPath = "/very/long/path/with/many/segments/that/goes/on/and/on";
        String content = "PUT " + longPath + " HTTP/1.1\r\n";
        
        RequestLineParser.RequestLineParseResult result = RequestLineParser.parseRequestLine(content);
        
        assertTrue(result.isComplete());
        RequestLine requestLine = result.getRequestLine();
        assertEquals(HttpMethod.PUT, requestLine.getMethod());
        assertEquals(longPath, requestLine.getRequestTarget());
        assertEquals(HttpVersion.HTTP_1_1, requestLine.getVersion());
    }
}