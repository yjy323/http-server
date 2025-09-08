package com.httpserver.server;

import com.httpserver.core.HttpRequest;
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
    private static final String SUCCESS_RESPONSE = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: text/plain; charset=UTF-8\r\n" +
            "Content-Length: 13\r\n" +
            "\r\n" +
            "Hello, World!";
    
    // 각 연결별로 파서 인스턴스를 관리
    private final ConcurrentHashMap<SocketChannel, HttpRequestParser> parsers = new ConcurrentHashMap<>();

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
        
        ByteBuffer buffer = ByteBuffer.allocate(1024);
        int bytesRead = socketChannel.read(buffer);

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
        
        String response;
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
                
                response = SUCCESS_RESPONSE;
                break;
                
            case INCOMPLETE:
                // 더 많은 데이터 필요 - 연결 유지하고 대기
                return;
                
            case ERROR:
                HttpParseException error = result.getError();
                response = createErrorResponse(error);
                System.out.println("Parse error: " + error.getMessage());
                break;
                
            default:
                response = createErrorResponse(new HttpParseException("Unknown parse status", 500));
                break;
        }
        
        // 응답 전송
        ByteBuffer responseBuffer = ByteBuffer.wrap(response.getBytes(StandardCharsets.UTF_8));
        socketChannel.write(responseBuffer);
        
        // 연결 종료
        closeConnection(socketChannel);
    }
    
    private void closeConnection(SocketChannel socketChannel) throws IOException {
        parsers.remove(socketChannel);
        socketChannel.close();
        System.out.println("Connection closed.");
    }
    
    private String createErrorResponse(HttpParseException error) {
        String statusLine = "HTTP/1.1 " + error.getHttpStatus() + " " + getStatusText(error.getHttpStatus()) + "\r\n";
        String body = error.getMessage();
        String response = statusLine +
                "Content-Type: text/plain; charset=UTF-8\r\n" +
                "Content-Length: " + body.getBytes(StandardCharsets.UTF_8).length + "\r\n" +
                "\r\n" +
                body;
        return response;
    }
    
    private String getStatusText(int status) {
        switch (status) {
            case 400: return "Bad Request";
            case 405: return "Method Not Allowed";
            case 500: return "Internal Server Error";
            case 505: return "HTTP Version Not Supported";
            default: return "Unknown";
        }
    }
}