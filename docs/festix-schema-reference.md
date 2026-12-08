# Festix — 스키마 및 동시성 레퍼런스

Claude Code가 구현할 때 참조하는 압축본. 각 결정의 전체 근거(왜 그렇게 했는지)는 로컬 전용 `docs/festix-erd-design-notes.md`(한국어, Notion 아카이브)에 있으나 코딩 중에는 읽지 않는다.

**스키마의 실제 기준은 Flyway 마이그레이션**(`backend/src/main/resources/db/migration/V1~`)이다. 이 문서는 구현에 필요한 요약이며, 둘이 다르면 마이그레이션이 맞다.

## 테이블

### users
| 컬럼 | 타입 | 비고 |
|---|---|---|
| id | BIGSERIAL PK | |
| custom_id | VARCHAR(50) UNIQUE NOT NULL | 로그인 아이디 |
| password | VARCHAR(255) NOT NULL | BCrypt 해시 |
| name | VARCHAR(100) NOT NULL | |
| phone | VARCHAR(20) NOT NULL | |
| created_date | TIMESTAMP NOT NULL DEFAULT now() | |
| updated_date | TIMESTAMP NOT NULL DEFAULT now() | |

### festival
| 컬럼 | 타입 | 비고 |
|---|---|---|
| id | BIGSERIAL PK | |
| name | VARCHAR(200) NOT NULL | |
| event_date | DATE NOT NULL | |
| location | VARCHAR(300) NOT NULL | |

**예정(1단계, Flyway V4)**: `ticket_open_at TIMESTAMP` — 티켓 오픈 시각. 이 시각 전에는 좌석 선점을 거부한다. 2단계의 대기열도 "오픈 시각 이후 입장"을 이 값에서 이어받는다. 아직 마이그레이션에 없다.

### seat
| 컬럼 | 타입 | 비고 |
|---|---|---|
| id | BIGSERIAL PK | |
| festival_id | BIGINT NOT NULL, FK → festival.id | status와 함께 인덱스 |
| price | DECIMAL(10,2) NOT NULL | |
| status | VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE' | CHECK IN ('AVAILABLE','HELD','SOLD') |

인덱스: `(festival_id, status)` — 좌석 그리드 조회는 항상 둘 다로 필터링한다.

### reservation (부모 — 한 번의 선점 시도, 여러 좌석을 묶을 수 있음)
| 컬럼 | 타입 | 비고 |
|---|---|---|
| id | BIGSERIAL PK | |
| user_id | BIGINT NOT NULL, FK → users.id | |
| created_date | TIMESTAMP NOT NULL DEFAULT now() | |
| end_ttl | TIMESTAMP NOT NULL | 생성 시점에 저장하며, 읽을 때 계산하지 않는다 |
| is_extended | BOOLEAN NOT NULL DEFAULT false | TTL 1회 연장 여부 플래그 |

인덱스: `user_id`(마이페이지 조회), `end_ttl`(안전망 배치 스캔).

### reservation_item (자식 — 예약 안의 개별 좌석)
| 컬럼 | 타입 | 비고 |
|---|---|---|
| id | BIGSERIAL PK | |
| reservation_id | BIGINT NOT NULL, FK → reservation.id, ON DELETE CASCADE | |
| seat_id | BIGINT NOT NULL, FK → seat.id | **유니크 제약 없음** — 같은 좌석이 과거 여러 시도에 등장할 수 있다. 이 테이블은 이력 로그이며 현재 가용 여부의 기준이 아니다 |

### payment
| 컬럼 | 타입 | 비고 |
|---|---|---|
| id | BIGSERIAL PK | |
| reservation_id | BIGINT NOT NULL, FK → reservation.id | 좌석별이 아니라 묶음당 결제 1건 |
| amount | DECIMAL(12,2) NOT NULL | 결제 확정 시점의 값을 저장 |
| status | VARCHAR(20) NOT NULL DEFAULT 'PENDING' | CHECK IN ('PENDING','CONFIRMING','CANCELED','COMPLETED','REFUNDED') |
| confirming_at | TIMESTAMP NULL | CONFIRMING 진입 시각. 고착된 CONFIRMING을 복구하는 배치가 이 값으로 경과 시간을 판단한다 |
| cancel_reason | VARCHAR(500) NULL | CANCELED일 때만 설정. 발생 원인 구분, 예: `EXPIRED_BY_EVENT` vs `EXPIRED_BY_BATCH_RECOVERY` |
| paid_at | TIMESTAMP NULL | |
| refunded_at | TIMESTAMP NULL | REFUNDED일 때만 설정 |

