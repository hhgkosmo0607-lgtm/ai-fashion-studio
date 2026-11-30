# D1 리뷰 의견 (Claude Code, 2026-11-10) — `docs/EXPLAINER.md`를 고쳐 주세요

범위: `docs/EXPLAINER.md` 한 파일. 방향(별도 explainer 모듈, 작성·검증 분리, 코드로 그리는 도식, export 재사용, 9장 고정, 사람 최종 확인)은 좋다.
문제는 **무게**다. 개인 계정에 가끔 올리는 기능인데 은행 감사 수준의 절차가 들어갔다. CLAUDE.md §3 "과도한 추상화 경계"에 맞게 줄인다.
아래에 없는 부분은 그대로 둔다.

## 줄일 것

1. **근거 없는 문장 = 모두 의심** 규칙이 이 사용자에게는 쓸 수 없다. 웹 검색이 없고, 사용자는 섬유 교재를 갖고 있지 않다.
   그러면 모든 문장이 UNSUPPORTED가 되어 매번 문장마다 근거 메모를 써야 한다.
   → 검증의 의미를 정직하게 다시 정의: "작성과 다른 모델(astra)이 독립적으로 점검 + 사용자가 읽고 확인".
   판정은 `OK / CHECK / WRONG` 세 가지 (`SupportedVerdict` 대신). 출처(Source)는 **선택 사항**으로 낮춘다 (사용자가 아는 자료가 있으면 메모).
   - `CHECK`, `WRONG` 문장은 사용자가 [고치기] [삭제] [확인함, 그대로] 중 하나를 골라야 승인 가능. `WRONG`을 그대로 둘 때만 한 번 더 묻는다
   - 근거 메모 필수 규칙, `HumanResolution.evidenceNote` 필수, `USER_CHECKED/LOCAL_AVAILABLE/UNFETCHED` 접근 상태는 삭제
   - 관리법(세탁 등) 문장은 항상 `CHECK` 이상으로 표시 (옷 손상 위험) — 이건 유지
2. **합격선 축소** (§1, §13): 12주제·주장 120개·삽입 오류 40개는 이 규모에 과하다.
   → 시험 3편 (트윌 vs 헤링본, 스웨이드, 발마칸 코트 같은 장르/디테일 1개). Claude Code가 주장별 정답표를 미리 만들고 대조.
   합격: 최종 승인 원고 사실 오류 0건, 검증이 일부러 넣은 오류 4개 중 4개 표시, 사용자 가독성 4점 이상, 렌더 게이트 0건.
   재현성(SVG 해시 10회), 과잉 경고 비율 같은 지표는 SVG 해시 1개 골든 테스트로 대체
3. **테이블 줄이기** (§8): `explainer_revisions`, `explainer_resolutions`, `explainer_ai_requests`, `export_render_cache` 삭제.
   - `explainers` 한 테이블에 `manuscript JSONB`, `manuscript_hash`, `verification JSONB`(검증한 hash 포함), `decisions JSONB`(문장별 사용자 선택), `version` (낙관적 잠금)
   - 검증 결과의 hash가 지금 원고 hash와 다르면 stale. 문장 단위 stale 추적 대신 **바뀐 문장만** decisions에서 지우는 규칙이면 충분
   - 이력은 남기지 않는다 (예전 원고 보존 기능 없음). 완성본은 export 파일로 남는다
   - AI 호출 기록은 이미 `generation_jobs` / `generation_attempts`에 있다. 프롬프트 전문 별도 보관 불필요
   - `explainer_images`는 유지하되 최소 컬럼 (id, explainer_id, slot 1..2, status, storage_key, sha256, job_id, created_at)
   - `bot_explainer_requests`는 유지 (chat_id, explainer_id)
4. **렌더 캐시 삭제** (§7): 캐러셀 렌더는 약 30초, 비용 0. 수정하면 전체를 다시 그린다. `export_render_cache`, 부분 재렌더, 렌더 해시 설계 삭제
5. **텔레그램 축소** (§2): 시작(`/explain 주제`, 캡션 `설명 ...`), 진행 알림, 의심 문장 목록 + 문장마다 [삭제] [확인함] 버튼,
   [이대로 완성], 결과 받기. 문장 **고쳐 쓰기·사진 검수·근거 입력은 웹에서만**. `request_key`, 오래된 버튼 재확인 같은 장치는
   기존 `SizeChartChat` 수준(버튼 data에 id 포함 + 요청 chat 확인)으로 맞춘다
6. **상태 줄이기** (§6): `DRAFT → WRITING → VERIFYING → REVIEW → APPROVED`, 실패는 `FAILED` (마지막 원고 보존), 
   `COMPLETED`(export READY 후 사용자 재확인) 삭제 — 승인 = 내보내기 가능. 내보내기 상태는 export가 갖는다.
   작성이 끝나면 검증 작업을 **자동으로** 이어 등록한다 (사용자가 버튼을 두 번 누를 이유 없음)
7. **콘텐츠별 한도 상한 20%p, 누적 시도 예산** 삭제. jobs의 기존 재시도 상한(2)과 BLOCKED_QUOTA로 충분. 실행 전 예상 한도 표시는 유지
8. **사진**: 기본 0장, 최대 2장 유지. 사진 검수 단계는 "웹에서 보고 [쓰기] [다시 만들기] [빼기]" 한 번으로. 
   generation에 새 api(`EditorialImages`)를 여는 대신, 기존 `ImageGenerator` 포트 재사용이 모듈 경계상 안 되면 그 방식 유지해도 됨 — 판단 근거를 한 줄 적기
9. **작업 단위**(§12): 위 축소에 맞게 다시 나눈다. 목표 6–7개. 웹 화면은 1개(작성·검토·승인·내보내기 한 페이지) + 홈에 진입 버튼

## 고칠 것 (사실 관계)

10. 이미지 시간 제한, 한도 30분 자동 재개, SIZE-CHART 상태 목록 같은 **이 기능과 무관한 문서 차이**는 §11에서 빼라.
    리뷰어가 해당 문서를 이미 고쳤거나 고친다 (EXPLAINER.md는 F11 설계만 다룬다)
11. 직조 행렬: 평직 1/1, 2/2 능직(우상향), 5매 주자(이동수 2), 2/2 능직 기반 헤링본(일정 폭마다 방향 반전)은 섬유 교과서의
    표준 정의다. "근거 확보 전 선택 불가" 대신 **이 4개를 골든 fixture로 바로 등록**하고, 사용자가 첫 시험에서 그림을 눈으로 확인하는 것으로 충분

## 결과

- 문서 길이는 지금의 절반 정도면 충분하다
- 요약에: 무엇을 뺐는지, 남긴 것 중 확신 없는 부분
