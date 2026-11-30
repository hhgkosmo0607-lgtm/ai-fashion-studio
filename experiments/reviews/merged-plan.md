# 아키텍처 리뷰 통합 (Claude + Codex, 2026-11-05)

원본: [claude-review.md](claude-review.md), [codex-review.md](codex-review.md) (Codex gpt-6-astra, 읽기 전용, 5시간 한도 약 12%)

## 고친다

| # | 출처 | 문제 | 수정 |
|---|---|---|---|
| F1 | Codex 1 | 코디 추천 재요청 시 첫 호출 비용 기록이 사라짐 | 작업 결과가 호출 기록 여러 개를 담는다. `generation_attempts`에 `call_no` 추가 (V7) |
| F2 | Codex 2, 5 | 결과 저장과 작업 완료가 다른 트랜잭션 → 중간에 죽으면 중복 생성, 만료된 lease의 결과도 반영 | 핸들러는 "반영할 변경"을 돌려주고, 워커가 lease를 확인한 같은 트랜잭션 안에서 반영 + 비용 기록 + 완료 처리. export READY와 lookbook EXPORTED도 같은 트랜잭션 |
| F3 | Codex 3 | 코디를 고친 뒤에도 예전 사진이 선택된 채로 쓰임 | styling이 `OutfitRevised` 이벤트 발행 → generation이 예전 사진을 stale 처리하고 선택 해제. 조회와 슬라이드 구성은 현재 revision 사진만 인정 |
| F4 | Codex 4 | 코덱스 기본 폴더에서 "가장 최근 이미지"를 가져와 다른 실행의 이미지가 섞일 수 있음 | 실행의 thread id 폴더에서만 복구, 애매하면 실패 |
| F5 | Codex 6, Claude C1·C2 | GenerationService(552줄), ExportService(421줄)가 여러 의도를 담음 | 의도별 Use Case로 분리 |
| F6 | Codex 7·8, Claude C3 | application이 파일 복사, ImageIO, Jackson, Mustache를 직접 사용 | 포트 뒤로: 작업 폴더(`Workspace`), 색 측정(`ColorMetrics`), 템플릿(`SlideTemplate`), JPEG·ZIP(`CarouselPackager`). 작업 입력은 Map으로 받아 jobs 모듈이 직렬화 |
| F7 | Codex 9 | 스케줄링·빈 구성이 application에 있음 | 스케줄 트리거는 `adapter.in.scheduling`, 핸들러 등록은 `config` |
| F8 | Codex 10·11, Claude C4 | 슬라이드 편집 규칙, export 상태 전이, "코디마다 선택 1장" 규칙이 서비스에 있음 | `Slide.editText()`, `MediaExport` 전이 검사, 도메인 서비스 `AssetSelection` |
| F9 | Codex 12·13 | 좌표 리스트 검증 없음, 중첩 컬렉션 변경 가능 | `NormalizedBox` 값 객체, 깊은 복사 |
| F10 | Codex 16, Claude C5 | 생성기 오류 계약이 문서와 다르고 계약 테스트가 없음 | 계약에 PERMANENT(잘못된 요청) 추가, 가짜 codex 실행 파일로 계약 테스트 |

## 고치지 않고 문서를 맞춘다

| # | 출처 | 판단 |
|---|---|---|
| D1 | Codex 15, Claude C6 | 저장소: Spring Data 대신 포트 + JdbcClient. 도메인을 어노테이션 없이 유지하고, 큐는 `SKIP LOCKED`·`ON CONFLICT`가 필요해서 선택한 것 → ADR-002 개정 |
| D2 | Codex 14 | `JobType` enum: DB CHECK 제약과 짝을 이루는 닫힌 목록이 의도. 작업 추가 = enum 값 + 마이그레이션 + 핸들러. OCP 예외로 문서화 |
| D3 | Claude C7 | domain이 같은 모듈의 api enum 사용: 모듈 안 의존이라 허용, 문서에 명시 |
