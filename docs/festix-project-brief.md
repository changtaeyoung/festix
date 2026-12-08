# Festix — 실시간 좌석 예약 페스티벌 티켓팅 시스템 — 프로젝트 브리프

> 최종 수정: 2026-12-08
> 목적: 동시성 제어와 인프라(DevOps) 역량을 증명하는 포트폴리오 프로젝트

---

## 1. 프로젝트 목표

- **핵심 증명 포인트**: 동시성 제어(락 전략), 트래픽 폭주 대응, 인프라 이해(Docker/CI-CD/클라우드), 그리고 측정 기반의 병목 분석
- 실사용자 서비스가 아니다 — 실제 페스티벌 데이터를 수집하지 않고 가상의 페스티벌 이름으로 직접 시드한다.
- 최우선 과제: 각 설계 결정의 이유를 본인의 말로 설명할 수 있을 것(면접/자기소개서 대비)

## 2. 핵심 시나리오

가상 페스티벌 2~3개, 페스티벌당 약 100~200석. 오픈 시각이 10시라면 다음 흐름을 목표로 한다.

1. 사용자가 9:30쯤 미리 로그인하고 대기한다. (Access 30분 + Refresh 7일 구조라 로그인 상태가 유지된다.)
2. 오픈 시각이 되면 "예매하기"를 눌러 **대기열**에 들어간다.
3. 대기열을 통과한 사용자만 좌석 그리드를 보고 좌석을 선택한다. 좌석 상태는 WebSocket으로 실시간 반영된다(예: 선점되면 빨간색).
4. 좌석을 선점하면 TTL 안에 결제한다. 결제 시작 시 TTL이 1회 연장된다.
5. 결제 완료 후 필요하면 환불한다(묶음 단위, 부분 환불 없음).

k6로 "티켓 오픈 순간"의 트래픽 폭주를 인위적으로 재현한다.

## 3. 범위: 단계적 접근

대기열은 최종 목표에 포함하되, 구현은 부하를 단계적으로 키우며 진행한다.

### 1단계 — 대기열 없이 (100명 → 1,000명)
- Festival 조회 API, 시드 데이터, `festival.ticket_open_at`(오픈 시각 전에는 선점 불가)
- 모니터링 스택(Prometheus, Grafana)
- k6 부하 테스트로 **기준선(baseline)** 측정: 락 대기 시간, DB 커넥션 풀, p95/p99 응답 시간, 락 전략 비교
- WebSocket 실시간 좌석 상태 (기준선은 REST만으로 먼저 잡고, WebSocket은 그 뒤에 추가한다)

### 2단계 — 대기열 (1,000명 → 1만 명)
- Redis 기반 대기열: 오픈 시각 이후 입장 순번 부여, 일정 속도로 입장, 통과한 사용자에게 입장 토큰 발급, 선점 API는 이 토큰을 요구
- 같은 부하로 재측정해서 1단계와 비교

### 이렇게 나눈 이유
- 대기열을 먼저 넣으면 락 경쟁이 줄어들어 이 프로젝트의 핵심(락 전략의 견고함)이 가려진다. 먼저 병목을 **측정**하고, 그 뒤 대기열을 도입해 개선을 **수치로 비교**한다.
- 대기열은 락을 대체하지 않는다. 대기열을 통과한 사용자도 같은 인기 좌석을 두고 경쟁하므로 정합성은 계속 락이 책임지고, 대기열은 그 앞단의 시스템 보호 층이다.
- 1만 명 규모 실험은 로컬(k6)에서 하고, 클라우드 데모는 수백~천 명 규모를 목표로 한다.

## 4. 기술 스택

| 영역 | 스택 |
|---|---|
| 백엔드 | Spring Boot, JPA(Hibernate), PostgreSQL, Redis, Spring Security(JWT) |
| 동시성 제어 | 비관적 락(`SELECT ... FOR UPDATE`) + TTL |
| 실시간 갱신 | WebSocket |
| 컨테이너/오케스트레이션 | Docker, Docker Compose, (선택) 로컬 K8s(minikube/kind) |
| 배포 | 미정 — GCP(Cloud Run + e2-micro VM) 또는 AWS. 배포 시점에 다시 결정 |
| CI/CD | GitHub Actions |
| 부하 테스트 | k6 (Locust 대안) |
| 모니터링 | Prometheus + Grafana (로컬 Docker Compose, 모두 무료 오픈소스) |
| 프론트엔드 | **Claude Design**에 위임(실시간 좌석 그리드 UI) |

