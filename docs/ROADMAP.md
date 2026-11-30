# ROADMAP — AI Fashion Studio

> Draft v0.1 · 2026-11-03 · 일정은 1인 개발 + Codex 협업 기준 추정
>
> **진행 (2026-11-07)**: Phase 0–5 구현 완료 (MVP), 아키텍처 교차 리뷰 반영, Phase 6 일부를 앞당겨 텔레그램 봇(T1·T2, Codex 구현)과 집 서버 배포 추가. 실제 작업 분담: 대부분 Claude Code가 직접 구현 (Codex 코딩은 Plus 한도를 많이 써서 명세가 분명한 단위만: P2-05 색 계산, T1 텔레그램 클라이언트, T2 봇 흐름). 남은 것: 실기기 확인, 내 옷장 모드 실사용, 미니PC 설치

## 1. Phase 요약

| Phase | 목표 | 종료 조건 (Exit) | 추정 |
|---|---|---|---|
| 0 기술 검증 | 모델 선정, 합격선 확정 | PHASE-0-PLAN §7 "모두 합격" + 사용자 승인 | 3주 |
| 1 프로젝트 기반 | 골격, DB, 저장소, 작업 큐, 기본 UI | `docker compose up` → 헬스체크, Modulith 검증 테스트, 빈 화면 9개 라우팅 | 1.5주 |
| 2 의류와 코디 | 업로드, 분석, 옷장, 두 코디 모드 | 캡처 → 확정 분석 → 6개 코디 (두 모드), 정책 테스트 전부 통과 | 2주 |
| 3 이미지 생성 | 모델 프로필, 착장 생성, 품질 평가, 재생성, 예산 | 룩북 1권의 이미지 6+1장 생성, G3 게이트 동작, 예산 차단 테스트 | 2.5주 |
| 4 콘텐츠 제작 | 템플릿, 캐러셀, 릴스, 편집, 다운로드 | MVP 수용 기준 PRD §7의 1, 2, 4, 5 | 2주 |
| 5 안정화 | 오류 처리, 비용 UI, E2E 테스트, UX | PRD §7 전체 + 룩북 5권 연속 생성 성공 | 1.5주 |
| 6 확장 | Instagram API 게시, 예약, 성과, 모델 재사용, BGM, R2 | 별도 PRD | — |

## 2. Codex 작업 단위 (Work Units)

규칙: 작업 1개 = PR 1개, 반나절에서 1일 크기, 파일 소유 범위가 겹치지 않음, 수용 기준은 테스트로 확인할 수 있어야 한다. 형식은 [AGENTS.md](../AGENTS.md) §4.

### Phase 1
| ID | 제목 | 범위 (소유 파일) | 의존 | 수용 기준 |
|---|---|---|---|---|
| P1-01 | 백엔드 골격 | `backend/` Gradle(Kotlin DSL), Boot 4.x, Java 25, Modulith, 패키지 골격 | — | `./gradlew build` 통과, `ApplicationModules.verify()` 테스트 |
| P1-02 | Docker Compose + Postgres + Flyway V1 | `compose.yaml`, `backend/src/main/resources/db/migration/V1__*` | P1-01 | Testcontainers로 마이그레이션 테스트 |
| P1-03 | platform: ID, Money, Clock, ProblemDetail | `platform/` | P1-01 | 단위 테스트 |
| P1-04 | FileStorage 포트 + LocalFileStorage | `platform/storage/` | P1-03 | 경로 탈출 방지 테스트, 원자적 쓰기 (임시 파일 → rename) |
| P1-05 | jobs: 큐, 워커, 리스, 재시도, 멱등성 | `jobs/` | P1-02 | 동시 워커 2개에서 중복 실행 없음, 리스 만료 복구, max_attempts 테스트 |
| P1-06 | jobs: 비용 원장 + 예산 판정 | `jobs/domain/Budget*`, attempts 저장 | P1-05 | 일/월/룩북 상한, reserved 예약, hard cap 테스트 |
| P1-07 | 프론트 골격 | `web/` Vite, React Router, TanStack Query, 토큰 CSS, 9개 라우트, StepBar | — | `pnpm build`, Vitest 1개 |
| P1-08 | OpenAPI 생성 + 타입 공유 | springdoc, `web/src/api/generated` | P1-01, P1-07 | CI에서 스키마 diff 확인 |

