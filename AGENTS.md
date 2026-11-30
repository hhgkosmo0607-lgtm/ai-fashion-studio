# AGENTS.md — AI Fashion Studio 공통 작업 규칙

Claude Code와 Codex가 함께 따르는 규칙이다. Claude 전용 지침은 [CLAUDE.md](CLAUDE.md)에 있다.

## 1. 현재 단계

- **Phase 0–5 구현 완료, 지금은 운영하며 보강하는 단계** (상태는 docs/PROJECT.md §7). 다음 Phase 착수, 유료 API 호출, 배포는 사용자 승인 후에만 한다.
- 승인 상태는 [docs/PROJECT.md](docs/PROJECT.md) §7에 기록한다. 거기 체크되지 않은 단계는 시작하지 않는다.

## 2. 문서 (Source of Truth)

| 질문 | 문서 |
|---|---|
| 무엇을 만드는가 | docs/PRD.md |
| 구조, 스택, API | docs/ARCHITECTURE.md |
| 도메인 규칙 | docs/DOMAIN-MODEL.md |
| 스키마 | docs/DATABASE.md |
| 생성 파이프라인 | docs/IMAGE-PIPELINE.md |
| 렌더링 | docs/RENDERING-PIPELINE.md |
| 품질 기준 | docs/QUALITY-GATES.md |
| 일정, 작업 단위 | docs/ROADMAP.md |
| 설계 결정 이력 | docs/adr/NNN-title.md |

코드와 문서가 다르면 작업을 멈추고 보고한다. 임의로 한쪽에 맞추지 않는다.

## 3. 역할

- **Claude Code**: 요구사항 분석, 설계, ADR, 작업 단위 정의, 리뷰, 통합, 그리고 작업 단위로 나누기 어려운 구현
- **Codex**: 명세가 분명하고 파일이 겹치지 않는 작업 단위 구현 (`docs/work-units/`), 리뷰 의견 반영, 읽기 전용 교차 리뷰. 2026-11-11부터 Claude와 균형 있게 나눈다 (명세가 분명한 큰 단위 위주). 코딩은 `gpt-6-sol`로, 별도 git worktree에서 실행 (`experiments/reviews/run-codex-unit.sh`). Codex 샌드박스에서는 Docker·Gradle 전체 테스트가 안 되므로 리뷰어가 돌린다
- 범위 확장은 사용자 승인이 필요하다. 작업 중 발견한 다른 문제는 고치지 말고 기록해 보고한다.

## 4. 작업 단위 형식

```
ID: P2-07
제목: styling 도메인 — OutfitSelectionPolicy
범위(소유 파일): backend/src/main/java/com/aifashion/styling/domain/**, 해당 테스트
건드리지 않음: 다른 모듈, 마이그레이션
의존: P2-01
수용 기준:
  - [ ] DOMAIN-MODEL §3 P1–P8 규칙별 실패 테스트
  - [ ] 프레임워크 import 없음 (ArchUnit 테스트)
참고 문서: DOMAIN-MODEL.md §3
```
- 작업 1개 = 브랜치 1개 = PR 1개. 브랜치 이름 `wu/P2-07-selection-policy`
- **같은 파일을 두 작업이 동시에 수정하지 않는다.** 소유 범위 밖을 고쳐야 하면 멈추고 보고한다.

## 5. 아키텍처 규칙 (요약)

1. 기능 모듈: `wardrobe, analysis, styling, generation, quality, lookbook, export, jobs, platform`
2. 모듈 안 계층: `domain` ← `application` ← `adapter.in/out`, `config`
3. `domain`에 Spring, JDBC, Jackson, Playwright import 금지 (ArchUnit으로 검사)
4. 다른 모듈은 `<module>.api` 패키지로만 호출한다. 다른 모듈의 `domain`과 `adapter` 직접 import 금지 (Spring Modulith 검증)
5. 외부 AI API, 렌더러, FFmpeg, 파일 저장소는 `application/port/` 패키지의 인터페이스 뒤에 둔다. 외부 DTO는 어댑터 밖으로 나가지 않는다
6. 인터페이스는 교체 가능성이 실제로 있는 경계에만 만든다. 구현이 하나뿐인 내부 서비스에 인터페이스를 만들지 않는다
7. 애그리거트 간 참조는 ID로만
8. 유료 외부 호출은 반드시 `jobs` 모듈의 작업으로 실행한다 (예산 확인, 비용 기록, 멱등성). 컨트롤러나 Use Case에서 직접 호출 금지

## 6. 코드 규칙

- Java 25 (D-02 승인 후), Spring Boot 4.x, Gradle Kotlin DSL
- 도메인 값 객체는 `record`, 상태는 `enum` 또는 `sealed interface`
- null 반환 대신 `Optional` (조회), 컬렉션은 빈 컬렉션
- 예외: 도메인 위반은 `DomainException(code)`, HTTP 매핑은 `platform.web`에서만
- 시간은 `Clock` 주입. `Instant.now()` 직접 호출 금지
- 로그에 API 키, 업로드 이미지 바이트, 프롬프트 전문을 남기지 않는다 (프롬프트는 DB의 PromptSpec에만)
- 프론트: TypeScript strict, 서버 상태는 TanStack Query, API 타입은 OpenAPI 생성물만 사용
- 주석은 "왜"를 쓴다. 코드를 다시 설명하는 주석은 쓰지 않는다

## 7. 테스트 규칙

| 대상 | 방법 |
|---|---|
| domain | 순수 단위 테스트 (JUnit 5, AssertJ). Spring 컨텍스트 금지 |
| application | 포트를 fake로 대체한 테스트 |
| persistence | Testcontainers PostgreSQL |
| AI 어댑터 | 녹화된 응답 fixture로 계약 테스트. **테스트에서 실제 유료 API 호출 금지** |
| 렌더러 | 고정 입력 → 픽셀 스냅샷 비교 (허용 오차 명시) |
| FFmpeg | 짧은 타임라인으로 ffprobe 사양 검증 |
| 모듈 경계 | `ApplicationModules.of(...).verify()`, ArchUnit |

- 작업 완료 조건: 빌드 통과, 새 코드에 테스트, 기존 테스트 전부 통과, 수용 기준 체크
- 실패하는 테스트를 지우거나 `@Disabled` 처리하지 않는다. 고칠 수 없으면 보고한다

## 8. 커밋과 PR

- 커밋 메시지: `[P2-07] Add OutfitSelectionPolicy with P1–P8 rules`
- PR 본문: 작업 ID, 변경 요약, 수용 기준 체크리스트, 테스트 결과, 남은 문제
- 리뷰: Claude Code가 아키텍처 규칙(§5)과 수용 기준으로 검토한다

## 9. 비밀과 비용

- `.env`는 git에 넣지 않는다. `.env.example`만 커밋
- 실제 API를 호출하는 스크립트나 실험은 사용자 승인 후에만, 예상 비용을 먼저 보고한다
- Phase 0 실험 코드는 `experiments/`에만 둔다. 운영 코드에서 import 금지

## 10. ADR

- 기술 선택, 모듈 경계, 스키마의 큰 변경, 품질 합격선 변경은 ADR로 남긴다
- 형식: `docs/adr/NNN-kebab-title.md` — 상태 (제안/승인/폐기/대체), 맥락, 결정, 대안, 결과
