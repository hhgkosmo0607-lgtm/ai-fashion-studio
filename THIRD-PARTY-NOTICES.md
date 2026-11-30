# 가져다 쓴 외부 자료와 그 조건

받은 날: 2026-11-30 (사용자 승인 "받아서 진행"). 조사와 라이선스 확인: [docs/style-rules/research/open-source.md](docs/style-rules/research/open-source.md).

| 파일 | 원본 | 조건 |
|---|---|---|
| `experiments/style-rules/vendor/ciede-2000.java`, `rgb-xyz-lab.java` (참고 원본, 이식은 `styling` 도메인) | https://github.com/michel-leonard/ciede2000-color-matching | 퍼블릭 도메인 (파일 머리말: "released into the public domain"), 보증 없음, CIE 인증 아님 |
| `backend/src/test/resources/style/ciede2000-sharma.tsv` | G. Sharma, W. Wu, E. N. Dalal, Color Research & Application 30(1), 2005 — https://hajim.rochester.edu/ece/sites/gsharma/ciede2000/ | 시험 기대값으로만, 인용과 함께 (개인·연구 사용은 인용 시 허용) |
| `backend/src/main/resources/style/clo-garments.csv` | pythermalcomfort `utilities.py` (ASHRAE 55 표) — https://github.com/CenterForTheBuiltEnvironment/pythermalcomfort | MIT (아래 전문) |
| `backend/src/main/resources/style/xkcd-color-names.txt` | https://xkcd.com/color/rgb.txt | CC0 1.0 (파일 첫 줄) |
| 날씨 데이터 (앱 화면) | Open-Meteo — https://open-meteo.com/en/terms | CC BY 4.0, 보이는 곳에 "Weather data by Open-Meteo.com". 무료 API는 비상업 전용 |

## pythermalcomfort — MIT License

```
MIT License

Copyright (c) 2019 Federico Tartarini

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice (including the next paragraph) shall be included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
```
