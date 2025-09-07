# HTTP RFC Tester

HTTP RFC 표준 준수성을 검증하는 기능 응답률(Functional Response Rate, FRR) 테스트 프레임워크입니다.

## 개요

HTTP RFC Tester는 RFC 9110(HTTP Semantics), RFC 9112(HTTP/1.1), RFC 3986(URI)의 핵심 MUST/SHOULD 요구사항을 시나리오 기반으로 검증하여 서버의 HTTP 표준 준수율을 측정합니다.

### 주요 기능

- RFC 표준 요구사항의 체계적 검증
- 기능 응답률(FRR) 메트릭 제공
- MUST 규칙 100% 준수 검증
- 유연한 시나리오 기반 테스트
- 상세한 실패 분석 리포트

## 빠른 시작

### 1. 테스트 리소스 준비

서버에 다음 리소스를 준비하세요:

```
/static/ok.txt    # ETag, Last-Modified 헤더가 있는 파일 (크기 > 0)
/static/big.bin   # 1KB 이상의 바이너리 파일
/missing          # 존재하지 않는 경로 (404 응답용)
```

### 2. 테스트 실행

```bash
http-rfc-tester \
  --target http://127.0.0.1:8080 \
  --profile tests/profiles/http11_core.yaml \
  --concurrency 4 \
  --timeout 3s \
  --report-out tests/reports/latest.json
```

### 3. 결과 확인

```
FRR  = 98.9% (178/180)    # 기능 응답률
MUST = 100%               # MUST 규칙 준수율
Top Failures:
  - S-TE-NO-CHUNKED-REQ-001: did not close after invalid TE
  - S-304-CL-CONSISTENT-001: CL present but mismatched with 200 reference
```

## 사용법

### 명령줄 옵션

```bash
http-rfc-tester [OPTIONS]

옵션:
  --target URL              테스트 대상 서버 URL
  --profile PATH            테스트 프로파일 파일 경로
  --concurrency NUM         동시 연결 수 (기본값: 1)
  --iterations NUM          반복 횟수 (기본값: 1)
  --timeout DURATION        요청 타임아웃 (기본값: 5s)
  --report-format FORMAT    리포트 형식 (json, yaml, text)
  --report-out PATH         리포트 출력 경로
  --verbose                 상세 로그 출력
```

### 프로파일 설정

프로파일은 실행할 테스트 시나리오와 통과 기준을 정의합니다:

```yaml
# profiles/http11_core.yaml
profile: http11_core
min_pass: 99.0          # 최소 FRR (%)
must_pass: 100.0        # MUST 규칙 통과율 (%)
includes:
  - S-GET-OK-001
  - S-HEAD-NOBODY-001
  - S-POST-LENGTH-001
  # ... 추가 시나리오
```

## 아키텍처

### 구조

```
tests/
  rules.yaml                # 규칙 카탈로그
  scenarios.yaml            # 시나리오
  profiles/
    http11_core.yaml        # HTTP 1.1 RFC 검증
    http11_method.yaml      # GET, HEAD, POST, DELETE 메서드 동작 검증
  reports/                  # 실행 결과물(자동 생성)
```

### 핵심 개념

**Rules (규칙)**: RFC 표준의 개별 요구사항을 정의
```yaml
- id: R-HEAD-NOBODY-001
  level: MUST
  rfc: ["RFC 9110"]
  desc: "HEAD 응답은 본문이 없어야 한다"
```

**Scenarios (시나리오)**: 규칙을 검증하는 구체적인 테스트 케이스
```yaml
- id: S-HEAD-NOBODY-001
  rules: [R-HEAD-NOBODY-001]
  stimulus:
    method: HEAD
    path: "/static/ok.txt"
  oracle:
    status: 200
    body_length: 0
```

**Profiles (프로파일)**: 실행할 시나리오 집합과 통과 기준

### 평가 지표

- **FRR (Functional Response Rate)**: `(성공 시나리오 수 ÷ 실행된 시나리오 수) × 100`
- **MUST Pass Rate**: MUST 레벨 규칙의 통과율
- **전체 통과 조건**: `FRR ≥ min_pass AND MUST Pass Rate = must_pass`


## 설정 참조

### Rules 스키마

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| `id` | string | ✓ | 규칙 고유 식별자 |
| `level` | enum | ✓ | MUST 또는 SHOULD |
| `rfc` | array | ✓ | 근거 RFC 문서 목록 |
| `desc` | string | ✓ | 규칙 설명 |

### Scenarios 스키마

#### Stimulus 옵션

| 필드 | 타입 | 설명 |
|------|------|------|
| `method` | string | HTTP 메서드 |
| `path` | string | 요청 경로 |
| `headers` | object | 요청 헤더 |
| `body_raw` | string | 원시 바디 |
| `body_chunked` | string | 청크 인코딩 바디 |
| `request_raw` | string | 완전한 원시 요청 |

#### Oracle 옵션

| 필드 | 타입 | 설명 |
|------|------|------|
| `status` | number | 기대 상태 코드 |
| `status_any` | array | 허용되는 상태 코드 목록 |
| `header_exists` | array | 필수 헤더 목록 |
| `header_absent` | array | 금지된 헤더 목록 |
| `body_length` | number | 기대 바디 길이 |
| `connection_must_close` | boolean | 연결 종료 여부 |

### 네이밍 규칙

- **규칙 ID**: `R-<도메인>-<키워드>-<번호>` (예: `R-HEADER-CONTENT-LENGTH-001`)
- **시나리오 ID**: `S-<영역>-<기능>-<번호>` (예: `S-GET-RANGE-REQUEST-001`)


## 참고 자료

- [RFC 9110 - HTTP Semantics](https://www.rfc-editor.org/rfc/rfc9110.html)
- [RFC 9112 - HTTP/1.1](https://www.rfc-editor.org/rfc/rfc9112.html)
- [RFC 3986 - URI Generic Syntax](https://www.rfc-editor.org/rfc/rfc3986.html)