`CONFIRMING` = 확정 진행 중. PENDING→CONFIRMING 후 커밋되고, CONFIRMING→COMPLETED 전에 별도 트랜잭션으로 나뉜다(향후 PG 응답 대기 단계가 들어갈 이음매). 만료/안전망 취소는 PENDING만 대상으로 한다.

초기 DDL(근거 주석 포함)은 로컬 전용 `ddl.sql`에 있다(주석은 한국어).

## 계층 간 통신

- JPA 엔티티를 계층 경계 밖으로 노출하지 않는다(repository → service 내부는 괜찮지만 service → controller는 반드시 DTO를 거친다). 지연 로딩 연관관계 직렬화 오류를 막고 API 계약을 DB 스키마와 분리한다.

## 동시성 제어

- **비관적 락**: 좌석 조회에 `@Lock(LockModeType.PESSIMISTIC_WRITE)`(`SELECT ... FOR UPDATE`로 변환). `@Version`(낙관적 락)은 사용하지 않는다 — 티켓 오픈 트래픽 폭주에서 재시도 폭풍을 감당할 수 없어 초기에 제외했다.
- **다건 락 순서**: 여러 좌석을 한 번에 잡을 때는 `seat.id` 오름차순으로 정렬해 순차 획득한다. 순환 대기를 만들 수 없게 하는 **데드락 방지** 규칙이며 우선순위 규칙이 아니다.
- **조건부 UPDATE 패턴**: 상태 전이에는 엔티티 dirty-checking을 쓰지 않는다(WHERE 조건이 붙지 않음). 항상 `@Modifying + @Query`로 명시적 UPDATE를 날리고 영향받은 행 수를 확인한다.
  - 비관적 락을 **먼저 잡지 않고** 호출하는 경로(예: 만료/환불 해제 경로)에서 영향받은 행 수 0은 **정상적인 예상 결과**다. 다른 쪽이 먼저 상태를 바꿨다는 뜻일 뿐이다.
  - 비관적 락을 **이미 잡고** 같은 트랜잭션 안에서 선행 조건까지 검증한 뒤 호출하는 경로(예: 선점 경로: 락 → AVAILABLE 확인 → HELD로 조건부 UPDATE)에서 영향받은 행 수 0은 **불가능해야 한다**. 정상적인 경합 결과가 아니라 불변식 위반으로 취급해 중단한다.
  ```sql
  -- 만료된 홀드 해제
  UPDATE seat SET status = 'AVAILABLE' WHERE id = ? AND status = 'HELD';
  -- 판매 완료 건 환불
  UPDATE seat SET status = 'AVAILABLE' WHERE id = ? AND status = 'SOLD';
  ```
- **락 대기 타임아웃**: 예약 홀드 TTL(5분, 비즈니스 수준, *선점에 성공한* 사용자에게 적용)과 별개의 개념이다. 락 대기 타임아웃은 DB 수준으로, 다른 트랜잭션이 `FOR UPDATE` 락을 쥐고 있을 때 락을 *얻기 위해* 얼마나 기다리는지를 정한다. 없으면 Postgres가 무한정 기다리고, 트랜잭션 하나가 멈추면 전체 장애로 번질 수 있다. 기본값 3초, 하드코딩하지 않고 설정(`festix.reservation.lock-timeout-millis`)에서 읽는다.
- **All-or-nothing**: 묶음 예약에서 한 좌석이라도 락 획득에 실패하면 `reservation` 전체를 롤백한다. 부분 성공은 없다. 환불에도 같은 원칙이 적용된다(묶음 단위만, 부분 환불 없음).

## TTL / 만료 라이프사이클

