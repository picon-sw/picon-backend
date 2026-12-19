# PIC:ON Backend

사진 촬영·보정 의뢰를 위한 AI 초안 작성과 규칙 기반 전문가 추천을 제공하는 백엔드입니다.

의뢰인의 취향과 사진 스타일, 활동 지역, 보정 항목을 바탕으로 전문가를 탐색하고, 참고 이미지로 AI 의뢰서 초안을 작성하며, 선택한 여러 전문가에게 한 번에 의뢰할 수 있도록 지원합니다.

[서비스](https://picon.cloud) · [프로젝트 소개](https://github.com/picon-sw) · [Frontend](https://github.com/picon-sw/picon-frontend)

## 기술 스택

| 영역 | 기술 |
| --- | --- |
| Language | Java 21 |
| Framework | Spring Boot 4.1.2, Spring MVC, Spring Security |
| Persistence | Spring Data JPA, MySQL, Redis |
| Authentication | Kakao OAuth, JWT, HttpOnly Refresh Token Cookie |
| External APIs | Anthropic Claude API, AWS S3 |
| API Documentation | Springdoc OpenAPI 3.2.0 (Swagger) |
| Build & Test | Gradle 9.8.2, JUnit Platform, H2, MySQL 통합 테스트 |
| Deployment | Docker, GitHub Actions, AWS ECR, SSM |

기술 및 버전은 [최종발표 이후 확인한 develop 커밋](https://github.com/picon-sw/picon-backend/tree/9a46150efae8210fc00202a6c0844603b476c71a)의 빌드 설정을 기준으로 합니다.

## 시스템 구성

```mermaid
flowchart LR
    FE["React / Browser"] --> N["ALB · Nginx"]
    N --> API["Spring Boot API"]
    API --> DB["MySQL"]
    API --> Redis["Redis"]
    API --> OAuth["Kakao OAuth"]
    API --> AI["Claude API"]
    API --> S3["Private S3"]
    FE <-->|"Presigned URL"| S3
```

- Spring Boot는 REST API, 인증, 도메인 정책, AI 연동을 담당합니다.
- MySQL에는 서비스 도메인 데이터를 저장하고, Redis는 인증 세션 및 AI 의뢰서 사용량 관리에 활용합니다.
- 이미지 업로드·조회는 S3 Presigned URL을 이용하여 파일 전송과 API 서버의 비즈니스 처리를 분리합니다.
- 생성형 AI는 의뢰서 초안과 리뷰 요약에 활용하며 전문가 추천은 서버의 명시적인 조건 및 정렬 정책으로 구현합니다.

전체 AWS 네트워크 및 배포 구조는 [Organization 소개](https://github.com/picon-sw)에 정리할 예정입니다.

## 프로젝트 구조

```text
src/
├── main/
│   ├── java/cloud/picon/backend/
│   │   ├── domain/
│   │   │   ├── auth/
│   │   │   ├── member/
│   │   │   ├── expert/
│   │   │   ├── favorite/
│   │   │   ├── photostyle/
│   │   │   ├── mood/
│   │   │   ├── region/
│   │   │   ├── edititem/
│   │   │   ├── request/
│   │   │   ├── proposal/
│   │   │   ├── reservation/
│   │   │   ├── review/
│   │   │   └── contest/
│   │   └── global/
│   └── resources/  # application.yaml, prompts/
└── test/
```

도메인별로 Controller, Service, Repository, Entity, DTO를 구분합니다. 여러 도메인에서 공통으로 사용하는 설정과 응답·예외 처리 등은 `global`에서 관리합니다.

## 주요 데이터 모델

```mermaid
flowchart LR
    M["Member"] --> Mood["MemberMood"]
    M --> F["Favorite"] --> E["Expert"]
    E --> Style["사진 스타일 · 활동 지역"]
    E --> Portfolio["전문 분야 · 포트폴리오"]
    M --> R["Request"]
    R --> A["의뢰 이미지 · 분위기 · 보정 항목"]
    R --> Rec["의뢰 수신 전문가"]
    R --> P["Proposal"] --> Res["Reservation"] --> Rev["Review"]
    C["Contest"] --> CE["ContestEntry"] --> V["ContestVote"]
    M --> V
```

위 그림은 주요 도메인의 논리적 관계를 단순화한 것으로, 실제 물리 ERD 또는 모든 FK·카디널리티를 나타내지는 않습니다.

- 의뢰서와 수신 전문가 정보를 분리하여 복수 전문가 의뢰를 지원합니다.
- 의뢰의 참고 이미지와 보정 대상 이미지는 이미지 행으로 관리합니다.
- 사진 스타일은 상위 분류를 참조하는 계층 구조로 관리합니다.
- 콘테스트의 회원·출품작 조합과 예약별 리뷰에 유일성 제약을 적용합니다.

Proposal, Reservation 등 후속 거래 모델이 존재하더라도, 현재 사용자용 MVP는 의뢰 등록 및 내역 확인까지입니다.

## 주요 API

경로는 공통 `/api` 접두사를 포함합니다. 아래는 사용자용 컨트롤러의 API이며 요청 필드와 상세 오류 계약은 OpenAPI 명세 및 소스코드를 기준으로 합니다.

| 기능 | Method | Endpoint |
| --- | --- | --- |
| 카카오 로그인 | POST | `/api/auth/kakao` |
| 토큰 재발급 | POST | `/api/auth/refresh` |
| 로그아웃 | POST | `/api/auth/logout` |
| 프로필 이미지 업로드 URL | POST | `/api/members/me/profile-image/upload-url` |
| 온보딩 등록 | PUT | `/api/members/me/onboarding` |
| 홈 전문가 추천 | GET | `/api/experts/recommendations` |
| 전문가 검색 | GET | `/api/experts` |
| 작품 피드 | GET | `/api/portfolio-images` |
| 전문가 상세 | GET | `/api/experts/{expertId}` |
| 사진 스타일 | GET | `/api/photo-styles` |
| 전문가 찜·취소 | POST / DELETE | `/api/experts/{expertId}/favorite` |
| 의뢰 이미지 업로드 URL | POST | `/api/requests/images/upload-urls` |
| AI 의뢰서 초안 | POST | `/api/requests/drafts` |
| 의뢰 조건 기반 전문가 추천 | GET | `/api/requests/expert-recommendations` |
| 의뢰 등록 | POST | `/api/requests` |
| 현재 콘테스트 회차 | GET | `/api/contests/current` |
| 출품작 목록 | GET | `/api/contests/{contestId}/entries` |
| 투표 등록·취소 | POST / DELETE | `/api/contest-entries/{entryId}/vote` |
| 나의 프로필 정보 | GET | `/api/members/me` |
| 관심 분야 및 분위기 변경 | PUT | `/api/members/me/preferences` |
| 나의 의뢰 내역 | GET | `/api/members/me/requests` |
| 나의 리뷰 내역 | GET | `/api/members/me/reviews` |
| 나의 찜 목록 | GET | `/api/members/me/favorites` |
| 나의 콘테스트 투표 내역 | GET | `/api/members/me/contest-votes` |
| 지역 목록 | GET | `/api/regions` |
| 전문가 작품 | GET | `/api/experts/{expertId}/images` |
| 전문가 리뷰 | GET | `/api/experts/{expertId}/reviews` |
| 예약 리뷰 등록 | POST | `/api/reservations/{reservationId}/reviews` |

예약 리뷰 등록은 서버에 구현되어 있지만 현재 프론트엔드의 실제 거래 흐름과 연결되지 않았습니다.

`SecurityConfig`는 카카오 로그인·토큰 재발급·로그아웃에 Bearer 토큰을 요구하지 않습니다. 재발급은 쿠키를 사용합니다. 헬스 체크와 오류 경로를 제외한 일반 API에는 JWT 인증이 필요합니다. Swagger는 별도의 인증 체인을 사용합니다. 홈 추천·의뢰 초안 등은 회원의 온보딩 완료와 개인정보 동의도 검사합니다.

## 핵심 도메인 설계

### 1. 참고 이미지 기반 AI 의뢰서

```mermaid
flowchart LR
    A["참고 이미지 업로드"] --> B["온보딩·이미지 검증"]
    B --> C["리사이즈"]
    C --> D["Claude API"]
    D --> E["응답 파싱 및 검증"]
    E --> F["의뢰서 초안"]
    F --> G["사용자 확인·수정"]
    G --> H["최종 의뢰 등록"]
```

AI 분석 결과를 그대로 저장하지 않고 서비스 데이터에 맞게 검증한 뒤 초안으로 전달합니다.

- 촬영 요청에서는 사진 스타일의 대·중·소분류와 분위기, 요청 사항을 검증합니다.
- 상위 분류 매칭에 실패하면 해당 단계와 하위 분류를 null로 처리해 잘못된 계층 조합을 방지합니다.
- 보정 초안은 요청 문구만 사용합니다. 촬영 초안은 사진 스타일 이름을 부모별로 조회해 ID로 바꾸고 유효한 분위기를 최대 3개까지 채웁니다.
- 분석 불가 응답과 AI 서버 오류를 구분합니다.
- AI 초안과 실제 의뢰 등록은 별도 요청으로 처리합니다.

사용자가 참고 사진을 등록하지 않더라도 AI 초안 단계를 건너뛰어 직접 의뢰할 수 있습니다. 보정 대상 사진은 보정 의뢰의 필수 입력입니다.

**코드 근거:** `RequestDraftService`, `ReferenceImageResizer`, `ClaudeRequestDraftClient`

### 2. 규칙 기반 전문가 추천

홈과 의뢰서 작성 이후의 추천을 목적에 따라 분리했습니다.

#### 홈 추천

회원이 온보딩에서 선택한 촬영·보정 관심 분야를 바탕으로 전문가를 필터링하고 기존 평점순 정렬 정책을 사용합니다. 두 분야 모두 선택한 회원은 분야 제한을 적용하지 않습니다.

회원의 분위기 선호는 현재 추천 점수에 사용하지 않습니다.

관련: [PR #128](https://github.com/picon-sw/picon-backend/pull/128) · `ExpertTasteRecommendationService`

#### 촬영 의뢰 추천

본인을 제외하고 요청 분야를 제공하는 노출 가능 전문가를 대상으로 촬영 스타일과 활동 지역의 일치도를 점수화합니다.

| 평가 조건 | 점수 |
| --- | ---: |
| 사진 스타일 중분류 일치 | 30 |
| 같은 대분류 내 다른 중분류 | 15 |
| 시·군·구 일치 | 20 |
| 시·도 일치 | 10 |

스타일과 지역 각각의 일치 수준에 대응하는 점수를 합산하며, 시·군·구 정보가 없는 시·도 단위 요청은 시·도 일치 시 20점을 적용합니다. 양수 점수인 후보를 대상으로 총점 → 평점 → 리뷰 수 → 회원 ID 순으로 내림차순 정렬합니다.

작품 피드의 스타일 필터는 별도입니다. 소분류를 선택하면 해당 ID 또는 직속 중분류가 등록된 전문가의 작품을 조회합니다.

예를 들어 촬영 의뢰에서 스타일 중분류와 시·군·구가 모두 일치하면 최대 50점입니다.

#### 보정 의뢰 추천

보정 항목 일치 개수 → 보정 포트폴리오 유무 → 평점 → 리뷰 수 → 회원 ID 순으로 내림차순 정렬합니다.

보정은 일치 항목이 0개인 후보도 정렬 대상입니다. 두 의뢰 추천은 각각 최대 20명을 조회하고 최종 의뢰의 수신자는 1~5명입니다. 의뢰 유형의 최신 포트폴리오를 전문가당 최대 3장 제공하여 사용자가 직접 비교할 수 있도록 합니다.

**코드 근거:** `ExpertRecommendationRepository`, `ExpertRecommendationReader`

추천에는 학습형 모델·임베딩 유사도를 사용하지 않으며, AI는 초안 및 요약 생성에 사용합니다.

## 기술적 문제 해결

### 1. 콘테스트 투표의 동시성 및 기간 정합성

**고려한 위험**  동시에 같은 작품에 투표하거나 회차 종료와 투표 요청이 경합할 경우 중복 데이터 또는 기간 정책 위반이 발생할 수 있습니다.

**처리 방식**

- `ContestVoteService`의 등록·취소는 한 요청의 트랜잭션에서 먼저 출품작 쓰기 잠금을 획득합니다. 기간 확인이 필요할 때 회차 읽기 잠금을 획득한 후 KST 날짜를 읽습니다. 판정 기준은 커밋 시각이 아닌 검증 시각입니다.
- 본인 출품작 투표를 거부하고 기존 투표 조회와 회원·출품작 유일 제약으로 중복 등록을 방지합니다. 취소할 투표가 이미 없으면 기간 검사 없이 종료해 반복 취소에도 같은 상태를 유지합니다.
- KST 기준 시작일과 종료일을 포함하고, 종료일 다음 날 00:00부터 신규 투표와 기존 투표 취소를 제한합니다.
- 서버 시작 시와 매일 00:00 KST에 회차 상태를 동기화하며, 스케줄러가 지연되더라도 API에서 운영 기간을 검증합니다.
- 저장된 CLOSED 회차는 자동으로 재개하지 않습니다.
- 본인 작품 여부를 `isMine`으로 제공해 화면에서 불필요한 투표 시도를 줄입니다.

**테스트 근거** `ContestVoteApiIntegrationTest`와 이를 상속하는 `MySqlContestVoteApiIntegrationTest`에서 동시 투표, 상태 전환 경합, 마감 경계, 반복 실행과 중복 방지 시나리오를 검증했습니다.

관련: [PR #110](https://github.com/picon-sw/picon-backend/pull/110) · [PR #112](https://github.com/picon-sw/picon-backend/pull/112) · [PR #116](https://github.com/picon-sw/picon-backend/pull/116)

### 2. S3 이미지 검증 병렬화와 트랜잭션 범위

**고려한 위험**  복수 이미지 의뢰 시 S3 객체를 순차적으로 확인하면 외부 I/O 대기 시간이 누적되며, 외부 호출을 DB 트랜잭션 안에서 수행하면 트랜잭션 점유 시간이 길어질 수 있습니다.

**처리 방식**

- 브라우저에서 S3로 직접 업로드하는 Presigned URL 구조를 사용합니다.
- Java 21 가상 스레드로 복수 이미지의 존재 여부를 병렬 확인합니다.
- 결과 판정은 입력 순서에 맞춰 수행하고, 객체 확인을 완료한 뒤 `RequestWriter`에서 의뢰 데이터를 저장합니다.
- 추천 조회의 이미지 URL 서명도 읽기 트랜잭션 밖에서 처리합니다.

이는 외부 I/O와 DB 쓰기를 분리하기 위한 설계입니다. 실제 운영 환경의 지연 감소율 및 대량 요청 성능은 계측하지 않았습니다.

관련: [PR #126](https://github.com/picon-sw/picon-backend/pull/126)

### 3. AI 리뷰 요약의 유의미성 및 비동기 정합성

**고려한 위험**  리뷰가 적을 때 요약은 원문을 반복하거나 일부 의견을 대표하는 것처럼 보일 수 있습니다. 또한 AI 응답 대기 중 신규 리뷰가 등록되면 오래된 요약이 현재 상태를 덮어쓸 위험이 있습니다.

**처리 방식**

- 요약 입력 정책을 통과한 리뷰가 최소 3건일 때 요약을 생성하고 최대 30건을 입력으로 사용합니다.
- 이메일·전화번호·URL 패턴 등 전송 제외 규칙을 적용합니다. 단, 모든 개인정보의 제거를 보장하는 것은 아닙니다.
- 자동 갱신을 켜면 리뷰 등록 트랜잭션 커밋 후 비동기로 요약을 갱신합니다.
- 전문가별 갱신 작업을 모으고 저장 전 잠금 아래 입력 스냅샷을 재검증합니다.
- 기존 리뷰 데이터에는 서버 준비 완료 후 요약이 비어 있고 리뷰 수가 3건 이상인 전문가를 순서대로 조회하는 백필을 제공합니다. 실제 입력도 요약 조건을 충족해야 합니다. 자동 갱신과 백필 활성화 설정이 모두 필요합니다.

```mermaid
flowchart LR
    A["리뷰 등록·커밋"] --> B["비동기 갱신"]
    B --> C["입력 검증 및 스냅샷"]
    C --> D["Claude 요약 생성"]
    D --> E{"저장 전 입력 일치?"}
    E -->|"일치"| F["요약 저장"]
    E -->|"불일치"| G["오래된 결과 저장 방지"]
```

작업 병합은 인스턴스 내부 범위에서 수행됩니다. 여러 서버에 걸친 분산 작업 제어 및 사용자를 대상으로 한 요약 품질 검증은 향후 과제입니다.

관련: [PR #114](https://github.com/picon-sw/picon-backend/pull/114) · `ReviewSummaryInputPolicy`, `ExpertReviewSummaryRefresh`, `ExpertReviewSummaryStore`

### 4. 인증 토큰 재발급의 경쟁 조건

**고려한 위험**  여러 API 요청이 동시에 만료된 Access Token을 감지하면 동일 Refresh Token을 사용한 복수 재발급 시도가 발생할 수 있습니다.

**처리 방식**

- Access Token은 프론트엔드의 메모리에 보관합니다.
- Refresh Token은 HttpOnly·Secure·SameSite=Lax 쿠키로 전달합니다. 경로는 `/api/auth`입니다. 기본 만료 설정은 Access Token 30분, Refresh Token 14일, 세션 최대 30일입니다.
- Redis GETDEL로 기존 갱신 토큰을 원자적으로 소비합니다.
- 프론트엔드는 진행 중인 재발급 Promise를 공유해 불필요한 중복 요청을 줄입니다.
- 재발급 토큰의 Redis TTL은 기본 만료 기간과 기존 세션의 남은 시간 중 짧은 값으로 정합니다.

**코드 근거:** `AuthService`, `RefreshTokenCookieProvider`, `RefreshTokenRepository`

### 5. AI 호출 한도 및 실패 처리

AI 초안의 일일 호출 한도는 여러 요청이 동시에 발생하더라도 일관되게 적용되어야 합니다.

- KST 날짜 기준으로 Redis Lua를 이용해 사용량 확인·증가·만료 설정을 한 단위로 처리합니다.
- 이미지 객체를 읽은 뒤 사용량을 확보합니다. 기본 한도는 회원별 하루 20회입니다. JPEG 변환 불가나 정상적인 분석 불가 응답은 횟수를 소비합니다. Claude 호출·응답 해석 중 런타임 예외에는 횟수 반환을 시도하며, 반환 실패 시 원래 오류를 유지합니다.
- AI 응답 오류와 정상적인 분석 불가 응답을 구분합니다.

**코드 근거:** `RedisRequestDraftQuota`, `RequestDraftService`

### 6. 회원 취향 수정 및 조회 일관성

- 회원 행에 대한 쓰기 잠금을 사용하여 동일 회원의 동시 취향 수정 요청을 직렬화합니다.
- 분위기는 차집합 기반으로 갱신해 유지되는 데이터의 불필요한 삭제와 재삽입을 방지합니다.
- `MemberPreferenceService.replace`는 관심 분야와 분위기를 한 트랜잭션에서 갱신합니다. 같은 내용의 PUT을 반복해도 취향의 최종 상태가 같고 일반 프로필은 변경하지 않습니다.
- 내 의뢰, 리뷰, 투표 등은 본인 회원 ID를 기준으로 조회하며 결정적인 동률 정렬 기준과 페이지 응답을 적용합니다.

관련: [PR #120](https://github.com/picon-sw/picon-backend/pull/120) · [PR #122](https://github.com/picon-sw/picon-backend/pull/122) · [PR #124](https://github.com/picon-sw/picon-backend/pull/124)

## 테스트 및 QA

### 자동 회귀 테스트

최종보고서에 기록된 개발 마무리 단계의 실행 결과입니다.

| 테스트 | 성공 횟수 |
| --- | ---: |
| H2 기반 테스트 | 827 |
| 기타 단위·설정 테스트 | 129 |
| 기본 테스트 합계 | 956 |
| MySQL 통합 테스트 | 504 |
| **전체 실행 횟수** | **1,460** |
| 실패·오류 | **0** |

MySQL 통합 테스트는 별도의 격리 환경에서 17개 클래스를 실행했습니다. 동일 시나리오의 H2·MySQL 반복 실행이 포함되므로 전체 실행 횟수는 서로 다른 테스트 시나리오 수가 아닙니다.

검증 범위에는 회원·온보딩, 전문가 탐색 및 찜, 의뢰, AI 연동 정책, 리뷰, 콘테스트, 마이페이지와 공통 저장소 처리 등이 포함됩니다.

이 수치는 보고서 검증 시점의 결과이며 최신 홈 추천 추가 커밋까지 전체 테스트를 다시 실행한 결과는 아닙니다. 실제 S3, 외부 AI API, 운영 부하 등 환경 의존적인 검증은 별도로 구분했습니다.

### API 계약과 배포 검증

- 프론트엔드 연동 코드를 백엔드 요청·응답 계약과 비교했습니다.
- 실제 배포 환경에서 사용자 흐름을 따라 API 및 화면을 점검했습니다.
- 신규 기능, 발견한 결함, 수정 후 재검증 및 미검증 조건을 구분해 관리했습니다.
- [최종발표 이후 분석 기준 커밋의 GitHub Actions 배포 실행](https://github.com/picon-sw/picon-backend/actions/runs/49824323484)

## 로컬 실행 및 검증

### 준비 사항

JDK 21과 저장소의 Gradle Wrapper 9.8.2를 사용합니다. 별도 Gradle 설치는 필요하지 않습니다. 설정 기준은 [application.yaml](src/main/resources/application.yaml), `JwtConfig`, `SecurityConfig`, `S3Config`입니다.

1. 로컬 전용 MySQL 스키마와 전용 계정을 준비합니다. Hibernate의 `ddl-auto=update`가 연결한 스키마를 변경할 수 있습니다. 분류와 전문가 데이터는 별도로 준비해야 합니다.
2. 로컬 Redis는 GETDEL과 Lua를 지원해야 합니다. 기본 주소는 localhost:6379입니다.
3. 아래 예시의 꺾쇠 부분은 개인 개발 환경의 값으로 바꾸고 해당 셸에서만 사용합니다. JWT 서명 키는 Base64 디코딩 후 32바이트 이상이어야 합니다. Kakao 앱의 허용 콜백과 서버 설정을 맞춥니다.

```powershell
$env:DB_URL = "jdbc:mysql://localhost:3306/picon_local"
$env:DB_USERNAME = "<로컬 전용 계정>"
$env:DB_PASSWORD = "<로컬 전용 비밀번호>"
$env:JWT_SECRET = "<개발용 무작위 키의 Base64 인코딩>"
$env:KAKAO_CLIENT_ID = "<개발 앱 공개 ID>"
$env:KAKAO_CLIENT_SECRET = "<개발 앱 서버 전용 Secret>"
$env:KAKAO_REDIRECT_URIS = "http://localhost:5173/oauth/kakao/callback"
```

위 일곱 항목은 기본값 없는 설정입니다. 아래는 사용하는 기능에 따라 추가합니다.

| 환경 변수 | 용도와 기본 동작 |
| --- | --- |
| `REDIS_HOST`, `REDIS_PORT`, `JPA_SHOW_SQL` | Redis 연결 대상과 SQL 출력 여부. SQL 출력 기본값은 false |
| `S3_BUCKET`, `AWS_REGION` | 실제 S3 사용 시 버킷·리전과 AWS SDK가 읽을 수 있는 개발용 권한 필요 |
| `SWAGGER_ENABLED`, `SWAGGER_USERNAME`, `SWAGGER_PASSWORD` | 기본 비활성. true이면 두 인증값이 모두 필요하며 HTTP Basic 적용 |
| `ANTHROPIC_API_KEY` | Claude 실제 호출에 필요. 로컬 가짜 이미지 설정과 별개 |
| `CLAUDE_REQUEST_DRAFT_PROMPT`, `CLAUDE_REVIEW_SUMMARY_PROMPT` | 기본 classpath의 prompts/request-draft.txt, prompts/review-summary.txt 재정의 |
| `CLAUDE_REQUEST_DRAFT_DAILY_LIMIT` | 초안의 회원별 일일 한도 |
| `CLAUDE_REVIEW_SUMMARY_REFRESH_ENABLED`, `CLAUDE_REVIEW_SUMMARY_BACKFILL_ENABLED` | 둘 다 기본 false. 자동 갱신은 첫 설정, 백필은 두 설정 모두 필요 |

### 로컬 가짜 이미지 URL

`local` 프로필에서는 개발용 가짜 이미지 URL을 사용할 수 있습니다. 다음 두 설정이 모두 필요합니다.

```powershell
$env:SPRING_PROFILES_ACTIVE = "local"
$env:S3_FAKE_IMAGE_URL = "true"
./gradlew.bat bootRun
```

가짜 모드는 `local` 프로필만 단독으로 활성화한 경우에만 사용할 수 있습니다.
가짜 모드를 요청했을 때 활성 프로필이 없거나, 다른 프로필을 사용하거나, `local`과 다른 프로필을 함께 활성화하면 애플리케이션 시작이 실패합니다.
설정값이 없거나 false이면 `local` 프로필에서도 실제 S3 Provider를 사용합니다.
실제 S3 처리에 오류가 발생해도 가짜 URL로 자동 전환하지 않습니다.

가짜 모드에서는 S3 presigner를 생성하지 않으며 AWS 자격 증명, 버킷, 리전이 필요하지 않습니다.
`https://local.invalid/` URL은 개발용 가짜 주소이므로 실제 이미지를 다운로드할 수 없습니다.
기존 DB, JWT, Kakao 설정은 여전히 필요합니다.
`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `KAKAO_CLIENT_ID`,
`KAKAO_CLIENT_SECRET`, `KAKAO_REDIRECT_URIS`.
Redis 기본 설정은 그대로 유지됩니다. 로컬 리소스를 사용하고 운영 환경의 자격 증명은 사용하지 마세요.

배포 설정에서는 `S3_FAKE_IMAGE_URL=false`를 유지하고 `local` 프로필을 활성화하지 않아야 합니다.
운영 환경이 잘못된 설정으로 자신을 로컬 환경으로 지정한 경우, 애플리케이션만으로는 실제 운영 환경임을 판별할 수 없습니다.

`LocalFakeObjectReader`에서 존재 확인은 true지만 실제 바이트 읽기는 빈 결과입니다. 실제 PUT·다운로드나 사진 기반 AI 분석은 재현할 수 없습니다. 외부 호출 없이 정책을 검토할 때는 `RequestDraftIntegrationTest`, `ClaudeReviewSummaryClientTest` 등 테스트 대역을 사용하는 코드를 참고하세요.

### 실행 및 문서 확인

기본 포트는 8080입니다. Swagger를 활성화한 경우 [Swagger UI](http://localhost:8080/api/swagger-ui.html)와 [OpenAPI JSON](http://localhost:8080/api/v3/api-docs)을 로컬에서 열 수 있습니다.

| 작업 | macOS / Linux | Windows PowerShell |
| --- | --- | --- |
| 기본 테스트 | `./gradlew test` | `.\gradlew.bat test` |
| 빌드 | `./gradlew build` | `.\gradlew.bat build` |
| 애플리케이션 실행 | `./gradlew bootRun` | `.\gradlew.bat bootRun` |

### 조건부 테스트

기본 테스트는 아래 선택 변수를 설정하지 않은 별도 셸에서 실행합니다. `application-test.yaml`은 H2 메모리 DB의 MySQL 호환 모드와 create-drop을 사용합니다. 단위·설정 테스트도 포함합니다.

**격리 MySQL**  각 테스트가 요구하는 전용 계정과 빈 스키마를 가진 폐기 가능한 로컬 인스턴스를 준비합니다. 테스트가 DDL을 실행하므로 일반 개발 DB와 공유하지 않습니다. 클래스별 연결 검증에 맞는 포트·서버 식별자·암호를 사용합니다.

| 선택 방법 | 대상 및 추가 변수 |
| --- | --- |
| `PICON_TEST_MYSQL_SUITE` 값 하나 선택 | `contest`, `contest-entries`, `contest-vote`, `current-contest`, `my-contest-votes`, `mypage`, `preferences`, `my-reviews`는 `PICON_TEST_MYSQL_PORT`, `PICON_TEST_MYSQL_PASSWORD`, `PICON_TEST_MYSQL_SERVER_UUID` 필요 |
| 같은 선택 변수에 `requests` 지정 | 위 포트·암호와 `PICON_TEST_MYSQL_HOSTNAME` 사용. 호스트명은 `picon-issue93-[a-z0-9]+` 형식 |
| 별도 포트로 활성화 | 작품·전문가·스타일은 각각 `PICON_ISSUE61_MYSQL`, `PICON_ISSUE65_MYSQL`, `PICON_ISSUE87_MYSQL`에 `_PORT`, `_PASSWORD`를 붙여 설정 |
| 별도 포트와 호스트명 | 찜·내 찜·리뷰 계열은 각각 `PICON_FAVORITE_MYSQL`, `PICON_MY_FAVORITES_MYSQL`, `PICON_REVIEW_MYSQL`에 `_PORT`, `_PASSWORD`, `_HOSTNAME`을 붙여 설정 |

예를 들어 `MySqlContestVoteApiIntegrationTest`는 MySQL 8.4.x의 빈 `picon_contest109_test` 스키마, 전용 계정 `contest_test`와 실제 서버 UUID를 검사합니다. 루프백 포트는 1024~65535 중 3306·3307·33060을 제외합니다. 아래 예시는 해당 클래스만 선택합니다.

```powershell
$env:PICON_TEST_MYSQL_SUITE = "contest-vote"
$env:PICON_TEST_MYSQL_PORT = "13306"
$env:PICON_TEST_MYSQL_SERVER_UUID = "<격리 인스턴스 UUID>"
$env:PICON_TEST_MYSQL_PASSWORD = "<테스트 전용 암호>"
.\gradlew.bat test --tests "*MySqlContestVoteApiIntegrationTest" --rerun-tasks
```

**Claude Live**  `ClaudeReviewSummaryLiveTest`는 `PICON_CLAUDE_LIVE_TEST=true`, 비어 있지 않은 `ANTHROPIC_API_KEY`와 `CLAUDE_REVIEW_SUMMARY_PROMPT`가 필요합니다. 이 테스트의 프롬프트는 읽을 수 있는 로컬 파일의 절대 `file:` URI여야 합니다. 실제 외부 요청과 비용이 발생하므로 별도 승인을 받은 환경에서만 `./gradlew test --tests "*ClaudeReviewSummaryLiveTest" --rerun-tasks`로 선택합니다.

## CI/CD

```mermaid
flowchart LR
    A["develop push / 수동 실행"] --> T["Gradle 테스트"]
    T --> B["AWS OIDC 인증"]
    B --> C["Docker 이미지 빌드 · ECR 게시"]
    C --> D["SSM 서버 배포"]
    D --> E["SSM 명령 결과 확인"]
```

GitHub Actions에서 Gradle 테스트 후 AWS OIDC 임시 권한을 받고 Docker 이미지를 빌드해 ECR에 게시합니다. AWS Systems Manager(SSM)를 통해 서버의 API 컨테이너를 교체합니다.

배포 설정은 장기 AWS 접근 키를 저장소에 보관하지 않는 구조로 운영하며, 보고서 기준 실제 비밀값은 Parameter Store 및 IAM Role로 관리합니다.

develop push에서 Markdown만 변경하면 배포가 제외됩니다. 이미지 등의 새 리소스를 애플리케이션 저장소에 추가하면 배포를 유발할 수 있어 소개용 자산은 Organization 저장소에서 관리할 예정입니다.

## 현재 한계 및 개선 방향

| 영역 | 향후 과제 |
| --- | --- |
| 거래 | 제안·예약·결제·정산 및 전문가 관리 화면의 실제 사용자 흐름 연동 |
| 추천 | 전문가 분위기 정보 및 이미지 수준 태그·유사도 활용 |
| AI | 분산 작업 제어, 출력 품질 검증과 평가 기준 고도화 |
| 이미지 | CDN 기반 전송 구조 및 이미지 크기 최적화 |
| 성능·정합성 | 대량 데이터 실행 계획, 잠금 경합 및 운영 부하 측정 |
| 인프라 | 애플리케이션 및 DB 가용성 확대 |

## 협업

### 기존 팀 규칙과 배포 동작

아래는 기존 README의 팀 규칙입니다. 팀 문서에서 main은 시연·배포용으로 정의하지만 현재 자동 배포는 develop push를 기준으로 합니다. develop 병합 규칙의 ‘feat에서 PR’ 문구와 작업 유형 목록의 docs·fix 등 적용 범위는 팀 확인 후 변경합니다.

기능·버그 이슈는 [.github/ISSUE_TEMPLATE](.github/ISSUE_TEMPLATE)의 해당 양식을 사용합니다. [PR 템플릿](.github/pull_request_template.md)에는 관련 이슈, 작업 내용, 확인 방법과 빌드·실행 및 민감정보 점검, 리뷰어 전달 사항이 있습니다.

### 1. 브랜치 전략

| 브랜치 | 역할 | 규칙 |
| --- | --- | --- |
| main | 시연·배포용 | 직접 push 금지, develop에서 PR로만 병합 |
| develop | 개발 통합 | 직접 push 금지, feat에서 PR로만 병합 |
| type/이슈번호-내용 | 기능·작업 단위 | develop에서 만들어 작업 후 develop으로 PR |

- type/이슈번호-내용
    - type: feat, fix, refactor, docs, chore
    - 이름 규칙: 영문 소문자와 하이픈, 이슈 번호 포함
        - 예시
            - feat/12-request-create-api
            - fix/21-list-paging
- main 브랜치 보호 규칙
    - 삭제 제한
    - 병합 전 PR 필수
        - 1명 이상의 승인 필요
    - 강제 Push 차단
        - git push --force 명령어를 통한 강제 Push를 차단

### 2. Issue 제목, PR 제목, 커밋 메시지 형식

| type | 용도 |
| --- | --- |
| feat | 새 기능 |
| fix | 버그 수정 |
| refactor | 동작 변화 없는 코드 정리 |
| docs | 문서 수정 |
| chore | 설정, 의존성, 빌드, 배포 설정. |

- **예시**
    - feat: 의뢰 등록 API 추가
    - fix: 의뢰 목록 조회 시 페이지 번호 오류 수정
