# T2 리뷰 의견 (Claude Code, 2026-11-07) — 모두 고쳐 주세요

범위는 T2와 같음 (messenger 모듈 + V8 + application.yaml). 다른 모듈은 수정 금지.
예외: `platform/storage/WorkArea.java`에 메서드 하나 추가 허용 (아래 4번).

1. **[높음] 일시 오류로 세션이 죽음** — `MessengerService.tick()`이 모든 RuntimeException에서 세션을 FAILED로 만든다.
   텔레그램 네트워크 오류(`MessengerException.retryable()`), 낙관적 잠금 충돌(`org.springframework.dao.OptimisticLockingFailureException`),
   일시적 DB 오류(`org.springframework.dao.TransientDataAccessException`)는 **세션을 그대로 두고 다음 tick에 다시** 시도.
   그 밖의 예외만 FAILED + 알림. 로그는 `org.slf4j.Logger`로 (사진 바이트, 토큰 금지)

2. **[높음] 독이 든 메시지 무한 반복** — `TelegramPoller.loop()`은 `onIncoming`이 예외를 던지면 offset을 저장하지 않아 같은
   메시지를 영원히 다시 받는다. 메시지마다 try/catch로 감싸고, 실패해도 offset은 넘기고(로그 남김), 가능하면 사용자에게
   "사진을 처리하지 못했어요" 알림

3. **[중간] 확인 모드 마지막 확인 누락** — 설계 §4: 확인 모드에서는 모든 코디에 사진이 선택돼 있어도 슬라이드 구성 전에
   미리보기 앨범 + [이대로 완성] [n번 다시]를 물어야 한다. 지금은 선택 없는 코디가 있을 때만 묻는다.
   `BotSession`에 "최종 승인됨" 여부를 명시적인 필드(`finalApproved`, V8 컬럼)로 두고 Autopilot이 그것을 보도록.
   [n번 다시] 버튼은 코디마다 하나씩 (최대 6개, 두 줄로)

4. **[중간] application 계층의 파일 처리** — `MessengerService.copy()`가 `java.nio.file.Files`로 직접 복사한다
   (프로젝트 규칙: 파일 작업은 `platform.storage.WorkArea`). `WorkArea`에
   `public Path save(InputStream in, Path target)`를 추가해서 쓰고, MessengerService에서 `java.nio.file.Files` import를 없앨 것

5. **[중간] 포트 위치** — `BotSessionRepository`를 `messenger.application.port` 패키지로 옮길 것 (다른 모듈과 같은 규칙)

6. **[중간] 결과 일부만 전달된 경우** — `deliver()`가 앨범을 보낸 뒤 실패하면 다음 tick에 앨범을 또 보낸다.
   `BotSession`에 전달 단계(`deliveredParts`: ALBUM, FILES, VIDEO 중 끝난 것)를 저장하고 끝난 부분은 건너뛸 것 (V8 컬럼)

7. **[낮음] 코드 스타일** — 프로젝트 규칙(AGENTS.md §6, 기존 코드 참고): 한 줄 if 금지, 모든 블록에 중괄호와 줄바꿈,
   `{ return; }` 같은 한 줄 블록 금지, 클래스마다 짧은 javadoc(왜 존재하는지). messenger 모듈 전체 파일에 적용

테스트 추가:
  - [ ] tick: 재시도 가능한 MessengerException → 세션 유지, 다음 tick에 진행
  - [ ] poller: onIncoming 예외 → offset 증가
  - [ ] 확인 모드: 전부 선택됨 → 최종 확인 질문, [이대로 완성] → 슬라이드 구성
  - [ ] deliver: 두 번째 단계에서 실패 → 다음 tick에 앨범을 다시 보내지 않음
  - [ ] `./gradlew test --offline --tests "com.aifashion.messenger.*" --tests "com.aifashion.ArchitectureTests"` (Docker 필요한 테스트는 컴파일만)
