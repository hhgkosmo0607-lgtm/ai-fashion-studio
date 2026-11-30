# TELEGRAM BOT — 밖에서 요청하고 결과 받기

> v1 · 2026-11-07 · 사용자 결정: "폰으로 밖에서 요청하면 집 컴퓨터가 돌리고 결과를 폰으로" → 텔레그램 봇 (PRD 범위 변경, 사용자 승인)
> 설계: Claude Code · 구현: Codex (작업 단위 T1, T2) · 리뷰: Claude Code

## 1. 사용자 흐름

```
폰 (텔레그램)                          집 컴퓨터 (앱 서버 + 봇)
───────────────                        ──────────────────────────
옷 사진 전송 (캡션: "출근룩 위주")  ─►  사진 저장 → 룩북 생성 → 분석
                                  ◄─  "접수했어요. 약 40분 걸려요"
                                      분석 → 코디 6개 → 모델 → 사진 7장 → 검사
                                  ◄─  진행 알림 (단계가 바뀔 때만)
                                  ◄─  [확인 모드] 버튼 질문 (모델 1/2, 코디 승인 …)
                                      슬라이드 → 캐러셀 → 릴스
                                  ◄─  사진 9장 앨범 + 원본 9장(파일) + 릴스 영상
```

- **자동 모드 (기본)**: 사진만 보내면 끝까지 AI가 고른다. 중간 질문 없음
- **확인 모드**: 분석 결과, 코디 6개, 모델, 완성 사진을 버튼으로 확인 (`/mode confirm`)

## 2. 명령

| 입력 | 동작 |
|---|---|
| 사진 (캡션 선택) | 새 룩북 시작. 캡션은 코디 요청 메모 |
| `/start` | 인사 + 내 chat id 표시 (허용 목록 설정용) |
| `/status` | 진행 중인 룩북의 단계, ChatGPT 한도 사용률 |
| `/mode auto` · `/mode confirm` | 기본 모드 변경 |
| `/cancel` | 진행 중인 룩북 중단 (진행 중인 AI 호출은 끝까지 감) |
| `/post` · `/post 주제` (`/글`) | 옷 정보 글을 묻지 않고 만들어 보낸다. 주제가 없으면 주제 풀에서 다음 것 ([TRACKS.md](TRACKS.md) §7). 규칙으로 못 끝낸 글은 항목 버튼으로 정한 뒤 [이대로 완성] |
| `/explain 주제` | 옷 정보 글을 쓰고, 확인할 항목을 버튼으로 묻는다 ([EXPLAINER.md](EXPLAINER.md)) |

글이 전달된 뒤에는 [캐러셀 게시]·[릴스 게시] 버튼이 붙는다 (인스타그램이 설정된 경우). 결과는 같은 대화로 알린다.
| 사진 + 캡션 `옷장 ...` | 룩북 없이 내 옷장에만 넣기 (내 옷으로) |
| 사진 + 캡션 `사이즈 M` | 사이즈표: 마지막으로 보낸 옷에 붙여 치수 저장. 사이즈를 안 적으면 버튼으로 묻는다 → [SIZE-CHART.md](SIZE-CHART.md) |
| 버튼 | 확인 모드 질문에 대한 답 |

## 3. 구조 (Clean Architecture)

새 모듈 `messenger`. 다른 모듈은 각 모듈의 `api` 명령 인터페이스로만 부른다.

```
messenger
├── domain       BotSession(애그리거트), Stage, Mode, Autopilot(다음 행동 결정, 순수 함수), Action(sealed), LookbookSnapshot
├── application  MessengerService(라우터), LookbookChat·SizeChartChat·ExplainerChat(대화별), TelegramInbox(받기·offset), port/MessengerGateway, port/BotSessionRepository
├── adapter.in   scheduling/TelegramPoller (백그라운드 반복 → TelegramInbox.pollOnce)
├── adapter.out  telegram/TelegramClient (MessengerGateway 구현, Bot API HTTP), persistence/JdbcBotSessionRepository
└── config       MessengerProperties (토큰, 허용 chat id), 빈 연결
```

