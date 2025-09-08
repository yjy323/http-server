import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import com.httpserver.core.HttpMethod;
import com.httpserver.core.HttpVersion;
import com.httpserver.parser.HttpParseException;
import com.httpserver.parser.model.RequestLine;

public class RequestLineTest {
    
    @Test
    void testValidRequestLineGET() {
        try {
            RequestLine line = RequestLine.parse("GET / HTTP/1.1");
            assertEquals(HttpMethod.GET, line.getMethod());
            assertEquals("/", line.getRequestTarget());
            assertEquals(HttpVersion.HTTP_1_1, line.getVersion());
        } catch (HttpParseException e) {
            fail("Should not throw exception for valid request line: " + e.getMessage());
        }
    }
    
    @Test
    void testValidRequestLinePOST() {
        try {
            RequestLine line = RequestLine.parse("POST /items HTTP/1.1");
            assertEquals(HttpMethod.POST, line.getMethod());
            assertEquals("/items", line.getRequestTarget());
            assertEquals(HttpVersion.HTTP_1_1, line.getVersion());
        } catch (HttpParseException e) {
            fail("Should not throw exception for valid POST request: " + e.getMessage());
        }
    }
    
    @Test
    void testInvalidRequestLineWithTab() {
        HttpParseException exception = assertThrows(HttpParseException.class, () -> {
            RequestLine.parse("GET\t/ HTTP/1.1");
        });
        assertEquals(400, exception.getHttpStatus());
    }
    
    @Test
    void testUnsupportedHttpVersion() {
        HttpParseException exception = assertThrows(HttpParseException.class, () -> {
            RequestLine.parse("GET / HTTP/1.2");
        });
        assertEquals(505, exception.getHttpStatus());
    }
    
    @Test
    void testInvalidHttpMethod() {
        HttpParseException exception = assertThrows(HttpParseException.class, () -> {
            RequestLine.parse("INVALID / HTTP/1.1");
        });
        assertEquals(405, exception.getHttpStatus());
    }
    
    @Test
    void testDoubleSpaceInRequestLine() {
        HttpParseException exception = assertThrows(HttpParseException.class, () -> {
            RequestLine.parse("GET  / HTTP/1.1");
        });
        assertEquals(400, exception.getHttpStatus());
    }
}