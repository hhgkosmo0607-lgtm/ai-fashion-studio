# 입혀 보기 사진: 무료·싼 방법 (2026-11-30, 공식 페이지 기준)

> 사용자 "3번을 무료 또는 가성비로 해결할 방법을 찾아보자" (2026-11-30). 조사 에이전트가 각 공식 페이지·라이선스에서 확인. 확인하지 못한 값은 "미확인"으로 표시.

## 결론
1. **지금 (개인용)**: Codex CLI + GPT Image 2 (ChatGPT Plus, 장당 추가 요금 0)를 기본으로 두고, 한도가 차면 유료 API로 넘긴다
2. **가장 싼 유료 API (옷 여러 벌을 한 번에 넣을 수 있음, 상용 가능)**:
   - OpenAI `gpt-image-2` 1024×1536: low $0.005 · medium $0.041 · high $0.165 (+ 입력 이미지 100만 토큰당 $8) — https://developers.openai.com/api/docs/guides/image-generation
   - Gemini `gemini-3.1-flash-lite-image` 1K: $0.0336 (Batch는 출력 절반) — https://aistudio.google.com/docs/pricing . **Gemini 무료 등급에는 이미지 모델이 없다.** 무료 등급 입력은 사람 검토자가 볼 수 있음, 유료 등급은 학습에 안 씀
   - 월 30장 약 $1–1.5, 300장 약 $10–15 (medium 기준)
3. **오픈소스 입혀 보기 모델은 상용에 거의 못 쓴다**: IDM-VTON·OOTDiffusion·CatVTON·FitDiT 모두 CC BY-NC-SA 4.0 (비상업). Leffa만 MIT 표기 (가중치까지인지 불명확). 전부 옷을 한 번에 1벌씩만 입힌다
4. **이 Mac (M1 8GB)에서 직접 돌리기는 불가** (MPS 지원 문서 없음, 가장 가벼운 CatVTON도 CUDA VRAM 약 8GB)

## 그 밖
- 전용 입혀 보기 API: FASHN $0.075/장 (옷 1벌, 최소 $7.50, 상용 가능 — https://fashn.ai/pricing), fal FASHN 같음, Replicate IDM-VTON 약 $0.024/장 (비상업 전용), Vertex `virtual-try-on-001` (옷 배열 입력, 공식 단가 미확인, 비공식 약 $0.06), Kling (공식 단가 미확인)
- Hugging Face ZeroGPU 무료: 무료 계정 하루 5분 (하루 몇 장), 모델 대부분 비상업, 약관상 언제든 정지 가능 — https://huggingface.co/docs/hub/spaces-zerogpu
- GPU 임대해 Leffa 직접 운영: 장당 약 $0.005–0.014 × 옷 수 + 운영 부담 (RunPod·Modal)

## 순위

| 순위 | 방법 | 장당 | 월 30장 | 상용 | 위험 |
|---|---|---|---|---|---|
| 1 | Codex + GPT Image 2 (Plus) | 0 | 0 | 개인 구독이라 앱 서비스엔 부적합 | 5시간·주간 한도 공유, 1–3분 |
| 2 | Gemini 3.1 flash-lite image (유료) | $0.034 | 약 $1 | 가능 | 옷 세부가 바뀔 수 있음 (충실도 미측정) |
| 3 | gpt-image-2 API (low~medium) | $0.005–0.041 | $0.2–1.5 | 가능 | 예산·비용 기록 필요 (jobs 모듈) |
| 4 | Leffa 직접 운영 | $0.005–0.014 × 옷 수 | 약 $1 + 운영 | MIT 표기 | 운영, 콜드 스타트, 옷 1벌씩 |
| 5 | FASHN | $0.075 × 옷 수 | 약 $7 | 가능 | 옷 1벌씩 |

## 다음 (돈이 드는 결정)
- 옷 충실도는 어느 출처도 수치를 내지 않았다 → **이 앱의 옷 사진으로 직접 비교**해야 한다 (QUALITY-GATES의 레퍼런스 기준)
- 제안: 같은 코디 3개로 gpt-image-2 low·medium, Gemini flash-lite를 각 1장 = 9장, 약 $0.25. 유료 API 키와 결제가 필요하므로 사용자 승인 전에는 하지 않는다
