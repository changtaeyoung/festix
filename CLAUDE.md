# Festix — 실시간 좌석 예약 페스티벌 티켓팅 시스템

포트폴리오 프로젝트. 핵심 증명 포인트는 **동시성 제어**와 **인프라 이해**이며, 실서비스 수준의 완성도(결제 UX 등)는 우선순위가 아니다.

## 역할 분담
- **태영(사용자)**: 핵심 의사결정, ERD, 핵심 아키텍처, 트레이드오프 판단. 면접에서 "왜 이렇게 했는지" 직접 설명할 수 있어야 한다.
- **Claude**: 반복적인 코드 작업, 테스트 작성, 문서 정리, 검증. 아키텍처 성격의 선택지가 생기면 임의로 정하지 말고 추천과 함께 사용자에게 묻는다.

## 기술 스택
- Spring Boot **4.1.1**, Java 17, Gradle
- **Gradle 프로젝트 루트는 저장소 루트가 아니라 `backend/`** — 모든 `./gradlew` 명령은 `backend/` 안에서 실행한다 (예: `cd backend && ./gradlew bootRun`)
- 의존성 (`backend/build.gradle` 기준):
  - `spring-boot-starter-actuator`
  - `spring-boot-starter-data-jpa`
  - `spring-boot-starter-data-redis`
  - `spring-boot-starter-flyway` + `flyway-database-postgresql`
  - `spring-boot-starter-security` + `jjwt` (0.12.6)
  - `spring-boot-starter-validation`
  - `spring-boot-starter-webmvc` (Boot 4에서 `-web`이 이름 변경됨)
  - `spring-boot-starter-websocket`
  - `postgresql` (runtime)
  - `micrometer-registry-prometheus` (runtime)
  - `lombok`, `spring-boot-devtools`
  - 테스트: 단일 스타터 대신 기능별 테스트 스타터(`-actuator-test`, `-data-jpa-test`, `-data-redis-test`, `-flyway-test`, `-validation-test`, `-webmvc-test`, `-websocket-test`) + `spring-security-test` + Testcontainers. Boot 4의 변경점이므로 이상 동작 시 공식 문서로 확인한다.
- PostgreSQL 16, Redis 7
- 로컬 개발 환경: `docker-compose.yml` (Postgres:5432, Redis:6379 — 컨테이너/DB 이름은 `ticketing`이 아니라 `festix`)
- 필수 환경변수: `JWT_SECRET` (32바이트 이상, 기본값 없음 — `.env.example` 참고). 테스트는 `build.gradle`에서 별도 값을 주입한다.

## 프로젝트 범위 (단계적 접근)
최종 목표 흐름: 오픈 시각 전 로그인·대기 → "예매하기" 클릭 → 대기열 → 좌석 선택 → 결제. 단, 구현은 단계로 나눈다.

- **1단계 (대기열 없이, 100명 → 1,000명)**: ~~Festival 조회 API, 시드 데이터, `festival.ticket_open_at`~~(완료), 모니터링(Prometheus/Grafana), k6 부하 테스트로 **기준선(baseline)** 측정, WebSocket 실시간 좌석 상태.
- **2단계 (대기열, 1,000명 → 1만 명)**: Redis 기반 대기열 + 입장 토큰, 같은 부하로 재측정해 1단계와 비교.
- 대기열은 락을 대체하지 않는다. 락은 정합성, 대기열은 그 앞단의 시스템 보호 — 별개의 층이다.
- 1만 명 규모 실험은 로컬(k6)에서, 클라우드 데모는 수백~천 명 규모. 배포 대상(GCP/AWS)은 배포 시점에 다시 결정한다.

- 오픈 전 선점 거부는 프론트(버튼 비활성화)가 아니라 **서버가 최종 검사**한다(`FESTIVAL_NOT_OPEN`). 로컬 시드 데이터는 `./gradlew bootRun --args='--spring.profiles.active=seed'`.

## 참고 문서 (필요할 때만 읽는다 — 전체를 이 파일에 복사하지 말 것)
- `docs/festix-project-brief.md` — 목표, 로드맵, 진행 현황
- `docs/festix-schema-reference.md` — 구현용으로 압축한 테이블 명세, 동시성/TTL/결제/인증 규칙 (ERD 노트 말고 이것을 읽는다)
- `backend/src/main/resources/db/migration/` — Flyway 마이그레이션이 스키마의 실제 기준(V1~)

