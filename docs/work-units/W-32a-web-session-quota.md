# W-32a — 웹: 세션 끝남 처리, 한도 대기 알림, 한국어 오류 문구 (Codex 작업 단위)

> 상태: Codex가 한도로 시작하지 못해 Claude가 직접 구현함 (2026-11-27, QUEUE 32). 범위 그대로, 인스타그램 실패 문구는 `instagramFailure.ts`로 분리.

근거: [REVIEW-2026-11-27.md](../REVIEW-2026-11-27.md) §4 ("세션 만료는 조회에서만 잡는다", "오류 문구", "인스타그램 실패가 영어 원문 그대로"), §1 ("한도에 막힌 것도 표시되지 않는다").
기존 패턴: `web/src/main.tsx` (QueryCache의 401 처리), `web/src/app/LockGate.tsx`, `web/src/api/client.ts` (`api`, `ApiError`, `errorText`), `web/src/api/errors.ts` (`ERROR_KO`), `web/src/features/dashboard/DashboardPage.tsx`.

## 범위 (이 파일들만 만들거나 고친다)

- `web/src/main.tsx`: `MutationCache`를 추가해 버튼(뮤테이션)이 401을 받아도 `['auth']`를 무효화한다 → 잠금 화면으로 간다. 지금은 `QueryCache`만 그렇게 한다.
- `web/src/components/ExportResults.tsx` 의 `SaveButton`: `fetch(f.url)` 응답의 `ok`를 본다. 지금은 401 응답 본문을 그대로 .jpg로 저장한다.
  - 401이면 "로그인이 끝났어요. 다시 잠금을 풀고 저장해 주세요." 를 보이고 `['auth']`를 무효화한다 (`useQueryClient`).
  - 그 밖의 실패 응답은 "저장하지 못했어요." (기존 문구).
- 새 `web/src/app/QuotaNotice.tsx` (+ `QuotaNotice.module.css`): `GET /api/v1/jobs/quota-wait` → `{ jobs: number, nextCheckAt: string | null }` (ISO 시각). 60초마다 다시 읽는다.
  - `jobs > 0` 일 때만 한 줄 알림: "ChatGPT 한도에 걸려 기다리는 작업 N개 · HH:mm에 다시 시도해요" (`nextCheckAt`이 없으면 시각 부분 생략). 시각은 브라우저 현지 시각 24시간제.
  - 조회가 실패하면 아무것도 그리지 않는다 (이 알림 때문에 화면이 깨지면 안 된다).
  - 타입은 `schema.d.ts`에 아직 없으므로 컴포넌트 안에 로컬 타입으로 둔다 (`schema.d.ts`는 고치지 않는다. 리뷰어가 생성한다).
- `web/src/app/Layout.tsx` (+ 필요하면 `Layout.module.css`): 모든 화면 위쪽(내용 위)에 `<QuotaNotice />`.
- `web/src/api/errors.ts`: 백엔드가 보내는 오류 코드 중 `ERROR_KO`에 없는 것에 한국어 문구를 단다.
  - 코드 찾는 법: `grep -rhoE 'DomainException\("[A-Z0-9_]+"' backend/src/main/java | sort -u` 와 `NotFoundException`(코드 `NOT_FOUND` 계열은 `backend/src/main/java/com/aifashion/platform/` 참고), `backend/src/main/java/com/aifashion/platform/web/` 의 예외 처리기. 각 코드가 던져지는 곳의 메시지를 읽고 사용자가 할 일을 알 수 있는 짧은 문장으로 쓴다 (문체는 기존 `ERROR_KO` 따라 "~해요").
  - 웹이 실제로 부르는 경로에서 나올 수 없는 코드(텔레그램 전용 등)는 넣지 않아도 된다. 넣지 않은 코드는 요약에 목록으로 적는다.
  - "사진은 최대 2장" 같은 숫자가 실제와 다른 문구가 있으면 백엔드 상수를 보고 고친다 (사진 허용량 상한은 `backend/src/main/java/com/aifashion/explainer/` 에서 찾는다).
- `web/src/features/explainer/InstagramPosts.tsx`: 게시 실패 문구 `failure`는 `INSTAGRAM_190: token expired` 처럼 "코드: 영어"다. 앞 코드로 한국어 문구를 고르고 (예: `INSTAGRAM_190` → "인스타그램 토큰이 만료됐어요. .env의 토큰을 새로 넣어 주세요."), 모르는 코드는 원문 그대로 둔다. 코드 목록은 `backend/src/main/java/com/aifashion/publishing/` 에서 `failure`를 만드는 곳을 읽고 정한다. `INSTAGRAM_UNCONFIRMED` 처리(이미 있음)는 바꾸지 않는다.
- 테스트 (vitest, fetch 가짜, 기존 `LockGate.test.tsx`·`InstagramPosts.test.tsx` 방식):
  - 새 `web/src/app/QuotaNotice.test.tsx`: jobs 0 → 안 보임, jobs 2 + 시각 → 문구에 "2개", 조회 500 → 안 보임
  - 새 `web/src/components/ExportResults.test.tsx`: 저장 시 401 → 안내 문구, 파일을 만들지 않음 (`URL.createObjectURL` 호출 없음)
  - `InstagramPosts.test.tsx`: `INSTAGRAM_190` 실패가 한국어로 보임

## 하지 않는 것

- 백엔드 코드 변경 (`/jobs/quota-wait`는 리뷰어가 이미 만들었다)
- `schema.d.ts`, 다른 화면의 디자인 변경

## 수용 기준

- [ ] `cd web && npx tsc -b && npm test && npm run lint` (lint 경고는 기존 수준까지)
- [ ] 390px 폭에서 알림 줄이 가로 스크롤을 만들지 않음 (CSS로 줄바꿈)
