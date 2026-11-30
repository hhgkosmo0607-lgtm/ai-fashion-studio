ID: T1
제목: messenger 어댑터 — TelegramClient (Bot API HTTP)
담당: Codex (gpt-6-sol) · 리뷰: Claude Code
설계: docs/TELEGRAM-BOT.md

범위(소유 파일):
  backend/src/main/java/com/aifashion/messenger/adapter/out/telegram/**
  backend/src/test/java/com/aifashion/messenger/adapter/out/telegram/**
건드리지 않음: 그 밖의 모든 파일. 특히 port(MessengerGateway, MessengerException)는 이미 있으니 수정하지 말 것. build.gradle.kts에 의존성 추가 금지 (java.net.http + 이미 있는 Jackson 3 `tools.jackson.databind.json.JsonMapper` 사용)

만들 것:
  - `TelegramClient implements MessengerGateway` (public class, @Component 아님. 빈 연결은 T2의 config가 함)
    생성자: TelegramClient(String baseUrl, String token, JsonMapper json, HttpClient http)
      - baseUrl 기본값은 "https://api.telegram.org" (테스트는 가짜 서버 주소를 넣음)
      - 요청 URL: {baseUrl}/bot{token}/{method}, 파일 다운로드: {baseUrl}/file/bot{token}/{file_path}
  - 메서드별 Bot API:
      poll → getUpdates (offset = 주어진 offset + 1, timeout = wait 초, allowed_updates = ["message","callback_query"]).
             HTTP 타임아웃은 wait + 10초. message.photo는 가장 큰 사진의 file_id, message.document는 file_id + mime_type,
             callback_query는 id, data, message.chat.id. text와 caption을 구분해 Incoming에 담는다
      sendText → sendMessage (buttons가 있으면 reply_markup.inline_keyboard, callback_data는 64바이트 이하 확인)
      sendPhotos → 1장이면 sendPhoto, 2–10장이면 sendMediaGroup(type=photo, attach://), multipart/form-data
      sendDocuments → 1장 sendDocument, 2–10장 sendMediaGroup(type=document)
      sendVideo → sendVideo (supports_streaming=true)
      download → getFile 후 file_path 다운로드 (20MB 넘으면 MessengerException, 재시도 불가)
      answerButton → answerCallbackQuery
  - 사진/파일이 10개를 넘으면 IllegalArgumentException
  - 오류 처리: Bot API 응답 {"ok":false,"error_code":..,"description":..,"parameters":{"retry_after":n}}
      429 → MessengerException(retryable=true, retryAfter=n초), 5xx·네트워크 오류 → retryable=true, 4xx → retryable=false
  - **보안: 토큰이 들어간 URL을 예외 메시지, 로그 어디에도 넣지 않는다.** 메시지에는 method 이름과 description만
  - multipart 본문은 직접 만든다 (boundary, 파일명, Content-Type: image/jpeg|image/png|video/mp4|application/zip 등 확장자로 추정)

수용 기준 (테스트, 실제 텔레그램 호출 금지):
  - [ ] JDK `com.sun.net.httpserver.HttpServer`로 가짜 Bot API를 띄워 각 메서드의 요청 경로·필드를 검증
  - [ ] getUpdates 응답(사진, 문서, 텍스트, 캡션 있는 사진, 버튼)을 Incoming으로 정확히 변환
  - [ ] sendMediaGroup multipart에 파일 n개와 media JSON(attach://name, 첫 항목에만 caption)이 들어감
  - [ ] 429 → retryable + retryAfter, 400 → not retryable, 서버 다운 → retryable
  - [ ] 어떤 예외 메시지에도 토큰 문자열이 없음 (가짜 토큰 "123:SECRET"로 확인)
  - [ ] `cd backend && ./gradlew test --offline --tests "com.aifashion.messenger.adapter.out.telegram.*" --tests "com.aifashion.ArchitectureTests"` 통과

코드 규칙: AGENTS.md §6 (탭 들여쓰기, Spring Java Format 스타일, "왜"만 짧게 주석)