### 동시성 제어 설계 (확정)
- 좌석 선점은 비관적 락 + TTL을 사용한다.
- JPA 구현: `@Lock(LockModeType.PESSIMISTIC_WRITE)`로 비관적 락, 조건부 UPDATE(`WHERE status='HELD'`)는 `@Modifying + @Query`로 직접 쿼리한다(엔티티 dirty-checking은 WHERE 조건이 붙지 않아 사용하지 않는다).
- 여러 좌석을 한 번에 예약할 때는 **seat ID 오름차순으로 정렬해 순차적으로** 락을 잡는다. 순환 대기를 원천 차단해 데드락을 방지한다.
    - 이 정렬은 "승자를 정하는 규칙"이 아니라 데드락 자체를 막는 규칙이다.
- 묶음 예약에서 한 좌석이라도 선점에 실패하면 **전체를 롤백하고 사용자에게 다시 선택하도록 안내**한다(All-or-nothing).

### 인증 설계 (확정)
- 직접 구현한 JWT. Google OAuth는 배포 환경별 리다이렉트 URI 문제와 데모 진입장벽 때문에 제외했다.
- **Access 토큰 30분**(서버 저장 없음, 서명 검증만) + **Refresh 토큰 7일**(무작위 토큰의 SHA-256 해시를 Redis에 저장, 재발급 시 GETDEL로 원자적 1회용 rotation, 로그아웃 시 삭제).
- 좌석 조회를 포함해 register/login/refresh/logout 외 모든 엔드포인트가 인증을 요구한다. 예약·결제는 소유자만 접근 가능하고 아니면 403(존재 노출은 감수하고 사용자에게 원인을 알린다).
- 알려진 한계: 로그아웃해도 이미 발급된 access는 만료까지 유효, refresh 재사용 탐지 없음, 기기 수 제한 없음.

## 5. 진행 현황

### 완료
- [x] ERD, DDL, Docker Compose 로컬 환경
- [x] Spring Boot 초기 세팅, 공통 모듈(예외 처리, 응답 포맷)
- [x] 좌석 선점/해제 서비스 (비관적 락, ID 오름차순 락, All-or-nothing)
- [x] Redis TTL + keyspace notification 기반 만료 처리, 안전망 배치
- [x] 결제 시작 시 홀드 TTL 1회 연장, 만료 시 결제 취소 연동(원자적)
- [x] 결제 확정 2단계 분리(PENDING → CONFIRMING → COMPLETED), CONFIRMING 고착 복구 배치
- [x] 환불(묶음 단위)
- [x] Festival 조회 API, 시드 데이터(`seed` 프로파일), `festival.ticket_open_at`(V4)와 서버측 오픈 검사(`FESTIVAL_NOT_OPEN`)
- [x] JWT 인증(Access + Refresh rotation), 예약·결제 소유자 검증
- [x] Testcontainers 기반 동시성/통합 테스트 (전체 73개 통과)

### 구현된 API (11개)
| 구분 | 엔드포인트 |
|---|---|
| 인증 | `POST /api/auth/register`, `/login`, `/refresh`, `/logout` |
| 페스티벌 | `GET /api/festivals`, `GET /api/festivals/{festivalId}` (오픈 여부 `open` 포함) |
| 좌석 | `GET /api/festivals/{festivalId}/seats` |
| 예약 | `POST /api/festivals/{festivalId}/reservations` |
| 결제 | `POST /api/reservations/{reservationId}/payments`, `POST /api/payments/{paymentId}/confirm`, `POST /api/payments/{paymentId}/refund` |

### 남은 것
**1단계**
- [ ] 내 예약/결제 내역 조회
- [ ] 모니터링 스택(Prometheus/Grafana/exporter), actuator 노출 및 도메인 지표
- [ ] k6 부하 테스트 + 기준선 측정, 락 전략 비교
- [ ] WebSocket 실시간 좌석 상태 + 메시지 포맷 설계
- [ ] API 스펙 문서

**2단계**
- [ ] Redis 기반 대기열 + 입장 토큰
- [ ] 같은 부하로 재측정, 1단계와 비교

**공통**
- [ ] 프론트엔드(Claude Design) 연동
- [ ] Docker화 → 클라우드 배포 → GitHub Actions CI/CD
- [ ] 코딩 컨벤션 보완

### 미결 도메인 질문
- 결제 전에 사용자가 선점을 직접 취소할 수 있는가? (좌석 1개만 빼는 기능은 범위에서 제외했다. 문제가 생기면 그때 다룬다.)
- 오픈 전에 좌석 조회도 막을 것인가? (현재는 허용)
- 1인당 구매 좌석 수 제한, 같은 사용자의 같은 페스티벌 중복 예약 허용 여부
- 대기열의 동시 입장 인원과 입장 속도

