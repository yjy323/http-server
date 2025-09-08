import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import static org.junit.jupiter.api.Assertions.*;

import com.httpserver.core.HttpHeaders;
import com.httpserver.parser.service.ContentLengthRequestBodyParser;
import com.httpserver.parser.service.RequestBodyParser;
import com.httpserver.parser.HttpParseException;
import java.util.Arrays;
import java.util.List;

public class ContentLengthRequestBodyParserTest {
    
    private ContentLengthRequestBodyParser parser;
    
    @BeforeEach
    void setUp() {
        parser = new ContentLengthRequestBodyParser();
    }
    
    @Test
    void testNoContentLength() throws HttpParseException {
        StringBuilder buffer = new StringBuilder("some body data");
        List<String> headerLines = Arrays.asList("Host: example.com");
        HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
        
        RequestBodyParser.RequestBodyParseResult result = parser.parseBody("some body data", buffer, headers);
        
        assertTrue(result.isComplete());
        assertEquals(0, result.getBodyData().length);
    }
    
    @Test
    void testZeroContentLength() throws HttpParseException {
        StringBuilder buffer = new StringBuilder("");
        List<String> headerLines = Arrays.asList("Host: example.com", "Content-Length: 0");
        HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
        
        RequestBodyParser.RequestBodyParseResult result = parser.parseBody("", buffer, headers);
        
        assertTrue(result.isComplete());
        assertEquals(0, result.getBodyData().length);
    }
    
    @Test
    void testCompleteBody() throws HttpParseException {
        String bodyContent = "Hello, World!";
        StringBuilder buffer = new StringBuilder(bodyContent);
        List<String> headerLines = Arrays.asList("Host: example.com", "Content-Length: 13");
        HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
        
        RequestBodyParser.RequestBodyParseResult result = parser.parseBody(bodyContent, buffer, headers);
        
        assertTrue(result.isComplete());
        assertEquals(13, result.getBodyData().length);
        assertEquals("Hello, World!", new String(result.getBodyData()));
        assertEquals("", buffer.toString()); // 버퍼에서 제거됨
    }
    
    @Test
    void testIncompleteBody() throws HttpParseException {
        String bodyContent = "Hello"; // 13바이트 중 5바이트만
        StringBuilder buffer = new StringBuilder(bodyContent);
        List<String> headerLines = Arrays.asList("Host: example.com", "Content-Length: 13");
        HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
        
        RequestBodyParser.RequestBodyParseResult result = parser.parseBody(bodyContent, buffer, headers);
        
        assertTrue(result.isIncomplete());
        assertNull(result.getBodyData());
    }
    
    @Test
    void testJsonBody() throws HttpParseException {
        String jsonBody = "{\"name\":\"test\",\"value\":42}";
        StringBuilder buffer = new StringBuilder(jsonBody);
        List<String> headerLines = Arrays.asList(
            "Host: api.example.com", 
            "Content-Type: application/json",
            "Content-Length: " + jsonBody.length()
        );
        HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
        
        RequestBodyParser.RequestBodyParseResult result = parser.parseBody(jsonBody, buffer, headers);
        
        assertTrue(result.isComplete());
        assertEquals(jsonBody.length(), result.getBodyData().length);
        assertEquals(jsonBody, new String(result.getBodyData()));
        assertEquals("", buffer.toString());
    }
    
    @Test
    void testBodyWithExtraData() throws HttpParseException {
        String bodyContent = "Hello, World!";
        String extraData = "extra data that should remain";
        StringBuilder buffer = new StringBuilder(bodyContent + extraData);
        List<String> headerLines = Arrays.asList("Host: example.com", "Content-Length: 13");
        HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
        
        RequestBodyParser.RequestBodyParseResult result = parser.parseBody(bodyContent + extraData, buffer, headers);
        
        assertTrue(result.isComplete());
        assertEquals(13, result.getBodyData().length);
        assertEquals("Hello, World!", new String(result.getBodyData()));
        assertEquals(extraData, buffer.toString()); // 추가 데이터는 버퍼에 남아있음
    }
    
    @Test
    void testInvalidContentLength() throws HttpParseException {
        StringBuilder buffer = new StringBuilder("some data");
        List<String> headerLines = Arrays.asList("Host: example.com", "Content-Length: invalid");
        HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
        
        assertThrows(HttpParseException.class, () -> {
            parser.parseBody("some data", buffer, headers);
        });
    }
    
    @Test
    void testNegativeContentLength() throws HttpParseException {
        StringBuilder buffer = new StringBuilder("some data");
        List<String> headerLines = Arrays.asList("Host: example.com", "Content-Length: -5");
        HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
        
        // 음수 Content-Length는 빈 바디로 처리됨
        RequestBodyParser.RequestBodyParseResult result = parser.parseBody("some data", buffer, headers);
        
        assertTrue(result.isComplete());
        assertEquals(0, result.getBodyData().length);
    }
    
    @Test
    void testLargeBody() throws HttpParseException {
        String largeBody = "x".repeat(1000); // 1000바이트
        StringBuilder buffer = new StringBuilder(largeBody);
        List<String> headerLines = Arrays.asList("Host: example.com", "Content-Length: 1000");
        HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
        
        RequestBodyParser.RequestBodyParseResult result = parser.parseBody(largeBody, buffer, headers);
        
        assertTrue(result.isComplete());
        assertEquals(1000, result.getBodyData().length);
        assertEquals(largeBody, new String(result.getBodyData()));
        assertEquals("", buffer.toString());
    }
}