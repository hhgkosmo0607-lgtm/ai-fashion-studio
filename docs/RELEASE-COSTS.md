# 앱 배포 비용 (2026-11-30, 공식 페이지 기준)

> 사용자 "어플 배포하는데 얼마나 드는지 알아와줘" (2026-11-30). 조사 에이전트가 각 공식 페이지에서 확인. 환율 1 USD ≈ 1,335원 (KB국민은행 KBthink 2026-11-16 주간 환율 글, https://kbthink.com/investment/fx/weekly/261116.html).

## 시나리오별 첫해 비용

| 시나리오 | 1회 | 매년 (스토어) | 서버 + AI (매년) | 첫해 합계 |
|---|---|---|---|---|
| A. 나만 쓰기: 안드로이드 APK 직접 설치 + iPhone 무료 서명 (7일마다 다시 설치) | $0 | $0 | $1 (Oracle 무료) ~ $85 (Lightsail 1GB) | 약 0.1만 ~ 11만 원 |
| B. 나만 쓰기: iPhone TestFlight·정식 서명 | $0 | $99 (Apple) | $1 ~ $85 | 약 13만 ~ 25만 원 |
| C. 스토어 공개 (App Store + Google Play) | $25 (Google) | $99 (Apple) | $1 ~ $85 | 약 17만 ~ 28만 원 |

- 빌드는 Expo EAS 무료 (iOS·안드로이드 각 15회) 또는 이 Mac에서 직접 (0원, Xcode·안드로이드 SDK 설치 필요)
- 2년째부터 C는 Google $25가 빠지고 Apple $99만 매년

## 항목

- **Apple Developer Program**: 연 $99 (원화는 등록할 때 표시, 공식 페이지엔 없음) — https://developer.apple.com/programs/enroll/ . 개인 면제 없음. 개인 등록은 실명이 판매자 이름으로 표시. 무료 Apple 계정은 Xcode로 내 기기 설치만: 기기 3대, 앱 3개, **7일 뒤 만료** — https://developer.apple.com/support/compare-memberships/ . TestFlight는 유료 멤버십 기능, 빌드 90일, 내부 테스터 100명
- **Google Play**: 등록비 $25 1회 — https://support.google.com/googleplay/android-developer/answer/6112435 . **새 개인 계정은 출시 전에 비공개 테스트 12명이 14일 연속 참여** — https://support.google.com/googleplay/android-developer/answer/14151465 (테스터 모으기가 가장 큰 일정 위험). APK 직접 설치는 0원
- **Expo EAS**: Free $0 (빌드 iOS 15·안드로이드 15, 업데이트 월 사용자 1,000명), Starter $19/월, Production $199/월 — https://expo.dev/pricing . 로컬 빌드 `eas build --local`은 macOS·Linux
- **수수료** (앱에서 팔 때만): Apple 소규모 15% (그 밖 30%), Google 첫 100만 달러 15%; 한국 Apple 제3자 결제 26%
- **서버** (스토어와 별개): Oracle Always Free 0원 (2 OCPU·12GB, 7일 동안 사용률이 낮으면 회수될 수 있음, PostgreSQL 직접 설치), Hetzner CPX02 €5.49/월 + VAT, AWS Lightsail 1GB $7/월, Fly.io 1GB $6.70/월 + Postgres $4/월~, Render 무료는 잠들고 무료 DB가 30일 뒤 만료 (운영엔 부적합)
- **AI (OpenAI API, 100만 토큰당)**: gpt-5-mini 입력 $0.25·출력 $2.00, gpt-5-nano $0.05·$0.40 — https://developers.openai.com/api/docs/pricing . 하루 2회 (입력 2천·출력 500 토큰) 기준 mini 월 약 $0.09. **이미지 입력 (옷 사진 분석)과 이미지 생성은 단가가 달라 아직 미조사.** 규칙 엔진으로 코디를 만들면 AI는 옷을 등록할 때 사진 분석에만 쓴다 (STYLE-RULES §1)
- **날씨**: Open-Meteo 무료 API는 비상업 전용. 유료 앱이면 유료 플랜 또는 기상청 단기예보 (공공누리 1유형) — [style-rules/research/open-source.md](style-rules/research/open-source.md)
