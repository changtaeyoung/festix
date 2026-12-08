-- ------------------------------------------------------------
-- festival.ticket_open_at: 티켓 오픈 시각
-- ------------------------------------------------------------
-- 오픈 시각 전에는 좌석 선점을 서버에서 거부한다(FESTIVAL_NOT_OPEN).
-- 프론트의 버튼 비활성화는 UI일 뿐이라 API를 직접 호출하면 우회되므로,
-- 서버가 최종 방어선이다. 2단계 대기열도 이 값을 "오픈 이후 입장"의 기준으로 쓴다.
-- 이미 존재하는 행은 마이그레이션 시점부터 오픈된 것으로 간주(DEFAULT now())하고,
-- 이후 신규 행은 반드시 값을 명시하도록 DEFAULT를 제거한다.
ALTER TABLE festival ADD COLUMN ticket_open_at TIMESTAMP NOT NULL DEFAULT now();
ALTER TABLE festival ALTER COLUMN ticket_open_at DROP DEFAULT;