- 홀드가 아직 살아 있는지의 기준은 Redis다. TTL + `notify-keyspace-events Ex`(keyspace notification) pub/sub이 실시간 만료를 처리한다. `docker-compose.yml`에 이미 켜져 있다. 키 형식: `seat:hold:{seatId}` → 값은 `reservationId`.
- `reservation.end_ttl`(Postgres)은 정합성/이력 표시용이며 실시간 판단에 쓰지 않는다.
- **연장**: 결제 버튼을 누르는 시점에 TTL을 1회 연장하며, 짧게 더하지 않고(+30초 등) 원래 길이로 완전히 리셋한다. **Redis 먼저, 그다음 Postgres** 순서로 갱신한다. Redis가 실패하면 Postgres를 건드리기 전에 중단한다(반대 순서는 곧 풀릴 좌석에 남은 시간이 있다고 UI에 보일 위험이 있다). `reservation.is_extended`로 연장을 1회로 제한한다.
- **안전망 배치**: pub/sub은 배포 중 등에 만료 이벤트를 조용히 놓칠 수 있다. 저빈도 배치(약 1분 간격, `festix.reservation.safety-net.interval-millis`)가 `WHERE seat.status='HELD' AND reservation.end_ttl < NOW()`로 다시 스캔하고 같은 조건부 UPDATE를 재사용한다. 별도의 안전 로직이 필요 없다. 이 배치가 가끔이 아니라 반복적으로 행을 찾는다면 단순 노이즈가 아니라 pub/sub 누수라는 신호이므로 Prometheus 카운터로 볼 가치가 있다.
- 홀드가 해제될 때(pub/sub이든 안전망 배치든) 해당 `payment`가 아직 `PENDING`이었다면 같은 작업 안에서 `CANCELED`로 바꾼다. 고아 `PENDING` 행을 남기지 않는다.
- **CONFIRMING 고착 복구**: 확정 도중 장애로 CONFIRMING에 머문 결제는 별도 배치(`festix.payment.safety-net`, 경과 기준 `staleness-threshold-millis`)가 정리한다.

## reservation_item 조회 — 이력 테이블 함정

`reservation_item`에는 선점 시도마다 좌석당 한 행씩 쌓이며 물리적으로 삭제하지 않는다(DDL 근거 참고). **`reservation_item`을 조인해 "이 좌석의 현재 홀드가 만료됐는가"를 확인하는 모든 쿼리는 그 좌석의 가장 최근 예약으로만 범위를 좁혀야 한다.** 그렇지 않으면 이미 처리가 끝난 과거 시도의 오래된 행이 매칭되어, 좌석이 더 새로운 예약에 정당하게 잡혀 있는데도 활성 홀드를 잘못 해제하게 된다. `end_ttl`이나 상태 필터를 적용하기 전에 항상 `seat_id`별 `MAX(reservation.id)`(또는 이에 준하는 최신성 기준)를 고르는 상관 서브쿼리/조건을 붙인다. 안전망 배치 쿼리와, 같은 형태의 향후 쿼리(리포팅, 관리자 도구 등)에 모두 적용된다.

## 예약 라이프사이클 — 결제 전 좌석 1개 빼기 (설계상 지원, **미구현**)

현재 코드에는 이 기능의 엔드포인트와 서비스가 없다(만료 시 해제 경로만 있음). 살릴지 여부는 미결 도메인 질문이다. 구현한다면 아래 원칙을 따른다.

- 여러 좌석 `reservation`이 아직 `HELD`(결제 전)인 동안 사용자가 전체 예약을 취소하지 않고 좌석 하나만 묶음에서 뺄 수 있다.
- `orphanRemoval`이나 `reservation_item` 행의 물리 삭제로 구현**하지 않는다** — `reservation_item`은 추가만 하는 이력이며 절대 삭제하면 안 된다(DDL 근거 참고). 편해 보여도 `Reservation.reservationItems`에 `orphanRemoval = false`를 유지한다. 코드 어딘가의 `.remove()` 한 번이 이력 데이터를 조용히 지울 수 있는 함정이며, `Seat → ReservationItem` 역방향 매핑이 없는 것과 같은 범주의 이유다.
- 올바른 구현: TTL 만료와 환불에서 이미 쓰는 같은 조건부 UPDATE로 좌석을 해제하고 — `UPDATE seat SET status='AVAILABLE' WHERE id=? AND status='HELD'` — `reservation_item` 행은 건드리지 않는다. 현재 상태의 진실은 항상 `seat.status`에서 오며 `reservation_item` 행의 존재 여부가 아니므로 행을 남겨 둬도 무해하다.
- 최초 선점 시점의 All-or-nothing(N개 중 하나라도 락 실패 시 N개 전체 롤백)과는 독립적이다. 그 규칙은 *최초* 락 획득의 원자성을 다루며, 사용자가 이미 성공한 선택을 나중에 줄일 수 있는지와는 무관하다.

