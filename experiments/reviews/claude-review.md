# Claude Code 자체 리뷰 (2026-11-05)

기준: ARCHITECTURE §3.1, §3.1.1, AGENTS §5. 코덱스 리뷰와 독립적으로 작성.

## 위반 (고칠 것)

| # | 심각도 | 위치 | 규칙 | 내용 | 고치는 방법 |
|---|---|---|---|---|---|
| C1 | 높음 | generation/application/GenerationService (552줄) | §3.1.1-3 단일 책임, §3.1-2 "Use Case 1개 = 의도 1개" | 모델 생성, 코디 생성, 재생성, 선택, 품질 검사 후처리, 화면 조회, 파일 복사를 한 클래스가 모두 함 | 의도별 Use Case로 분리: 모델 고르기 / 사진 만들기 / 사진 검사 / 사진 고르기 / 조회 |
| C2 | 높음 | export/application/ExportService (421줄) | 같은 규칙 | 슬라이드 구성, 편집, 미리보기, 캐러셀 렌더, 릴스 렌더, JPEG 인코딩, ZIP | 슬라이드 구성·편집 / 캐러셀 내보내기 / 릴스 내보내기로 분리, JPEG·ZIP은 어댑터로 |
| C3 | 중간 | analysis·generation·export·quality application | §3.1-2 application은 Spring 최소 의존, I/O는 포트 뒤 | application이 `ImageIO`, `java.nio.file`, Jackson을 직접 씀 (색 측정, 작업 입력 JSON, 파일 복사) | 색 측정은 `ColorMetrics` 포트(설계에 있던 것), 작업 입력은 작은 값 객체 + 어댑터 직렬화, 파일 작업은 `FileStorage`/작업 폴더 포트로 |
| C4 | 중간 | generation: `selectExclusively` | §3.1.1-1 풍부한 도메인 | "코디마다 선택은 1장" 규칙(GA1)이 서비스 루프에 있음 | 도메인 서비스 `AssetSelection`으로 이동, 테스트 |
| C5 | 중간 | ImageGenerator | §3.1.1-5 리스코프 | 모든 구현체에 돌리는 계약 테스트가 없음 (오류 유형 매핑) | 가짜 codex 실행 파일로 CodexImageGenerator 계약 테스트: 한도, 시간 초과, 거부, 이미지 없음 |
| C6 | 낮음 | 저장소 | §3.1 "Spring Data 인터페이스를 포트로" (ADR-002) | 실제로는 포트 인터페이스 + JdbcClient 구현으로 만듦 | 코드 유지 (도메인에 어노테이션을 넣지 않으려는 선택) → 문서(ADR)를 실제에 맞게 고침 |
| C7 | 낮음 | */domain → */api | 의존 방향 | 도메인이 같은 모듈의 api 패키지 enum을 씀 (JobType, GarmentCategory 등) | 모듈 안이라 허용 범위. 문서에 명시 |

## 잘 지켜진 것
- domain에 Spring, JDBC, Jackson 없음 (ArchUnit으로 강제), 시간은 Clock 주입
- 모듈 경계: 다른 모듈은 api로만 (Modulith verify 통과), jobs는 기능 모듈을 모름 (JobHandler SPI)
- 값 객체 생성 시 검증: Money, StorageKey, CropBox, ReelTimeline, ColorSpec, PaletteColor, JobRequest
- 상태 전이는 엔티티 메서드 안: GenerationJob, Lookbook(L1 표), StylingRequest/Outfit(O2), GarmentAnalysis, Garment
- 포트는 교체 경계에만: GarmentAnalyzer, OutfitSuggester, ImageGenerator, ImageJudge, FileStorage, HtmlRenderer, VideoEncoder
