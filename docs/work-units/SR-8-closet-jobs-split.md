# SR-8 — `ClosetJobs` 나누기: 엔진 갈래를 따로 (작업자 단위, 동작 그대로)

근거: [REVIEW-ARCH-2026-11-30.md](../REVIEW-ARCH-2026-11-30.md) 기준 (클래스 약 400줄 넘으면 책임을 나눈다). SR-4·SR-6·SR-7이 엔진 갈래를 하나씩 더해 `styling/application/ClosetJobs.java`가 428줄이 됐다. 2026-11-30 사용자 "계속".

## 할 것 (동작·문구·로그·설정 그대로)
- 새 `styling/application/ClosetRules.java` (`@Component`, 패키지 범위): 엔진으로 코디 세트를 만드는 세 갈래 — 오늘 코디 (`byRules`), 살 만한 것 (`pickByRules`), 코디 짜기 — 와 엔진 결과를 `ClosetLook`으로 바꾸는 도우미 (`look(...)`, 슬롯·제목·색), 상황 낱말 읽기 (`occasion(notes)`)를 옮긴다. 각 갈래는 "만든 코디 목록 + 알림" 또는 비어 있음 (AI로 넘김)을 돌려준다
- `ClosetJobs`는 작업 처리 (상태 확인, 설정에 따라 `ClosetRules` 먼저, 비면 AI 경로, 정책 검사, 저장 commit)만. 설정 세 개 (`today-engine`, `pick-engine`, `request-engine`)를 읽는 곳은 한곳
- 저장과 `JobOutcome` 만들기는 `ClosetJobs`에 남긴다 (트랜잭션 경계가 바뀌지 않게)
- 목표: `ClosetJobs` 250줄 이하, `ClosetRules` 300줄 이하. 공개 API·클래스 이름 바깥 영향 없음

## 범위
- `backend/src/main/java/com/aifashion/styling/application/ClosetJobs.java`
- 새 `backend/src/main/java/com/aifashion/styling/application/ClosetRules.java`
- 테스트는 고치지 않는 것이 목표. 패키지 범위 메서드를 직접 부르는 테스트가 있으면 그 호출만 새 클래스로 바꾼다 (기대값은 그대로)

CHECK: cd backend && ./gradlew test --tests '*Closet*' --tests '*engine*' --tests '*buy*' --tests '*ArchitectureTests' --tests '*ModularityTests'

## 하지 않는 것
- 동작·문구·설정 이름 변경, 엔진·도메인 변경