- **Autopilot (domain, 핵심)**: `decide(BotSession, LookbookSnapshot) → Action`. 지금 상태를 보고 다음 행동 하나를 고른다. 외부 호출 없음 → 모든 분기를 단위 테스트
- **tick**: 10초마다 진행 중인 세션마다 스냅샷을 만들고 `decide` → 행동 실행 → 세션 저장. 이미지 생성은 기존 작업 큐가 하고, 봇은 상태를 지켜보다가 다음 단계를 누른다
- **포트 `MessengerGateway`**: 텔레그램 말고 다른 메신저로 바꿀 수 있는 경계. 텔레그램 DTO는 어댑터 밖으로 나가지 않는다

## 4. Autopilot 결정 표

| 상태 (스냅샷) | 자동 모드 | 확인 모드 |
|---|---|---|
| 분석 PENDING | 기다림 | 기다림 |
| 분석 DRAFT | 그대로 확정 | 요약 + [확정] [다시 분석] |
| 분석 FAILED / 작업 실패 | 다시 분석 1회, 또 실패하면 FAILED 알림 | 같음 |
| 확정됨, 코디 없음 | 코디 시작 (AI 자유, 캡션 메모) | 같음 |
| 코디 SUGGESTING | 기다림 | 기다림 |
| 코디 PROPOSED | 전부 승인 | 6개 요약 + [승인] [다시 추천] |
| 승인됨, 모델 없음 | 모델 후보 만들기 | 같음 |
| 모델 후보 2장 도착 | 1번 승인 | 후보 사진 + [1] [2] |
| 모델 준비, 사진 없음 | 사진 만들기 | 같음 |
| GENERATING | 기다림 (사진이 나올 때마다 "n/7") | 같음 |
| REVIEW, 선택 없는 코디 있음 | 가장 최근 사진 선택 (FAIL이라도) | 미리보기 앨범 + [이대로 완성] [n번 다시] |
| REVIEW, 전부 선택됨 | 슬라이드 구성 | 미리보기 앨범 + [이대로 완성] |
| COMPOSED | 캐러셀과 릴스 요청 | 같음 |
| 둘 다 READY | 결과 보내기 → DELIVERED | 같음 |
| 작업이 BLOCKED_QUOTA | "ChatGPT 한도. 풀리면 자동으로 이어요" 1회 알림, 기다림 | 같음 |
| 작업 FAILED (재시도 끝) | FAILED 알림, 세션 종료 | 같음 |

같은 알림은 한 번만 보낸다 (세션에 마지막 알림 키 저장).

## 5. 결과 전달

텔레그램은 사진을 압축하므로 두 가지로 보낸다.
1. **앨범** (`sendMediaGroup`, 사진 9장): 바로 보고 인스타그램 공유
2. **원본 파일 9장** (`sendMediaGroup`, document): 화질 그대로 저장
3. **릴스** (`sendVideo`, 18초 MP4, 약 1MB)

## 6. 보안과 비밀

- 봇 토큰은 환경변수 `TELEGRAM_BOT_TOKEN`. 로그와 예외 메시지에 토큰(=요청 URL)을 남기지 않는다
- **허용 chat id 목록** `TELEGRAM_ALLOWED_CHAT_IDS`. 목록 밖의 채팅은 `/start`에 chat id만 알려 주고 나머지는 무시
- 집 네트워크를 열지 않는다: 컴퓨터가 텔레그램에 접속해 가져오는 방식 (long polling)
- 사진과 결과물은 텔레그램 서버를 거친다 (사용자 안내 완료)

## 7. 데이터 (V8)

- `bot_sessions`: id, chat_id, lookbook_id, garment_id, mode, stage, notes, last_notice, pending_question, analysis_retries (0~1), final_approved (확인 모드 마지막 승인), delivered_parts (ALBUM·FILES·VIDEO 중 보낸 것), failure, created_at, updated_at, version
- `bot_state`: key/value (텔레그램 update offset)

## 8. 작업 단위

- **T1 (Codex)**: `TelegramClient` — Bot API HTTP 어댑터 + 가짜 Bot API 서버로 계약 테스트 → [work-units/T1-telegram-client.md](work-units/T1-telegram-client.md)
- **T2 (Codex)**: messenger 도메인(Autopilot), 애플리케이션, 저장소, 폴러, 마이그레이션 → [work-units/T2-messenger-flow.md](work-units/T2-messenger-flow.md)
- **Claude**: 포트와 모듈 명령 API(경계), 리뷰, 통합
