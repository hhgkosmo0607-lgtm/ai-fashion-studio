#!/usr/bin/env bash
# The numbers of docs/PROJECT.md §2, read from what the app already records. Reads only; changes nothing.
#   ./deploy/mac.sh metrics      (or: bash deploy/metrics.sh)
# What it cannot show: "ready to post as it is" by eye and the minutes a person spends: neither is recorded.
set -euo pipefail
cd "$(dirname "$0")/.."

sql() { docker compose exec -T postgres psql -U aifashion -d aifashion -v ON_ERROR_STOP=1 -P pager=off -P null='-' "$@"; }

echo "== 룩북: 코디 사진 (목표: 코디 1장당 시도 2회 이하, 색 차이 ΔE 중앙값 10 이하, 비용 상한 이하) =="
sql <<'SQL'
WITH per_outfit AS (
  SELECT lookbook_id, outfit_id, count(*) AS made, bool_or(status = 'SELECTED') AS chosen,
         (array_agg(auto_verdict ORDER BY created_at))[1] AS first_verdict
  FROM generated_assets WHERE kind = 'OUTFIT' GROUP BY 1, 2),
color AS (
  SELECT a.lookbook_id, percentile_cont(0.5) WITHIN GROUP (ORDER BY (r.scores -> 'C1' ->> 'value')::numeric) AS delta_e
  FROM generated_assets a
  JOIN LATERAL (SELECT scores FROM quality_reports q WHERE q.subject_type = 'ASSET' AND q.subject_id = a.id
                ORDER BY q.created_at DESC LIMIT 1) r ON true
  WHERE a.kind = 'OUTFIT' AND a.status = 'SELECTED' AND r.scores ? 'C1' GROUP BY 1),
cost AS (SELECT lookbook_id, sum(cost_usd) AS usd, count(*) AS calls FROM generation_attempts WHERE lookbook_id IS NOT NULL GROUP BY 1)
SELECT to_char(l.created_at, 'YYYY-MM-DD') AS "만든 날", left(l.title, 24) AS "룩북",
       count(*) FILTER (WHERE p.chosen) AS "고른 코디",
       sum(p.made) AS "만든 사진",
       round(sum(p.made)::numeric / NULLIF(count(*), 0), 2) AS "코디당 시도",
       count(*) FILTER (WHERE p.first_verdict = 'PASS') AS "첫 장 통과",
       round(max(color.delta_e)::numeric, 1) AS "ΔE 중앙값",
       max(cost.calls) AS "AI 호출", max(cost.usd) AS "비용 USD"
FROM lookbooks l JOIN per_outfit p ON p.lookbook_id = l.id
LEFT JOIN color ON color.lookbook_id = l.id LEFT JOIN cost ON cost.lookbook_id = l.id
GROUP BY l.id, l.created_at, l.title ORDER BY l.created_at DESC LIMIT 20;
SQL

echo "== 옷 정보·코디 글 =="
sql <<'SQL'
SELECT status AS "상태", count(*) AS "편",
       count(*) FILTER (WHERE id IN (SELECT explainer_id FROM auto_pieces)) AS "알아서 만든 것"
FROM explainers GROUP BY 1 ORDER BY 2 DESC;
SELECT status AS "사진 상태", coalesce(quality, '(검사 안 함)') AS "자동 검사", count(*) AS "장"
FROM explainer_images GROUP BY 1, 2 ORDER BY 1, 2;
SQL

echo "== 내보내기 (목표: 한글 텍스트 오류 0건 — 렌더 검사에 걸리면 FAILED) =="
sql <<'SQL'
SELECT kind AS "종류", count(*) FILTER (WHERE status = 'READY') AS "완성",
       count(*) FILTER (WHERE status = 'FAILED') AS "실패", left(max(error) FILTER (WHERE status = 'FAILED'), 60) AS "최근 실패 이유"
FROM media_exports GROUP BY 1 ORDER BY 1;
SQL

echo "== 인스타그램 게시 =="
sql <<'SQL'
SELECT kind AS "종류", status AS "상태", count(*) AS "건" FROM instagram_posts GROUP BY 1, 2 ORDER BY 1, 2;
SQL

echo "== 최근 7일 AI 호출 (ChatGPT 구독 한도를 쓰는 양) =="
sql <<'SQL'
SELECT j.job_type AS "작업", count(*) AS "호출", count(*) FILTER (WHERE a.status <> 'SUCCEEDED') AS "실패",
       round(avg(a.latency_ms) / 1000.0) AS "평균 초", sum(a.input_tokens) AS "입력 토큰", sum(a.output_tokens) AS "출력 토큰"
FROM generation_attempts a JOIN generation_jobs j ON j.id = a.job_id
WHERE a.started_at > now() - interval '7 days' GROUP BY 1 ORDER BY 2 DESC;
SQL

echo "== 옷장 코디 (목표: 좋아요 70% 이상, 아침 코디를 실제로 입음 50% 이상 — PLAN-CLOSET §4) =="
sql <<'SQL'
SELECT s.kind AS "종류", count(DISTINCT s.id) AS "세트", count(*) FILTER (WHERE s.status = 'READY') AS "코디",
       count(*) FILTER (WHERE l->>'rating' = 'LIKE') AS "좋아요", count(*) FILTER (WHERE l->>'rating' = 'DISLIKE') AS "별로"
FROM closet_sets s LEFT JOIN LATERAL jsonb_array_elements(s.looks) l ON true GROUP BY 1 ORDER BY 1;
SELECT count(*) AS "아침 코디 있던 날", count(w.worn_on) AS "그중 입은 날",
       count(*) FILTER (WHERE s.status = 'FAILED') AS "못 만든 날"
FROM closet_sets s LEFT JOIN closet_wear w ON w.worn_on = s.for_date AND w.set_id = s.id
WHERE s.kind = 'TODAY' AND s.for_date > current_date - 14;
SQL
