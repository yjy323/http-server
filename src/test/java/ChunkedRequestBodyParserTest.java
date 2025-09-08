import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import static org.junit.jupiter.api.Assertions.*;

import com.httpserver.core.HttpHeaders;
import com.httpserver.parser.service.ChunkedRequestBodyParser;
import com.httpserver.parser.service.RequestBodyParser;
import com.httpserver.parser.HttpParseException;
import java.util.Arrays;
import java.util.List;

public class ChunkedRequestBodyParserTest {
    
    private ChunkedRequestBodyParser parser;
    
    @BeforeEach
    void setUp() {
        parser = new ChunkedRequestBodyParser();
    }
    
    @Test
    void testSingleChunk() throws HttpParseException {
        StringBuilder buffer = new StringBuilder("5\r\nHello\r\n0\r\n");
        List<String> headerLines = Arrays.asList("Host: example.com", "Transfer-Encoding: chunked");
        HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
        
        // 첫 번째 청크 파싱
        RequestBodyParser.RequestBodyParseResult result = parser.parseBody("5\r\nHello\r\n0\r\n", buffer, headers);
        
        assertTrue(result.needsTrailer());
        assertEquals("", buffer.toString()); // 종료 청크까지 처리됨
    }
    
    @Test
    void testMultipleChunks() throws HttpParseException {
        StringBuilder buffer = new StringBuilder("7\r\nMozilla\r\n9\r\nDeveloper\r\n7\r\nNetwork\r\n0\r\n");
        List<String> headerLines = Arrays.asList("Host: example.com", "Transfer-Encoding: chunked");
        HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
        
        RequestBodyParser.RequestBodyParseResult result = parser.parseBody("7\r\nMozilla\r\n9\r\nDeveloper\r\n7\r\nNetwork\r\n0\r\n", buffer, headers);
        
        assertTrue(result.needsTrailer());
        assertEquals("", buffer.toString());
    }
    
    @Test
    void testChunkWithExtensions() throws HttpParseException {
        StringBuilder buffer = new StringBuilder("5;charset=utf-8\r\nHello\r\n0\r\n");
        List<String> headerLines = Arrays.asList("Host: example.com", "Transfer-Encoding: chunked");
        HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
        
        RequestBodyParser.RequestBodyParseResult result = parser.parseBody("5;charset=utf-8\r\nHello\r\n0\r\n", buffer, headers);
        
        assertTrue(result.needsTrailer());
        assertEquals("", buffer.toString());
    }
    
    @Test
    void testIncompleteChunkSize() throws HttpParseException {
        StringBuilder buffer = new StringBuilder("5");
        List<String> headerLines = Arrays.asList("Host: example.com", "Transfer-Encoding: chunked");
        HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
        
        RequestBodyParser.RequestBodyParseResult result = parser.parseBody("5", buffer, headers);
        
        assertTrue(result.isIncomplete());
    }
    
    @Test
    void testIncompleteChunkData() throws HttpParseException {
        StringBuilder buffer = new StringBuilder("A\r\nHello"); // 10바이트 중 5바이트만
        List<String> headerLines = Arrays.asList("Host: example.com", "Transfer-Encoding: chunked");
        HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
        
        RequestBodyParser.RequestBodyParseResult result = parser.parseBody("A\r\nHello", buffer, headers);
        
        assertTrue(result.isIncomplete());
    }
    
    @Test
    void testInvalidChunkSize() throws HttpParseException {
        StringBuilder buffer = new StringBuilder("INVALID\r\nHello\r\n");
        List<String> headerLines = Arrays.asList("Host: example.com", "Transfer-Encoding: chunked");
        HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
        
        assertThrows(HttpParseException.class, () -> {
            parser.parseBody("INVALID\r\nHello\r\n", buffer, headers);
        });
    }
    
    @Test
    void testMissingCRLFAfterChunk() throws HttpParseException {
        StringBuilder buffer = new StringBuilder("5\r\nHelloX0\r\n"); // \r\n 대신 X
        List<String> headerLines = Arrays.asList("Host: example.com", "Transfer-Encoding: chunked");
        HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
        
        assertThrows(HttpParseException.class, () -> {
            parser.parseBody("5\r\nHelloX0\r\n", buffer, headers);
        });
    }
    
    @Test
    void testEmptyTrailer() throws HttpParseException {
        // 먼저 청크 파싱으로 트레일러 상태까지 진행
        StringBuilder buffer = new StringBuilder("4\r\ntest\r\n0\r\n\r\n");
        List<String> headerLines = Arrays.asList("Host: example.com", "Transfer-Encoding: chunked");
        HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
        
        parser.parseBody("4\r\ntest\r\n0\r\n", buffer, headers);
        
        // 이제 빈 트레일러 파싱
        RequestBodyParser.RequestBodyParseResult result = parser.parseTrailer("\r\n", buffer);
        
        assertTrue(result.isComplete());
        assertEquals("test", new String(result.getBodyData()));
        // 빈 트레일러인 경우 trailerLines는 빈 리스트
        assertTrue(result.getTrailerLines() == null || result.getTrailerLines().isEmpty());
    }
    
    @Test
    void testTrailerWithHeaders() throws HttpParseException {
        // 먼저 청크 파싱
        StringBuilder buffer = new StringBuilder("4\r\ndata\r\n0\r\nExpires: Wed, 21 Oct 2015 07:28:00 GMT\r\n\r\n");
        List<String> headerLines = Arrays.asList("Host: example.com", "Transfer-Encoding: chunked");
        HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
        
        parser.parseBody("4\r\ndata\r\n0\r\n", buffer, headers);
        
        // 트레일러 파싱
        RequestBodyParser.RequestBodyParseResult result = parser.parseTrailer("Expires: Wed, 21 Oct 2015 07:28:00 GMT\r\n\r\n", buffer);
        
        assertTrue(result.isComplete());
        assertEquals("data", new String(result.getBodyData()));
        assertNotNull(result.getTrailerLines());
        assertEquals(1, result.getTrailerLines().size());
        assertEquals("Expires: Wed, 21 Oct 2015 07:28:00 GMT", result.getTrailerLines().get(0));
    }
    
    @Test
    void testIncompleteTrailer() throws HttpParseException {
        // 먼저 청크 파싱
        StringBuilder buffer = new StringBuilder("4\r\ntest\r\n0\r\nExpires: Wed");
        parser.parseBody("4\r\ntest\r\n0\r\n", buffer, null);
        
        RequestBodyParser.RequestBodyParseResult result = parser.parseTrailer("Expires: Wed", buffer);
        
        assertTrue(result.isIncomplete());
    }
    
    @Test
    void testResetParser() throws HttpParseException {
        StringBuilder buffer = new StringBuilder("5\r\nHello\r\n0\r\n");
        List<String> headerLines = Arrays.asList("Host: example.com", "Transfer-Encoding: chunked");
        HttpHeaders headers = HttpHeaders.parseAndValidate(headerLines);
        
        parser.parseBody("5\r\nHello\r\n0\r\n", buffer, headers);
        parser.reset();
        
        // 리셋 후 새로운 요청 파싱
        buffer = new StringBuilder("3\r\nfoo\r\n0\r\n");
        RequestBodyParser.RequestBodyParseResult result = parser.parseBody("3\r\nfoo\r\n0\r\n", buffer, headers);
        
        assertTrue(result.needsTrailer());
    }
}