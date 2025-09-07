import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.channels.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.ZonedDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Iterator;
import java.util.Objects;

public class NioHttpServer {

    // ====== 설정 ======
    private static final int PORT = 8080;
    private static final Charset ASCII = StandardCharsets.US_ASCII;
    private static final DateTimeFormatter RFC1123 = DateTimeFormatter.RFC_1123_DATE_TIME;

    // index.html을 시작 시 메모리에 적재(간단/빠름)
    private static byte[] INDEX_HTML;

    public static void main(String[] args) throws Exception {
        INDEX_HTML = loadResource("/static/index.html");
        if (INDEX_HTML == null) {
            System.err.println("리소스 누락: src/main/resources/static/index.html");
            System.exit(1);
        }

        try (Selector selector = Selector.open();
             ServerSocketChannel server = ServerSocketChannel.open()) {

            server.bind(new InetSocketAddress("0.0.0.0", PORT));
            server.configureBlocking(false);
            server.register(selector, SelectionKey.OP_ACCEPT);

            System.out.println("[NioHttpServer] http://127.0.0.1:" + PORT + " 에서 대기 중 ...");

            while (true) {
                selector.select(); // 블록
                Iterator<SelectionKey> it = selector.selectedKeys().iterator();
                while (it.hasNext()) {
                    SelectionKey key = it.next();
                    it.remove();

                    try {
                        if (key.isAcceptable()) {
                            accept(server, selector);
                        } else if (key.isReadable()) {
                            read(key);
                        } else if (key.isWritable()) {
                            write(key);
                        }
                    } catch (CancelledKeyException ignore) {
                        // 클라이언트 조기 종료 등
                    } catch (Throwable t) {
                        // 연결 단위 격리: 문제 있으면 소켓만 닫고 계속
                        safeClose(key);
                    }
                }
            }
        }
    }

    private static void accept(ServerSocketChannel server, Selector selector) throws IOException {
        SocketChannel ch = server.accept();
        if (ch == null) return;
        ch.configureBlocking(false);
        Conn c = new Conn(ch);
        ch.register(selector, SelectionKey.OP_READ, c);
    }

    private static void read(SelectionKey key) throws IOException {
        Conn c = (Conn) key.attachment();
        SocketChannel ch = (SocketChannel) key.channel();

        int n = ch.read(c.readBuf);
        if (n == -1) {
            safeClose(key);
            return;
        }
        // 요청 헤더 끝(빈 줄) 찾기
        int pos = c.readBuf.position();
        if (pos >= 4 && endsWithCRLFCRLF(c.readBuf, pos)) {
            // 파싱: 요청라인만 엄격히 검사, 헤더는 스킵
            c.readBuf.flip();
            String head = ASCII.decode(c.readBuf).toString();
            int lineEnd = head.indexOf("\r\n");
            if (lineEnd < 0) {
                c.prepareResponse(400, "Bad Request", "잘못된 요청 라인");
                key.interestOps(SelectionKey.OP_WRITE);
                return;
            }
            String requestLine = head.substring(0, lineEnd);
            String[] parts = requestLine.split(" ");
            if (parts.length != 3) {
                c.prepareResponse(400, "Bad Request", "형식: METHOD SP target SP HTTP/1.1");
                key.interestOps(SelectionKey.OP_WRITE);
                return;
            }
            String method = parts[0];
            String target = parts[1];
            String version = parts[2];

            if (!"HTTP/1.1".equalsIgnoreCase(version)) {
                c.prepareResponse(505, "HTTP Version Not Supported", "HTTP/1.1만 지원");
                key.interestOps(SelectionKey.OP_WRITE);
                return;
            }
            if (!"GET".equals(method)) {
                c.prepareResponse(405, "Method Not Allowed", "GET만 지원", "Allow: GET\r\n");
                key.interestOps(SelectionKey.OP_WRITE);
                return;
            }

            // 라우팅: / 또는 /index.html 만 허용 (디렉터리 탈출 방지의 가장 단순한 형태)
            if ("/".equals(target)) target = "/index.html";
            if (!"/index.html".equals(target)) {
                c.prepareResponse(404, "Not Found", "리소스를 찾을 수 없음");
                key.interestOps(SelectionKey.OP_WRITE);
                return;
            }

            // 성공: index.html
            c.prepareOk(INDEX_HTML, "text/html; charset=utf-8");
            key.interestOps(SelectionKey.OP_WRITE);
        }
    }

    private static void write(SelectionKey key) throws IOException {
        Conn c = (Conn) key.attachment();
        SocketChannel ch = (SocketChannel) key.channel();

        ch.write(c.writeBuf);
        if (!c.writeBuf.hasRemaining()) {
            // 응답 완료 → 연결 종료(MVP는 keep-alive 미지원)
            safeClose(key);
        }
    }

    private static boolean endsWithCRLFCRLF(ByteBuffer buf, int len) {
        // ...\r\n\r\n 검사
        return len >= 4
                && buf.get(len - 4) == '\r'
                && buf.get(len - 3) == '\n'
                && buf.get(len - 2) == '\r'
                && buf.get(len - 1) == '\n';
    }

    private static String nowHttpDate() {
        return RFC1123.format(ZonedDateTime.now(ZoneOffset.UTC));
    }

    private static byte[] loadResource(String path) throws IOException {
        try (InputStream in = NioHttpServer.class.getResourceAsStream(path)) {
            if (in == null) return null;
            return in.readAllBytes();
        }
    }

    // ====== 연결 상태(아주 단순) ======
    private static final class Conn {
        final SocketChannel ch;
        final ByteBuffer readBuf = ByteBuffer.allocateDirect(16 * 1024); // 헤더용
        ByteBuffer writeBuf;

        Conn(SocketChannel ch) {
            this.ch = ch;
        }

        void prepareOk(byte[] body, String contentType) {
            String headers =
                    "HTTP/1.1 200 OK\r\n" +
                            "Date: " + nowHttpDate() + "\r\n" +
                            "Content-Type: " + contentType + "\r\n" +
                            "Content-Length: " + body.length + "\r\n" +
                            "Connection: close\r\n" +
                            "Server: NioHTTP/0.1\r\n" +
                            "\r\n";
            this.writeBuf = ByteBuffer.allocate(headers.getBytes().length + body.length);
            this.writeBuf.put(headers.getBytes(ASCII)).put(body).flip();
        }

        void prepareResponse(int code, String reason, String msg) {
            prepareResponse(code, reason, msg, null);
        }

        void prepareResponse(int code, String reason, String msg, String extraHeaders) {
            byte[] body = ("<html><body><h1>" + code + " " + reason + "</h1><p>" + msg + "</p></body></html>").getBytes(ASCII);
            StringBuilder sb = new StringBuilder(256);
            sb.append("HTTP/1.1 ").append(code).append(' ').append(reason).append("\r\n");
            sb.append("Date: ").append(nowHttpDate()).append("\r\n");
            sb.append("Content-Type: text/html; charset=utf-8").append("\r\n");
            sb.append("Content-Length: ").append(body.length).append("\r\n");
            sb.append("Connection: close\r\n");
            sb.append("Server: NioHTTP/0.1\r\n");
            if (extraHeaders != null) sb.append(extraHeaders);
            sb.append("\r\n");
            byte[] head = sb.toString().getBytes(ASCII);
            this.writeBuf = ByteBuffer.allocate(head.length + body.length);
            this.writeBuf.put(head).put(body).flip();
        }
    }

    private static void safeClose(SelectionKey key) {
        try { key.cancel(); } catch (Throwable ignore) {}
        try { key.channel().close(); } catch (Throwable ignore) {}
    }
}