### Phase 2
| P2-01 | wardrobe 도메인 + V2 | `wardrobe/domain`, 마이그레이션 | P1-* | 불변식 G1–G3 단위 테스트 |
| P2-02 | 업로드와 전처리 | `wardrobe/application`, `adapter/out/image` | P2-01 | 매직 바이트, 64MP 거부, EXIF 제거 확인, sRGB, 중복 탐지 테스트 (픽스처 이미지) |
| P2-03 | 옷장 API + 화면 S4 | `wardrobe/adapter/in/web`, `web/features/wardrobe` | P2-02 | API 통합 테스트, 필터 UI |
| P2-04 | analysis: GarmentAnalyzer 포트 + 선정 VLM 어댑터 | `analysis/` | P2-01, Phase 0 | 녹화된 응답(fixture)으로 계약 테스트, 스키마 위반 응답 처리 |
| P2-05 | 측정색(k-means Lab) + ΔE00 유틸 | `platform/color` (analysis, quality 공용) | P1-03 | 알려진 색 쌍 ΔE00 값 테스트 (Sharma 2005 테스트 데이터) |
| P2-06 | 분석 확인 화면 S3 + 크롭 UI (S2) | `web/features/new-lookbook`, `analysis-review` | P2-04 | 수정 후 확정 흐름 E2E |
| P2-07 | styling 도메인: Outfit, OutfitSelectionPolicy, WardrobeCapacity | `styling/domain` | P2-01 | P1–P8 규칙별 테스트, 속성 기반 테스트 (임의 ID 주입) |
| P2-08 | OutfitSuggester 어댑터 + 재요청 루프 | `styling/application`, `adapter/out/ai` | P2-07 | 위반 응답 fixture → 1회 재요청 → 제외 |
| P2-09 | 코디 화면 S5 | `web/features/styling` | P2-08 | 승인, 수정, 재제안 |

### Phase 3
| P3-01 | generation 도메인 + V5 | `generation/domain` | P2-* | GA1–GA3, M1–M3 테스트 |
| P3-02 | PromptBuilder + 템플릿 버전 관리 | `generation/domain/PromptBuilder`, `resources/prompts` | P3-01 | 스냅샷 테스트, 금지어 검증 |
| P3-03 | ImageGenerator 포트 + 선정 공급자 어댑터 | `generation/adapter/out/ai` | P3-01, P1-06 | 녹화 응답 계약 테스트, 429/5xx/정책 거부 매핑, 비용 기록 |
| P3-04 | 모델 프로필 흐름 (생성, 후보, 승인) | `generation/application` | P3-03 | 상태 전이 테스트 |
| P3-05 | 착장 생성, 선택, 재생성 Use Case | `generation/application` | P3-04 | 부분 재생성, supersedes, stale 처리 |
| P3-06 | quality: ImageJudge(VLM) + 지표 결합 + 판정 | `quality/` | P2-05, P3-03 | 루브릭 JSON 계약 테스트, 판정 규칙 테스트 |
| P3-07 | 자동 재생성 규칙 (FAIL 1회) | `generation` + 이벤트 | P3-05, P3-06 | 최대 1회만 실행되는지 테스트 |
| P3-08 | 예상 비용 API + 예산 확인 UX | `jobs`, `web` | P1-06 | BLOCKED_BUDGET 흐름 |
| P3-09 | 진행 상태 화면 S6 | `web/features/generation-progress` | P3-05 | 폴링, 후보 비교, 육안 체크리스트 |

### Phase 4
| P4-01 | lookbook 도메인 + 슬라이드 구성 + V6 | `lookbook/` | P3-* | L1–L3 테스트, 자동 CropBox |
| P4-02 | HTML 템플릿 4종 × 2포맷 + 폰트 | `export/adapter/out/templates`, `resources/fonts` | P4-01 | 시각 스냅샷 (픽셀 비교) |
| P4-03 | PlaywrightHtmlRenderer + 렌더 게이트 스크립트 | `export/adapter/out/render` | P4-02 | G4 항목별 실패 케이스 테스트 |
| P4-04 | 캐러셀 Export + JPG + ZIP + 검증 | `export/application` | P4-03 | E1, E2 게이트 |
| P4-05 | ReelTimeline + FfmpegVideoEncoder + ffprobe 검증 | `export/domain`, `adapter/out/video` | P4-03 | 540프레임 정확성, 장면 경계 테스트 |
| P4-06 | 편집기 S7 (미리보기 iframe, 텍스트 편집, 크롭 드래그) | `web/features/lookbook-editor` | P4-01 | 편집 → 해당 슬라이드만 재렌더 (render_hash) |
| P4-07 | 결과 화면 S8 + 이력 S9 + 다운로드 | `web/features/results`, `history` | P4-04, P4-05 | 개별, ZIP, MP4 다운로드 |

### Phase 5
| P5-01 | 오류 메시지 카탈로그 + 재시도 UX | 전체 | — | 실패 시나리오 F-01–F-16 수동 시나리오 통과 |
| P5-02 | 대시보드 S1 + 비용 요약 | `web/features/dashboard`, `/costs` | — | |
| P5-03 | E2E (Playwright, 공급자 fake) | `e2e/` | — | 업로드부터 다운로드까지 |
| P5-04 | 가격표 만료 경고, 로그 마스킹 점검 | `jobs`, `platform` | — | |
| P5-05 | (선택) URL 가져오기 + SSRF 방어 | `wardrobe/adapter/in` | 사용자 승인 | SSRF 테스트 케이스 (사설 IP, 리다이렉트, DNS rebinding) |

## 3. 병렬화 가이드

- Phase 1: `P1-07`(프론트)은 백엔드와 병렬 가능
- Phase 2: `P2-05`, `P2-07`은 서로 독립 → 병렬 가능
- Phase 4: `P4-02`(템플릿)는 Phase 3 진행 중에도 고정 이미지로 먼저 할 수 있다
- 같은 모듈의 `domain`을 동시에 수정하는 작업은 병렬 금지
