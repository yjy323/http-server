package com.httpserver.server;

import com.httpserver.core.HttpHeaders;
import com.httpserver.core.HttpRequest;
import com.httpserver.core.HttpResponse;
import com.httpserver.core.HttpStatus;
import com.httpserver.parser.HttpParseException;
import com.httpserver.parser.HttpRequestParser;
import com.httpserver.parser.model.ParseResult;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class NioHttpServer {

    private static final int PORT = 8080;
    
    // 각 연결별로 파서 인스턴스를 관리
    private final ConcurrentHashMap<SocketChannel, HttpRequestParser> parsers = new ConcurrentHashMap<>();
    private final StaticFileHandler fileHandler;

    public NioHttpServer() {
        this.fileHandler = new StaticFileHandler("src/main/resources");
    }
    
    public NioHttpServer(String documentRoot) {
        this.fileHandler = new StaticFileHandler(documentRoot);
    }
    
    public static void main(String[] args) {
        try {
            new NioHttpServer().start();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public void start() throws IOException {
        Selector selector = Selector.open();
        ServerSocketChannel serverSocketChannel = ServerSocketChannel.open();
        serverSocketChannel.bind(new InetSocketAddress(PORT));
        serverSocketChannel.configureBlocking(false);
        serverSocketChannel.register(selector, SelectionKey.OP_ACCEPT);

        System.out.println("Server started on port: " + PORT);

        while (true) {
            selector.select();
            Set<SelectionKey> selectedKeys = selector.selectedKeys();
            Iterator<SelectionKey> keyIterator = selectedKeys.iterator();

            while (keyIterator.hasNext()) {
                SelectionKey key = keyIterator.next();

                if (key.isAcceptable()) {
                    acceptConnection(selector, serverSocketChannel);
                } else if (key.isReadable()) {
                    readRequest(key);
                }
                keyIterator.remove();
            }
        }
    }

    private void acceptConnection(Selector selector, ServerSocketChannel serverSocketChannel) throws IOException {
        SocketChannel socketChannel = serverSocketChannel.accept();
        socketChannel.configureBlocking(false);
        socketChannel.register(selector, SelectionKey.OP_READ);
        
        // 새 연결에 대한 파서 인스턴스 생성
        parsers.put(socketChannel, new HttpRequestParser());
        // INFO 레벨 유지 - 연결 수락은 중요한 정보
        System.out.println("Connection accepted: " + socketChannel.getRemoteAddress());
    }

    private void readRequest(SelectionKey key) throws IOException {
        SocketChannel socketChannel = (SocketChannel) key.channel();
        HttpRequestParser parser = parsers.get(socketChannel);
        
        if (parser == null) {
            // 파서가 없는 경우 연결 종료
            closeConnection(socketChannel);
            return;
        }
        
        ByteBuffer buffer = ByteBuffer.allocate(8192);  // 버퍼 크기 증가
        int bytesRead;
        
        try {
            bytesRead = socketChannel.read(buffer);
        } catch (java.net.SocketException e) {
            // Connection reset은 정상적인 네트워크 현상 - 조용히 연결 종료
            closeConnection(socketChannel);
            return;
        }

        if (bytesRead == -1) {
            // 클라이언트가 연결을 종료
            closeConnection(socketChannel);
            return;
        }

        if (bytesRead == 0) {
            // 읽을 데이터가 없음
            return;
        }

        buffer.flip();
        ParseResult result = parser.parse(buffer);
        
        HttpResponse httpResponse;
        switch (result.getStatus()) {
            case COMPLETE:
                HttpRequest request = result.getRequest();
                System.out.println("Parsed HTTP Request:");
                System.out.println("Method: " + request.getMethod());
                System.out.println("Path: " + request.getPath());
                System.out.println("Version: " + request.getVersion());
                System.out.println("Headers: " + request.getHeaders());
                
                // 바디 정보 출력 (Content-Length 및 Transfer-Encoding chunked 검증용)
                if (request.hasBody()) {
                    System.out.println("Body Length: " + request.getBody().length + " bytes");
                    String bodyStr = request.getBodyAsString();
                    if (bodyStr.length() <= 100) {
                        System.out.println("Body Content: \"" + bodyStr + "\"");
                    } else {
                        System.out.println("Body Content (first 100 chars): \"" + bodyStr.substring(0, 100) + "...\"");
                    }
                    
                    // Transfer-Encoding 확인
                    String transferEncoding = request.getHeader("Transfer-Encoding");
                    if (transferEncoding != null) {
                        System.out.println("Transfer-Encoding: " + transferEncoding + " (chunked parsing used)");
                    } else if (request.getHeader("Content-Length") != null) {
                        System.out.println("Content-Length: " + request.getHeader("Content-Length") + " (Content-Length parsing used)");
                    }
                } else {
                    System.out.println("Body: (empty)");
                }
                
                // 정적 파일 핸들러를 사용하여 요청 처리
                httpResponse = fileHandler.handleRequest(request);
                
                // HTTP/1.1 연결 관리 추가 - Builder로 새 응답 생성
                httpResponse = addConnectionHeaders(httpResponse, request);
                break;
                
            case INCOMPLETE:
                // 더 많은 데이터 필요 - 연결 유지하고 대기
                return;
                
            case ERROR:
                HttpParseException error = result.getError();
                httpResponse = createErrorResponse(error);
                System.out.println("Parse error: " + error.getMessage());
                break;
                
            default:
                httpResponse = createErrorResponse(new HttpParseException("Unknown parse status", 500));
                break;
        }
        
        // 응답 전송
        byte[] responseBytes = httpResponse.toBytes();
        ByteBuffer responseBuffer = ByteBuffer.wrap(responseBytes);
        socketChannel.write(responseBuffer);
        
        System.out.println("Response sent: " + httpResponse.getStatus());
        
        // HTTP/1.1 연결 관리에 따른 연결 유지/종료 결정
        boolean shouldKeepAlive = shouldKeepConnection(httpResponse, result.getRequest());
        if (shouldKeepAlive) {
            // 파서 리셋하여 다음 요청 준비
            if (parser != null) {
                parser.reset();
            }
            System.out.println("Connection kept alive for next request");
        } else {
            closeConnection(socketChannel);
        }
    }
    
    private void closeConnection(SocketChannel socketChannel) throws IOException {
        try {
            String remoteAddress = socketChannel.getRemoteAddress() != null ? 
                socketChannel.getRemoteAddress().toString() : "unknown";
            parsers.remove(socketChannel);
            socketChannel.close();
            // DEBUG 레벨로 변경 - 부하 테스트 시 너무 많은 로그 방지
            // System.out.println("Connection closed: " + remoteAddress);
        } catch (Exception e) {
            // 연결 종료 중 예외 발생해도 무시 - 이미 끊어진 연결일 수 있음
            parsers.remove(socketChannel);
            try {
                socketChannel.close();
            } catch (Exception ignored) {}
        }
    }
    
    private HttpResponse addConnectionHeaders(HttpResponse response, HttpRequest request) {
        String connection = request.getHeader("Connection");
        String httpVersion = request.getVersion().getVersion();
        
        // HTTP/1.1의 경우 기본은 keep-alive, HTTP/1.0의 경우 기본은 close
        boolean defaultKeepAlive = "HTTP/1.1".equals(httpVersion);
        boolean keepAlive = defaultKeepAlive;
        
        if (connection != null) {
            String connValue = connection.toLowerCase().trim();
            if (connValue.equals("close")) {
                keepAlive = false;
            } else if (connValue.equals("keep-alive")) {
                keepAlive = true;
            }
        }
        
        // Builder를 사용하여 새로운 응답 생성 (불변성 유지)
        HttpResponse.Builder builder = HttpResponse.builder()
            .status(response.getStatus());
            
        // 기존 헤더 복사 (Connection 관련 제외)
        HttpHeaders originalHeaders = response.getHeaders();
        for (String headerName : originalHeaders.getNames()) {
            if (!headerName.equalsIgnoreCase("connection") && 
                !headerName.equalsIgnoreCase("keep-alive")) {
                for (String value : originalHeaders.getAll(headerName)) {
                    builder.header(headerName, value);
                }
            }
        }
        
        // Connection 헤더 추가
        if (keepAlive) {
            builder.header("Connection", "keep-alive")
                   .header("Keep-Alive", "timeout=30, max=100");
        } else {
            builder.header("Connection", "close");
        }
        
        // Body가 있으면 복사
        if (response.hasBody()) {
            builder.body(response.getBody());
        }
        
        return builder.build();
    }
    
    private boolean shouldKeepConnection(HttpResponse response, HttpRequest request) {
        String responseConnection = response.getHeader("Connection");
        if (responseConnection != null) {
            return responseConnection.toLowerCase().contains("keep-alive");
        }
        
        // Connection 헤더가 없는 경우 HTTP 버전에 따라 결정
        String httpVersion = request != null ? request.getVersion().getVersion() : "HTTP/1.1";
        return "HTTP/1.1".equals(httpVersion);
    }
    
    private HttpResponse createErrorResponse(HttpParseException error) {
        HttpStatus status;
        try {
            status = HttpStatus.fromCode(error.getHttpStatus());
        } catch (IllegalArgumentException e) {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        
        return HttpResponse.builder()
            .status(status)
            .contentType("text/plain; charset=utf-8")
            .header("Connection", "close")  // 에러 응답은 보통 연결을 닫음
            .body(error.getMessage())
            .build();
    }
}