# 코디 공식 조사 지시 (총괄 → 조사 에이전트, 2026-11-30)

목적: 규칙 엔진([STYLE-RULES.md](../STYLE-RULES.md))이 쓸 **구체적인 코디 공식**을 모은다. 공식 = 출처가 반복해서 권하는 옷 조합 틀
(예: "흰 옥스포드 셔츠 + 네이비 치노 + 갈색 로퍼", "오버핏 니트 + 와이드 슬랙스 + 날렵한 신발", "톤온톤 베이지 셋업").
공식은 세 가지로 쓰인다: (1) 엔진의 교과서 시험 사례, (2) 조합을 만들 때 먼저 볼 틀, (3) "이걸 사면" 후보 옷.

## 한 공식의 형식 (JSON 한 줄씩, 마지막 답에 코드 블록으로)

```json
{"id":"F-<분야>-<번호>","name_ko":"짧은 이름","occasion":"DAILY|OFFICE_BC|OFFICE_BUSINESS|DATE|WEEKEND|TRAVEL|WEDDING_GUEST|FORMAL|LOUNGE",
 "temp_c":[min,max],"style":["MINIMAL|CLASSIC|PREPPY|STREET|SPORTY|WORKWEAR|GORPCORE|CITYBOY|ROMANTIC|BOHO|ROCK|VINTAGE"],
 "gender":"M|W|U",
 "items":[{"slot":"OUTER|TOP|MID_LAYER|BOTTOM|DRESS|SHOES|BAG|ACCESSORY|SCARF|EYEWEAR","type":"영문 세부 종류 (oxford shirt, chinos, penny loafer…)",
   "color":"색 계열 이름 (white, navy, camel, charcoal, olive, beige, black, light-wash denim…) 또는 'any neutral'",
   "fit":"SLIM|REGULAR|RELAXED|OVERSIZED|null","lengthLevel":1-12 또는 null,"legShape":"SKINNY|SLIM|TAPERED|STRAIGHT|BOOTCUT|FLARE|WIDE|BAGGY|null",
   "skirtShape":"PENCIL|STRAIGHT|A_LINE|PLEATED|FLARE|TIERED|null","warmth":"THIN|MEDIUM|THICK|null","tuck":"NONE|FRONT|FULL|null","optional":false}],
 "why":"왜 되는가 한 줄 (규칙 번호가 있으면 COL-07, SIL-01 같은 식으로)","variants":"바꿔도 되는 부분 (색·신발 등) 한 줄",
 "sources":["URL", "..."],"consensus":"HIGH(3곳 이상 반복)|MEDIUM(2곳)|LOW(1곳)"}
```

기장 단계: 1 가슴 아래 · 2 허리 · 3 골반 위 · 4 엉덩이 · 5 엉덩이 아래 · 6 허벅지 중간 · 7 무릎 위 · 8 무릎 · 9 무릎 아래 · 10 종아리 · 11 발목 · 12 바닥.

## 규칙
- 한국어·영어·일본어 출처 모두. 패션 매거진(보그·W·엘르·GQ·하퍼스 바자 코리아, MR PORTER, Who What Wear …), 편집숍·브랜드 스타일 가이드(무신사, 29CM, COS, 유니클로 LifeWear, J.Crew …), 스타일리스트 책·블로그, 캡슐 옷장(Vivienne Files 등). **같은 공식이 여러 곳에 나오는지**를 세서 consensus를 정한다
- 본문을 길게 옮기지 않는다: 공식은 옷 목록으로 바꿔 쓰고, 인용은 몇 단어까지만
- 브랜드 상품이 아니라 **일반 옷 종류**로 적는다 ("유니클로 U 크루넥" → "heavyweight crew-neck tee")
- 기온은 출처가 말하면 그 값, 없으면 계절을 한국 기온별 옷차림 표로 바꾼다 (여름 23+, 간절기 12–22, 늦가을 5–11, 겨울 ≤4)
- 마지막 답: (1) 공식 JSON 목록, (2) 여러 출처가 같이 말하는 "공식 뒤의 원리" 몇 줄 (STYLE-RULES에 없는 것이면 표시), (3) 출처 목록. 파일은 쓰지 않는다
