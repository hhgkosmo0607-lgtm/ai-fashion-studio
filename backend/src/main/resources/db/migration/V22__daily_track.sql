-- The daily track (docs/TRACKS.md): a pool of topics in three lanes and one run per day.
CREATE TABLE daily_topics (
    id           UUID        PRIMARY KEY,
    lane         TEXT        NOT NULL CHECK (lane IN ('OUTFIT', 'HISTORY', 'CURIOSITY')),
    topic        TEXT        NOT NULL CHECK (length(topic) BETWEEN 2 AND 200),
    used_on      DATE,
    explainer_id UUID REFERENCES explainers (id) ON DELETE SET NULL,
    created_at   TIMESTAMPTZ NOT NULL
);
CREATE INDEX daily_topics_queue_idx ON daily_topics (lane, created_at) WHERE used_on IS NULL;

-- One row per day: which piece was started, or why the day was skipped. The primary key stops a second run.
CREATE TABLE daily_runs (
    run_date     DATE        PRIMARY KEY,
    outcome      TEXT        NOT NULL CHECK (outcome IN ('STARTED', 'NO_TOPIC', 'QUOTA')),
    lane         TEXT,
    explainer_id UUID REFERENCES explainers (id) ON DELETE SET NULL,
    created_at   TIMESTAMPTZ NOT NULL
);

-- A starter pool so the track can run before the user adds topics of their own; all can be deleted in the web app.
INSERT INTO daily_topics (id, lane, topic, created_at)
SELECT gen_random_uuid(), lane, topic, now() + (n || ' seconds')::interval
FROM (VALUES
    (1, 'OUTFIT', '옥스퍼드 셔츠 하나로 짜는 일주일 코디'),
    (2, 'HISTORY', '트렌치코트 — 군복에서 일상복이 된 이유와 디테일'),
    (3, 'CURIOSITY', '청바지 앞주머니 안의 작은 주머니는 왜 있을까'),
    (4, 'OUTFIT', '네이비 블레이저와 어울리는 바지 세 가지'),
    (5, 'HISTORY', '필드 재킷 M-65의 구조와 입는 법'),
    (6, 'CURIOSITY', '셔츠 뒤의 고리(로커 루프)는 무엇에 쓰던 것일까'),
    (7, 'OUTFIT', '회색 스웨트셔츠를 단정하게 입는 코디'),
    (8, 'HISTORY', '치노 팬츠의 유래와 고르는 법'),
    (9, 'CURIOSITY', '남자 옷과 여자 옷의 단추 방향이 다른 이유'),
    (10, 'OUTFIT', '흰 티셔츠와 청바지에 겉옷만 바꾸는 코디'),
    (11, 'HISTORY', '더플코트의 토글 단추와 후드의 쓰임'),
    (12, 'CURIOSITY', '청바지의 구리 리벳은 왜 달려 있을까'),
    (13, 'OUTFIT', '카디건을 겉옷처럼 입는 레이어드 코디'),
    (14, 'HISTORY', '피코트 — 해군 코트의 큰 칼라와 더블 여밈'),
    (15, 'CURIOSITY', '니트의 팔꿈치 패치는 어디서 왔을까'),
    (16, 'OUTFIT', '카키 치노 한 벌로 짜는 주말 코디 세 가지'),
    (17, 'HISTORY', '데님 재킷의 세대별 차이 (포켓과 주름으로 구별하기)'),
    (18, 'CURIOSITY', '버튼다운 칼라는 왜 단추로 고정할까'),
    (19, 'OUTFIT', '검정 슬랙스를 캐주얼하게 입는 법'),
    (20, 'HISTORY', '플란넬 셔츠와 체크 무늬의 종류'),
    (21, 'CURIOSITY', '코트 뒤트임(벤트)은 왜 있을까')
) AS seed (n, lane, topic);