**로컬 전용 비공개 문서** (`.gitignore` 대상. 절대 커밋하거나 `git add -f` 하지 말 것):
- `docs/festix-erd-design-notes.md` — Notion용 한국어 아카이브(설계 실수 회고). 사용자가 명시적으로 요청하지 않으면 읽지 않는다.
- `docs/festix-learing-log.md`, `docs/festix-interview-questions.md` — 학습 로그와 면접 대비. 새 설계 결정이 생기면 Problem / Thinking / Result / 예상 면접 질문 형식으로 로그 하단에 추가한다.
- `ddl.sql` — 초기 DDL(주석 포함). 현재 스키마의 기준은 Flyway 마이그레이션이다.

## 핵심 설계 원칙 (반드시 준수)
1. **좌석 상태**: `seat.status` = AVAILABLE / HELD / SOLD. 상태 변경은 항상 조건부 UPDATE(예: `WHERE status='HELD'`)로 한다. 별도의 우선순위/순서 로직을 만들지 않는다.
2. **동시성 제어**: `@Lock(LockModeType.PESSIMISTIC_WRITE)` 비관적 락. 조건부 UPDATE는 `@Modifying + @Query`로 직접 쿼리를 날린다(엔티티 dirty-checking은 WHERE 조건이 붙지 않으므로 사용하지 않는다).
3. **데드락 방지**: 여러 좌석의 락을 잡을 때는 항상 seat_id 오름차순으로 정렬해 순차 획득한다.
4. **묶음 예약**: `reservation`(부모, 묶음) / `reservation_item`(자식, 개별 좌석). All-or-nothing — 한 좌석이라도 실패하면 예약 전체를 롤백한다.
5. **저장값 vs 계산값**: 이미 일어난 사건(결제 금액, TTL)은 발생 시점의 값을 저장한다. 진행 중인 상태를 읽을 때마다 다시 계산하지 않는다.
6. **TTL의 기준은 Redis**: `reservation.end_ttl`(Postgres)은 정합성/이력용이며, 실제 만료는 Redis TTL + keyspace notification이 결정한다.
7. **인증**: 무상태 JWT. Access 30분(서버 저장 없음) + Refresh 7일(Redis에 해시로 저장, 1회용 rotation). 공개 엔드포인트는 register/login/refresh/logout뿐이며 나머지는 모두 인증이 필요하다. 예약·결제는 소유자만 접근 가능하고 불일치 시 403.

## 코딩 컨벤션 (현재 코드에서 확인되는 관례)
- 패키지는 도메인별로 나누고 그 안을 계층별로 구성한다: `domain/{도메인}/{controller, dto, entity, repository, service, exception, config}`. 공통은 `common/`, Redis 관련은 `redis/`, 인증은 `security/`.
- JPA 엔티티를 계층 경계 밖으로 노출하지 않는다. service → controller는 DTO를 거친다.
- 응답은 `ApiResponse` 봉투를 사용하고, 비즈니스 예외는 `BusinessException` + `ErrorCode`로 던져 `GlobalExceptionHandler`가 변환한다. 사용자에게 보이는 에러 메시지는 한국어.
- HTTP 상태 코드: 리소스가 없으면 404, 요청이 잘못되면 400, 리소스는 있으나 현재 상태와 충돌하면 409, 인증 실패 401, 권한 없음 403.
- 스키마 변경은 Flyway 마이그레이션(`V{n}__설명.sql`)으로만 한다. `ddl-auto`는 `validate`.
- 커밋 메시지는 한국어, `feat:` / `fix:` / `refactor:` / `test:` / `docs:` / `chore:` 접두사를 사용한다. 논리 단위로 나눠 커밋한다.
- 그 외 컨벤션은 프로젝트가 진행되며 채운다.

## Git 브랜치
- `main`: 초기 프로젝트만 유지한다. 작업은 `dev`에서 진행한다. `main`으로의 머지 시점은 사용자가 정한다.
- 이력 재작성이나 force push는 사용자의 명시적 확인 없이 하지 않는다.

## 컴팩트 시 유의사항
컴팩트할 때는 지금까지 내린 아키텍처/설계 결정과 작업 중인 파일 목록을 우선 보존하고, 나머지 대화는 요약한다.
