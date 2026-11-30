# 가져다 쓸 수 있는 오픈소스·데이터 (2026-11-30 조사, 라이선스는 각 공식 페이지에서 확인)

> 총괄이 맡긴 조사 에이전트의 보고 요약. 아직 아무것도 내려받지 않았다.

## 채택 (후보)

| # | 무엇 | 라이선스 (확인한 곳) | 쓰는 곳 | 방법 |
|---|---|---|---|---|
| 1 | pythermalcomfort `clo_individual_garments` (ASHRAE 55 옷별 clo 약 60개), `clo_typical_ensembles`, `clo_tout` (Schiavon 2013: t<−5 → 1.0; t<5 → 0.818−0.0364t; t<26 → 10^(−0.1635−0.0066t); 그 외 0.46) | MIT, Copyright (c) 2019 Federico Tartarini — https://github.com/CenterForTheBuiltEnvironment/pythermalcomfort | W2 clo 합계 표, 목표 곡선 교차 테스트 | 값을 Java 표로 옮기고 MIT 고지. 실내복 기준이라 패딩·두꺼운 겨울 겉옷은 없음 (자체 값 유지) |
| 2 | CIEDE2000 Java `ciede-2000.java` (michel-leonard) | 퍼블릭 도메인 (README, LICENSE 파일 없음) — https://github.com/michel-leonard/ciede2000-color-matching | C6 등 ΔE 판정 | 파일 하나 이식, 출처 주석 |
| 2b | Sharma CIEDE2000 시험 데이터 34쌍 | 개인·연구 사용은 인용 시 허용, 데이터 자체엔 정식 라이선스 없음 — https://hajim.rochester.edu/ece/sites/gsharma/ciede2000/ (Sharma et al. 2005, Color Res. Appl.에도 수록) | 단위 테스트 기대값 | 수치만 인용 표시와 함께 |
| 3 | Open-Meteo (이미 사용 중) | 데이터 CC BY 4.0, 무료 API는 **비상업 전용** — https://open-meteo.com/en/terms | W1 체감온도 | 유료 앱 전환 시 유료 플랜 또는 기상청 단기예보 (공공누리 1유형, 상업 가능, 체감온도는 직접 계산) — https://www.data.go.kr/data/15084084/openapi.do |
| 4 | Fashionpedia 온톨로지 (범주 27, 부위 19, 속성 294) | 주석·온톨로지 CC BY 4.0, 이미지는 각 출처 약관 — https://fashionpedia.github.io/home/data_license.html | 속성 이름(넥라인·실루엣·기장) 맞추기 기준 | 어휘만, 이미지 안 씀. 출처 표시 |
| 5 | xkcd 색 조사 `rgb.txt` (이름↔hex 954개) | CC0 (파일 첫 줄) — https://xkcd.com/color/rgb.txt | hex → 가까운 색 이름 | 앱 쪽 ΔE는 culori (MIT, https://github.com/Evercoder/culori) 또는 color.js (MIT) |
| 참고 | Apache Commons Imaging `color` 패키지 | Apache-2.0 | sRGB→Lab 공식·테스트 값 확인용 | 의존성으로 넣지 않음 (알파, 무거움) |

## 피함

- DeepFashion (비상업 연구 전용 명시), Polyvore Outfits·Maryland Polyvore·FashionVC (연구 전용 접근, 원본 권리 불명, 색 필드 없음), POG·IQON3000 (라이선스 없음/미확인), AI Hub 패션 (비슷한 공공데이터가 공공누리 4유형, 상세 미확인)
- CBE Comfort Tool (GPL-2.0; 같은 값이 MIT인 pythermalcomfort에 있음), Open-Meteo 서버 직접 운영 (AGPL-3.0), Pantone·KS 색 표준 (유료)
- 규칙 기반 코디 생성기: 쓸 만한 것 없음 (Gazint — 라이선스 문구 모순, personal-stylist-api — 2020 이후 방치). STYLE-RULES가 더 앞서 있다
- Ou–Luo, Matsuda 템플릿, RYB 변환: 오픈 구현 없음(있어도 GPL·무라이선스) → 논문 보고 직접 구현
