# EX-07 — 정보 콘텐츠 웹 화면 (Codex 작업 단위)

설계: [EXPLAINER.md](../EXPLAINER.md) §2(웹 흐름), §5(검증과 사용자 확인). 백엔드 API는 이미 있다:
`backend/src/main/java/com/aifashion/explainer/adapter/in/web/ExplainerController.java` 와 `explainer/api/ExplainerView.java`, `ManuscriptView.java` 를 읽고 그 모양대로 쓴다.
기존 화면 스타일·패턴은 `web/src/features/wardrobe/` (특히 `SizeChartPanel.tsx`), `web/src/features/lookbook-editor/`, `web/src/api/client.ts` 를 따른다 (TanStack Query, CSS modules, `ui.module.css`).

## 범위
- 신규 `web/src/features/explainer/ExplainerListPage.tsx` (+ css): 최근 목록 (주제, 상태 한글, 날짜) + 새로 만들기 폼 (주제 입력, 선택: 내 옷장에서 옷 고르기 — `/garments` 목록에서 확정된 옷), [원고 작성] → `POST /explainers {topic, garmentId, write:true}`
- 신규 `web/src/features/explainer/ExplainerPage.tsx` (+ css): 한 화면에서
  - 상태 표시: WRITING "원고를 쓰는 중 (1–2분)", VERIFYING "다른 AI가 사실을 확인하는 중", FAILED + 실패 이유 + [다시 쓰기]. WRITING/VERIFYING 동안 3초마다 새로고침
  - REVIEW/APPROVED: 장마다 카드 (번호, 종류 한글, 제목, 문장들, 표/단계/직조 이름). 항목마다 검증 배지 OK(표시 안 함) / CHECK "확인 필요" / WRONG "틀림" + 이유 + 수정 제안
  - 결정이 필요한 항목(`pending`)은 버튼: [고치기] (그 자리에서 입력칸 → 저장하면 `PUT /explainers/{id}/manuscript` 에 수정한 원고 전체), [삭제] (문장만), [확인함, 그대로] → `POST /decisions`. WRONG을 그대로 두면 확인 대화상자
  - 제목·문장은 언제든 고칠 수 있다 (고쳐도 AI 호출 없음 안내). `stale` 이면 "검증 이후 바뀐 곳이 있어요" + [다시 검증] (`POST /verify`, 예상 한도 약 2–3% 안내)
  - 남은 항목 수 표시, 0개면 [이대로 완성] (`POST /approve`, WRONG 그대로가 있으면 confirmWrong:true 로 한 번 더 물어서)
  - APPROVED: [캐러셀 만들기] [릴스 만들기] 버튼은 `POST /explainers/{id}/exports {kind}` 를 부르되, 이 API는 다른 단위(EX-05)에서 생기므로 404면 "곧 지원" 안내로 처리
- `web/src/app/routes.tsx`: `/explainers`, `/explainers/:id` 추가. `routes.test.tsx` 의 화면 수 기대값 갱신
- `web/src/app/Layout.tsx` (또는 홈/내비게이션이 있는 곳): "옷 정보" 진입 링크
- `web/src/api/client.ts`: `ExplainerView` 타입은 `schema.d.ts` 생성이 리뷰어 몫이라, 이번엔 `features/explainer/types.ts` 에 백엔드 record와 같은 모양의 로컬 타입을 둔다 (나중에 생성 타입으로 교체)
- `web/src/api/errors.ts`: `EXPLAINER_TOPIC`, `EXPLAINER_CHOICE`, `EXPLAINER_INVALID_MANUSCRIPT`, `EXPLAINER_PENDING_ITEMS`, `EXPLAINER_CONFIRM_WRONG`, `EXPLAINER_NOT_APPROVED` 한국어 문구
- 테스트: `ExplainerPage.test.tsx` (fetch 가짜, `SizeChartPanel.test.tsx` 방식): CHECK 항목에 [확인함] → decisions 호출 본문, pending 0이면 [이대로 완성] 활성, 문장 고치기 → PUT 본문에 바뀐 문장, WRITING이면 진행 안내

## 종류 한글 이름
COVER 표지, DEFINITION 정의, DIAGRAM 도식, COMPARISON 비교, PHOTO 사진, CARE 관리법, STYLING_TIP 코디 팁, ORIGIN 유래, MYTH 오해와 사실, CHECKLIST 체크리스트, GLOSSARY 용어, SUMMARY 요약

## 수용 기준
- [ ] `cd web && npx tsc -b && npm test && npm run lint` (lint 경고는 기존 수준까지 허용)
- 모바일 폭(390px)에서 가로 스크롤 없음 (CSS로 보장)