## 결제 / 환불

- `payment` 행은 사용자가 실제로 "결제"를 누를 때만 생성한다(좌석 선점 시점이 아님).
- `CANCELED` = 결제가 완료되지 않음(TTL 만료, PG 타임아웃, 사용자 이탈). `REFUNDED` = 결제 완료 후 사용자 요청으로 환불. 둘을 절대 섞지 않는다 — 나중에 답하는 비즈니스 질문이 다르다(이탈률 vs 환불률).
- 부분 환불은 설계상 범위 밖이다. 환불은 선점 단계와 마찬가지로 `reservation` 단위의 All-or-nothing이다.
- 환불 시 좌석은 `SOLD → AVAILABLE`로 돌아간다(위의 조건부 UPDATE). 환불 직후 곧바로 재판매 가능하게 둘지는 도메인 확인 대상이다.

## 인증 / 인가

- **구조**: 무상태 JWT. 모든 요청은 `JwtAuthenticationFilter`가 `Authorization: Bearer` 토큰을 파싱해 `UserPrincipal(userId, customId)`로 만든다. 세션, CSRF, `UserDetailsService`는 쓰지 않는다. 권한(RBAC)은 없다.
- **Access 토큰**: HS256 JWT, 30분(`festix.jwt.access-token-expiration-minutes`). 서버 저장 없이 서명 검증만 한다.
- **Refresh 토큰**: 256비트 무작위 문자열(JWT 아님), 7일(`refresh-token-expiration-days`). Redis에 `auth:refresh:{sha256(token)}` → `userId`로 저장하고 TTL이 곧 만료다. 원본이 아니라 해시만 저장한다. 재발급은 `GETDEL`로 읽기+삭제를 원자적으로 처리하는 1회용 rotation이라 같은 토큰으로 동시에 요청해도 승자는 1명이다. 로그아웃은 키 삭제이며 멱등이다.
- **공개 엔드포인트**: `POST /api/auth/register`, `/login`, `/refresh`, `/logout`. refresh/logout은 access가 이미 만료된 상태에서도 쓰이므로 body의 refresh 토큰이 곧 자격 증명이다. 그 외(좌석 조회 포함)는 모두 인증이 필요하다.
- **소유자 검증(IDOR 방어)**: 결제 시작·확정·환불은 요청자가 예약 소유자인지 먼저 확인하고, 아니면 `PaymentAccessDeniedException`(403). 확정은 CONFIRMING으로 전이하기 *전에* 검증한다. 검증은 단일 컬럼 projection으로 해서 지연 로딩 연관관계를 초기화하지 않는다. 없는 ID는 404, 남의 ID는 403이라 ID 존재 여부가 노출되는 것은 감수한 결정이다(사용자가 원인을 알 수 있도록).
- **사용자 식별**: 예약 선점의 `userId`는 요청 바디가 아니라 토큰의 principal에서 가져온다.
- **설정**: `festix.jwt.secret`은 환경변수 `JWT_SECRET`에서 읽으며 기본값이 없어 미설정 시 기동이 실패한다(커밋된 리터럴로 조용히 서명하는 것을 막기 위함).
- **한계(의도적)**: 로그아웃해도 이미 발급된 access는 만료까지 유효, refresh 재사용 탐지 없음, 기기 수 제한/전체 로그아웃 없음.

## 2단계 예정: 대기열

아직 구현되지 않았다. 방향: Redis 기반으로 오픈 시각 이후 입장 순번을 부여하고, 일정 속도로 입장시켜 통과한 사용자에게 입장 토큰을 발급한다. 선점 API는 이 토큰을 요구한다. 대기열은 락을 대체하지 않으며 락 앞단의 시스템 보호 층이다. 1단계의 부하 테스트 기준선과 비교하기 위해 1단계가 끝난 뒤에 도입한다.

## ORM 메모 (JPA, MyBatis에서 전환)

- 매퍼/Repository 코드가 생기기 전에 전환해서 마이그레이션 비용은 0이었다.
- MyBatis 대비 새 위험: 지연 로딩 연관관계의 N+1. 필요한 곳에 `fetch join`이나 `@EntityGraph`를 쓴다. MyBatis는 작성한 SQL만 실행하므로 이 실패 유형이 없었다.