## 6. 역할 분담

| 태영 | Claude |
|---|---|
| 트레이드오프 결정(락 전략, 테이블 구조 등) | 엣지 케이스를 소크라테스식으로 질문 |
| ERD / API 스펙 초안 | 정규화, 누락된 컬럼, 관계 방향 검토 |
| 최종 결정 | 개념 설명, DDL 변환, 반복 코드 작성, 체크리스트 제공 |

- 근거: 설계/DB 역량은 본인이 "왜"를 직접 설명할 수 있어야 포트폴리오로서 의미가 있다.

## 7. 로드맵

1. ERD 설계 — 완료
2. DDL — 완료
3. Docker Compose 로컬 Postgres/Redis — 완료
4. Spring Boot 초기 세팅 및 공통 모듈 — 완료
5. 도메인 API: 좌석 선점 → 결제 → 환불, 인증 — 완료
6. **1단계 ← 현재**: ~~Festival API와 시드 데이터~~(완료) → 모니터링 → k6 기준선 측정 → WebSocket
7. 2단계: 대기열 도입과 재측정
8. 프론트엔드(Claude Design) + API/WebSocket 연동
9. Docker화 → 클라우드 배포 → GitHub Actions CI/CD

## 8. 모니터링 계획

- Prometheus(지표 수집) + Grafana(시각화)를 `docker-compose.yml`에 추가한다. 둘 다 오픈소스라 무료이고, 비용은 로컬 컴퓨팅 자원뿐이다.
- 이미 의존성에 있는 Actuator + Micrometer Prometheus 레지스트리를 활용한다. 지표 주소는 보안 설정상 현재 막혀 있으므로, 공개 범위(관리용 포트 분리 또는 내부 네트워크 한정)를 정해서 연다.
- 확인할 지표: 요청 수와 응답 시간(p95/p99), 에러율, HikariCP 커넥션 사용·대기, JVM(힙/GC/스레드), Postgres 락 대기·활성 세션(postgres_exporter), Redis 메모리·명령량(redis_exporter), k6 지표.
- 도메인 지표: 선점 성공/실패 비율과 사유, 락 획득 대기 시간, 안전망 배치의 만료 좌석 발견 횟수.

## 9. 배포 메모
- 배포 대상(GCP vs AWS)은 미정이며 배포 시점에 결정한다. 컨테이너 기반 구성이라 어느 쪽으로도 이식할 수 있다.
- GCP를 쓸 경우: Cloud Run은 최대 인스턴스 상한을 두고 최소 인스턴스 0으로 비용을 통제하며, Cloud SQL은 영구 무료 구간이 없어 DB는 e2-micro VM에 직접 설치한다.
- 실제 결제 연동은 없다. 예산 알림을 설정할 것을 권장한다.

## 10. ORM 선택: MyBatis → JPA

- MyBatis에서 JPA로 전환했다. 이유: 지원하려는 회사(짐싸)가 JPA를 선호하고, 오랜만에 다시 다뤄 감각을 되살리고 싶었다. 매퍼 XML이나 Repository 코드를 쓰기 전에 바꿔서 전환 비용은 사실상 0이었다.
- 확정한 동시성 전략은 그대로 유지된다: `@Lock` 비관적 락, `@Modifying + @Query` 조건부 UPDATE.
- 새로 생긴 위험: 지연 로딩 연관관계의 N+1 쿼리(MyBatis는 작성한 SQL만 실행하므로 없던 문제). 구현 중 필요에 따라 `fetch join`이나 `@EntityGraph`로 해결한다.

## 11. 결제 환불 정책

- `payment.status`에는 `CANCELED`와 구분되는 `REFUNDED`가 있다. `CANCELED` = 결제가 완료되지 않음(TTL 만료, PG 타임아웃 등), `REFUNDED` = 결제 완료 후 환불.
- **부분 환불은 지원하지 않는다.** 환불은 `reservation`(묶음) 단위의 All-or-nothing이며, 좌석 선점의 All-or-nothing 원칙과 일관된다.
- 범위 결정: 부분 환불을 지원하려면 `reservation_item`의 항목별 취소 플래그, `payment`의 누적 환불 금액 같은 컬럼이 더 필요하다. 프로젝트 핵심(동시성 제어)과 무관한 복잡도라 의도적으로 제외했다.
