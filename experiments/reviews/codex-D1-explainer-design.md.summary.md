[docs/EXPLAINER.md](/Users/oddnoise/01vscode/ai-fashion-studio-codex/docs/EXPLAINER.md)만 작성했습니다.

핵심 결정 5개:

- 캐러셀 9장, 릴스는 선택.
- 원고 작성·사실 검증을 분리하고 사용자 최종 확인 필수.
- 도식은 결정적 SVG/HTML, AI 사진은 최대 2장.
- 별도 `explainer` 모듈과 기존 export 재사용.
- 수정 시 검증·승인을 무효화하되 AI는 자동 호출하지 않음.

14개 절, Mermaid 문법 육안 점검, 기존 코드·테이블 이름, 변경 범위·공백 검사를 완료했습니다. 문서 작업이므로 Gradle·Docker·AI 호출은 실행하지 않았습니다.

미확정 사항은 실제 한도 사용률, 직조 도식 근거, 웹 검색 가능 여부, 18초 릴스 가독성입니다.