import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import com.httpserver.core.HttpHeaders;
import com.httpserver.parser.HttpParseException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class HttpHeadersTest {
    
    @Test
    void testSingleHeaderParsing() {
        try {
            List<String> headerLines = Collections.singletonList("Host: example.com");
            HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
            
            assertEquals("example.com", headers.getFirst("Host"));
            assertEquals("example.com", headers.getFirst("host")); // case insensitive
            assertTrue(headers.contains("Host"));
            assertEquals(1, headers.size());
        } catch (HttpParseException e) {
            fail("Should not throw exception for valid single header: " + e.getMessage());
        }
    }
    
    @Test
    void testMultipleHeadersParsing() {
        try {
            List<String> headerLines = Arrays.asList(
                "Host: example.com",
                "Content-Type: text/plain"
            );
            HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
            
            assertEquals("example.com", headers.getFirst("Host"));
            assertEquals("text/plain", headers.getFirst("Content-Type"));
            assertEquals(2, headers.size());
        } catch (HttpParseException e) {
            fail("Should not throw exception for valid multiple headers: " + e.getMessage());
        }
    }
    
    @Test
    void testCustomHeaderParsing() {
        try {
            List<String> headerLines = Arrays.asList(
                "X-Custom: custom-value",
                "Host: example.com"
            );
            HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
            
            assertEquals("custom-value", headers.getFirst("X-Custom"));
            assertEquals("example.com", headers.getFirst("Host"));
            assertEquals(2, headers.size());
        } catch (HttpParseException e) {
            fail("Should not throw exception for custom headers: " + e.getMessage());
        }
    }
    
    @Test
    void testContentTypeHeaderParsing() {
        try {
            List<String> headerLines = Arrays.asList(
                "Content-Type: application/json",
                "Host: example.com"
            );
            HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
            
            assertEquals("application/json", headers.getFirst("Content-Type"));
            assertEquals("example.com", headers.getFirst("Host"));
            assertEquals(2, headers.size());
        } catch (HttpParseException e) {
            fail("Should not throw exception for Content-Type header: " + e.getMessage());
        }
    }
    
    @Test
    void testMissingHostHeader() {
        HttpParseException exception = assertThrows(HttpParseException.class, () -> {
            List<String> headerLines = Collections.singletonList("Content-Type: text/plain");
            HttpHeaders.parseAndValidate(headerLines);
        });
        assertEquals(400, exception.getHttpStatus());
        assertTrue(exception.getMessage().contains("Host"));
    }
    
    @Test
    void testDuplicateHostHeaders() {
        HttpParseException exception = assertThrows(HttpParseException.class, () -> {
            List<String> headerLines = Arrays.asList(
                "Host: example.com",
                "Host: another.com"
            );
            HttpHeaders.parseAndValidate(headerLines);
        });
        assertEquals(400, exception.getHttpStatus());
        assertTrue(exception.getMessage().contains("Multiple Host"));
    }
    
    @Test
    void testHeaderNameWithLeadingWhitespace() {
        HttpParseException exception = assertThrows(HttpParseException.class, () -> {
            List<String> headerLines = Collections.singletonList(" Host: example.com");
            HttpHeaders.parse(headerLines);
        });
        assertEquals(400, exception.getHttpStatus());
        assertTrue(exception.getMessage().contains("Obsolete line folding") || 
                   exception.getMessage().contains("whitespace"));
    }
    
    @Test
    void testHeaderWithoutColon() {
        HttpParseException exception = assertThrows(HttpParseException.class, () -> {
            List<String> headerLines = Collections.singletonList("Host example.com");
            HttpHeaders.parse(headerLines);
        });
        assertEquals(400, exception.getHttpStatus());
        assertTrue(exception.getMessage().contains("colon"));
    }
}