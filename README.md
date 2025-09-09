# NIO HTTP Server

고성능 Java NIO 기반 HTTP/1.1 서버 구현체

## 🚀 주요 특징

### ⚡ 고성능 아키텍처
- **Java NIO** 기반 논블로킹 I/O
- **Selector** 기반 이벤트 드리븐 아키텍처
- **Keep-Alive** 연결 관리 지원
- **목표 성능**: 200K RPS (Nginx 대비 50% 수준)

### 📜 HTTP/1.1 RFC 완전 준수
- **RFC 9112** HTTP/1.1 메시지 구문 표준 준수
- **Transfer-Encoding chunked** 완전 지원
- **Content-Length** 기반 요청/응답 처리
- **Host 헤더** 필수 검증
- **Bare CR 검증** 등 보안 강화

### 📁 정적 파일 서빙
- **MIME 타입** 자동 감지 (40+ 확장자 지원)
- **HTTP 캐싱**: ETag, Last-Modified, 조건부 요청
- **디렉토리 리스팅**: HTML 기반 파일 브라우저
- **보안**: 디렉토리 트래버설 방지, 경로 정규화

## 🏗️ 아키텍처

```
┌─────────────────┐    ┌──────────────────┐    ┌─────────────────┐
│   NIO Selector  │───▶│ HttpRequestParser │───▶│ StaticFileHandler│
│   (Event Loop)  │    │ (State Machine)   │    │ (File Serving)   │
└─────────────────┘    └──────────────────┘    └─────────────────┘
         │                        │                        │
         ▼                        ▼                        ▼
┌─────────────────┐    ┌──────────────────┐    ┌─────────────────┐
│ Connection Pool │    │   RFC Validator  │    │  Response Builder│
│ (Keep-Alive)    │    │ (HTTP Compliance)│    │ (Immutable)     │
└─────────────────┘    └──────────────────┘    └─────────────────┘
```

## 🛠️ 빌드 및 실행

### 요구사항
- **Java 11** 이상
- **Gradle 7.0** 이상

### 빌드
```bash
./gradlew build
```

### 실행
```bash
# 컴파일 후 실행
./gradlew compileJava
java -cp build/classes/java/main com.httpserver.server.NioHttpServer

# 또는 간단히
./gradlew run
```

서버는 `http://localhost:8080`에서 실행됩니다.

## 🧪 테스트

### 단위 테스트 실행
```bash
./gradlew test
```

**테스트 커버리지**: 77개 테스트로 100% 기능 완전성 달성

### 테스트 카테고리
- **HTTP 파싱**: Request Line, Headers, Body (Content-Length, Chunked)
- **RFC 준수**: Host 헤더, Transfer-Encoding, Bare CR 검증  
- **정적 파일**: MIME type, 캐싱, 조건부 요청, 디렉토리 리스팅
- **에러 처리**: 400, 404, 405, 500 응답
- **연결 관리**: Keep-Alive, Connection 헤더

## 📊 성능 벤치마크

### 로컬 테스트
```bash
# Apache Bench
ab -n 10000 -c 100 http://localhost:8080/

# wrk (지연시간 측정)
wrk -t12 -c400 -d30s http://localhost:8080/

# 정적 파일 테스트
curl http://localhost:8080/test-dir/
```

### 예상 성능 지표
- **처리량**: 150K-250K RPS (정적 파일)
- **지연시간**: p95 < 300ms 목표
- **동시연결**: 1000+ 지원
- **메모리**: 안정적 GC, 누수 없음

## 📖 API 참조

### 지원 HTTP 메서드
- **GET**: 파일 읽기, 디렉토리 리스팅
- **HEAD**: 메타데이터만 반환

### 응답 헤더
```http
HTTP/1.1 200 OK
Content-Type: text/html; charset=utf-8
Content-Length: 1234
Last-Modified: Wed, 21 Oct 2015 07:28:00 GMT
ETag: "abc123def456"
Connection: keep-alive
Keep-Alive: timeout=30, max=100
```

### MIME 타입 지원
| 확장자 | Content-Type |
|--------|-------------|
| .html, .htm | text/html; charset=utf-8 |
| .css | text/css; charset=utf-8 |
| .js | text/javascript; charset=utf-8 |
| .json | application/json; charset=utf-8 |
| .jpg, .jpeg | image/jpeg |
| .png | image/png |
| .pdf | application/pdf |

전체 40+ 확장자 지원 ([MimeType.java](src/main/java/com/httpserver/core/MimeType.java) 참조)

## 🗂️ 프로젝트 구조

```
src/main/java/com/httpserver/
├── core/                   # 핵심 HTTP 모델
│   ├── HttpRequest.java
│   ├── HttpResponse.java
│   ├── HttpHeaders.java
│   └── MimeType.java
├── parser/                 # HTTP 파싱
│   ├── HttpRequestParser.java
│   ├── service/           # 파싱 서비스
│   └── model/             # 파싱 모델
├── server/                # 서버 구현
│   ├── NioHttpServer.java
│   └── StaticFileHandler.java
└── test/                  # 테스트 코드
    ├── core/
    ├── parser/
    └── server/
```

## 🔒 보안 기능

### 입력 검증
- **URI 정규화**: `/../` 경로 트래버설 방지
- **Bare CR 검증**: HTTP 헤더 인젝션 방지
- **Content-Length 검증**: 중복 헤더 검사
- **Host 헤더 필수**: HTTP/1.1 표준 준수

### 파일 접근 제어
- **읽기 권한 확인**: 시스템 권한 준수
- **경로 정규화**: 상대 경로 공격 차단
- **디렉토리 제한**: 설정된 문서 루트만 접근