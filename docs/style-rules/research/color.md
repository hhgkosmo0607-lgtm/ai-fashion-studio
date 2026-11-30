# 조사 원본: 코디의 색 (2026-11-29)

> 총괄이 맡긴 조사 에이전트의 보고 (영문 요약, 숫자는 그대로). 규칙 정리본은 [../../STYLE-RULES.md](../../STYLE-RULES.md).
> 출처 수준: 색 조각 심리물리 논문(Schloss & Palmer 2011 본문 읽음, Ou–Luo 모델 계수는 특허 US9134179B2에서, Matsuda/Cohen-Or 색상 템플릿)이 강하고, 옷에 특화된 데이터 연구는 Zhang et al. 2020 (Polyvore)뿐. 나머지는 스타일리스트 기사. Itten·Albers·Munsell 원서는 2차 자료로만 봤다. Moon–Spencer 1944 구간(COL-15)과 Cohen-Or 섹터 폭(COL-16)은 **기억에 의존, 원문 확인 필요**.

핵심 근거:
- Schloss & Palmer 2011: 짝 선호·조화는 **같거나 비슷한 색상 + 다른 명도**에서 가장 높고, 색상 차이가 커질수록 꾸준히 떨어진다. **보색 선호 근거 없음** (오렌지–파랑만 예외). → 유사색·톤 배색에 보너스, 보색은 면적·채도 제한 아래에서만 허용.
- Zhang et al. 2020 (arXiv 2007.02388): Polyvore 코디의 색 군집 중 "모든 옷이 비슷한 색", "뚜렷한 두 색 + 낮은 채도 무채색". Matsuda 템플릿은 패션용이 아니고 실제 코디와 어긋난다 → 약한 사전값으로만.

## Preprocessing
- P1 hex → sRGB → XYZ (D65) → CIELAB → LCh. 같은 색 판정은 CIEDE2000 (ΔE00). 색상환 규칙용으로 RYB(화가) 색상도 계산 (HSV 0–60 → 0–120, 60–120 → 120–180, 120–240 → 180–240, 240–360 → 240–360). 템플릿 규칙은 RYB, Ou–Luo는 CIELAB.
- P2 무채색 ACHROMATIC: C* < 10 또는 이름 black/white/grey/charcoal/ivory/cream (10은 조정값). FASHION_NEUTRAL: navy (L* < 35, h 250–300, C* < 45), denim (재질 DENIM + 파랑), camel/tan/khaki/beige/taupe/stone (h 50–95, C* 10–40, L* 40–85), brown (h 30–80, L* < 45, C* < 40), olive (h 95–120, C* < 35, L* < 55). 나머지 CHROMATIC; MUTED C* < 30, VIVID C* > 50.
- P3 면적 = 종류 × 역할. 종류: DRESS .55, OUTER .35, TOP .25 (겉옷에 덮이면 .12), MID .12, BOTTOM .30, SHOES .07, BAG .05, SCARF .04, ACCESSORY .02, EYEWEAR .01. 역할: PRIMARY .70, SECONDARY .25, ACCENT .05. 합이 1이 되게.
- P4 색 계열: 면적 ≥ .02인 유채색을 RYB 색상 30° 단일 연결로 묶음. 계열 색상 = 면적 가중 원형 평균.

## Rules (0–100 색 점수, − 감점, hard = 거절)
- COL-01 유채색 계열 0–2 → 0; 3 → −3; 4 → −10; ≥ 5 → −20 (맥시멀/컬러블록/프린트 아니면 거절). 무채색은 따로, 3개까지. Medium. Woman & Home https://www.womanandhome.com/fashion/three-colour-rule/ ; TheVou https://thevou.com/blog/three-colour-rule-style-guide-men/ ; Lookiero https://lookiero.co.uk/blog/3-colour-rule-fashion
- COL-02 면적 2% 미만 ACCENT, 무채색·금속 안경·액세서리는 COL-01에서 뺀다. 신발·가방은 센다. Medium.
- COL-03 60-30-10: 1위 50–75%, 2위 15–35%, 3위 3–15% → +4; 상위 두 계열이 40–55%씩이고 둘 다 VIVID → −3. 한국판 70:25:5. Medium-low. Stylist UK https://www.stylist.co.uk/fashion/60-30-10-outfit-formula/1120653 ; ifit https://ifit.ai.kr/magazine/color-matching-basics/
- COL-04 면적 15% 미만 VIVID가 메아리 짝이 아닌 3곳 이상에 흩어짐 → −4. Low.
- COL-05 무채색만인 코디도 정상. 큰 옷 L* 범위 < 8 (블랙 온 블랙) → −3, 소재가 다르면 면제. High.
- COL-06 VIVID 2계열 이상 + 무채색 면적 < 30% → −6; ≥ 50% → +2 (컬러블록 제외). High. StyleCraze https://www.stylecraze.com/articles/how-to-match-the-colors-of-your-clothes ; HowStuffWorks https://lifestyle.howstuffworks.com/style/tips-advice/color-blocking-dos-and-donts.htm
- COL-07 톤온톤: 유채색이 모두 CIELAB 색상 20° 안 (1계열), 유채색 옷 ≥ 2, 큰 옷 한 쌍 ΔL* ≥ 10 → +6. High. Schloss & Palmer https://palmerlab.berkeley.edu/pdf/Schloss&Palmer(2011).pdf ; W Korea https://www.wkorea.com/?p=447524 ; FashionSnap https://www.fashionsnap.com/dictionary/tone-on-tone/
- COL-08 톤 코디·올블랙에서 큰 옷이 모두 같은 소재이고 ΔL* < 8 → −4; 소재 다름 → +2. High. Who What Wear https://www.whowhatwear.com/fashion/outfit-ideas/monochromatic-outfits
- COL-09 비슷한데 다른 색: 같은 계열이거나 둘 다 어두운 (L* < 30) 큰 옷 (면적 ≥ .10) 쌍에서 3 < ΔE00 < 10 이고 ΔL* < 8 → −5. ΔE00 ≤ 3 의도된 맞춤, ≥ 10 의도된 대비. Medium. US9134179B2 https://patents.google.com/patent/US9134179B2/en ; Stitch Fix https://www.stitchfix.com/men/blog/ask-a-stylist/wear-navy-and-black-together/
- COL-10 톤인톤: 유채색 2계열 이상이 모두 평균에서 ΔL* 12, ΔC* 12 안 → +4 (PCCS 톤: pale, light, soft, dull, deep, dark, vivid, strong). Medium. W Korea https://www.wkorea.com/?p=365769 ; https://koreascience.or.kr/article/JAKO201029848354177.pdf ; https://art-design-glossary.musabi.ac.jp/tone
- COL-11 유사색: RYB 60° 안 → +5; 60–95° → +2. High (가장 강한 실증). Gentleman's Gazette https://www.gentlemansgazette.com/how-to-use-the-color-wheel-to-assemble-superior-outfits/
- COL-12 보색 (RYB 150–210°): 작은 쪽 면적 ≤ 15% 또는 한쪽 MUTED → 0; 둘 다 VIVID이고 각 ≥ 20% → −6; 오렌지–파랑 +2 (선택). Contested.
- COL-13 분할 보색: COL-12와 같게, 감점 절반. Medium-low.
- COL-14 삼각 배색 (120±25°): 무채색 < 40% 또는 VIVID 2개 이상 → −8, 아니면 −2. Low.
- COL-15 애매한 색상 차: C* > 25 큰 쌍의 CIELAB 색상 차 약 12–35° → −3 (< 8 같은 색, 35–75 유사, > 100 대비). Low-medium, **원문 확인 필요**. https://arxiv.org/pdf/1709.02252 ; https://ir.lib.nycu.edu.tw/bitstream/11536/29880/1/000166123300002.pdf
- COL-16 Matsuda/Cohen-Or 템플릿 (i 18°, V 93.6°, L 18°+79.2° 90° 떨어짐, I 18°×2 반대, T 180°, Y 93.6°+18° 반대, X 93.6°×2 반대, N 무채) fit = 최소 Σ(면적 × 채도 가중 × 가까운 섹터까지 호 거리); 점수 clamp(1 − fit/30°) × 4. Medium, 섹터 폭 확인 필요. https://igl.ethz.ch/projects/color-harmonization/harmonization.pdf ; https://arxiv.org/abs/2007.02388
- COL-17 Ou–Luo 두 색 조화 (위–아래, 겉–안, 아래–신발, 상의–스카프): CH = H_C + H_L + H_H; H_C = 0.04 + 0.53·tanh(0.8 − 0.045·ΔC), ΔC = √(ΔH*² + (ΔC*/1.46)²); H_L = [0.3 + 0.5·tanh(−4 + 0.029·(L1+L2))] + [0.14 + 0.15·tanh(−2 + 0.2·|ΔL|)]; H_H = Σ E_C·(H_S + E_Y), E_C = 0.5 + 0.5·tanh(−2 + 0.5·C*), H_S = −0.08 − 0.14·sin(h + 50°) − 0.07·sin(2h + 90°), E_Y = ((0.22·L* − 12.8)/10)·exp((90° − h)/10 − exp((90° − h)/10)). CH > 0 조화. 평균을 −6..+6으로. 계수는 특허 OCR, Ou & Luo 2006 (Color Res. Appl. 31(3))로 확인 필요. Medium.
- COL-18 위아래 명도 차 (겉옷 입으면 겉옷 vs 하의): ΔL* ≥ 20 +4; 12–20 +2; < 8이고 다른 계열, 톤 코디 아님 → −4. 원피스 제외. Medium-high. NMSU https://pubs.nmsu.edu/_c/C316/
- COL-19 큰 옷 ΔL* ≥ 75 + 우아/페미닌 스타일 → −2. Low. https://www.kci.go.kr/kciportal/landing/article.kci?arti_id=ART001305532
- COL-20 밝은 위 + 어두운 아래 +1; 하의가 밝으면 신발이 하의와 가까움 (ΔE00 < 15) +1. Low.
- COL-21 큰 옷 (≥ .15) 중 C* > 50이 2개 이상이고 색상 차 > 40° → −6 (컬러블록 예외). Medium-high.
- COL-22 면적과 채도 반비례: Spearman ρ < −0.3 +3; ρ > +0.3이고 가장 진한 옷이 가장 큼 → −3. 선택: Munsell A1/A2 ≈ (V2·C2)/(V1·C1). Medium. https://munsell.com/color-blog/grammar-of-color-combinations/
- COL-23 Itten 보색 면적비 (노랑:보라 1:3, 주황:파랑 1:2, 빨강:초록 1:1) 1.5배 안 → +1. Low.
- COL-24 떨어진 두 옷의 같은 유채색 (ΔE00 < 10) → +3, 한 번만. Medium. The Star https://www.thestar.com.my/lifestyle/style/2026/05/10/when-considering-fashions-matchy-matchy-rule-is-it-outdated-or-returning
- COL-25 액세서리 3개 이상이 같은 색 (ΔE00 < 3, 유채색 포함) → −2 (격식 가죽 제외). Medium. Who What Wear https://www.whowhatwear.com/fashion-mistakes
- COL-26 무늬 옷의 색을 무지 옷이 받음: 맞으면 +2 (최대 +4), 어떤 색과도 안 맞는 VIVID 무지 → −3. 무늬 팔레트는 COL-01에서 한 계열. High. College Fashion https://www.collegefashion.net/?p=163367
- COL-27 무늬 둘 이상은 색 하나 공유 (ΔE00 < 12), 아니면 −6; 무늬 3개 초과 −8. High. https://styleatacertainage.com/fashion/how-to-mix-patterns-outfit-over-50 ; https://mdash.mmlafleur.com/pattern-mixing
- COL-28 격식에서 벨트 = 신발 (ΔE00 > 15 또는 ΔL* > 15 → −5). 캐주얼 0. High (격식). https://www.themodestman.com/match-belt-and-shoes/
- COL-29 신발·가방 안 맞아도 감점 없음 (보너스만 COL-24). Medium.
- COL-30 블랙 + 네이비: 네이비 C* ≥ 15이고 ΔE00 ≥ 10 → 0 (미니멀 +1); ΔE00 < 10 → −4. Contested. MR PORTER https://www.mrporter.com/en-es/journal/fashion/you-asked-can-you-wear-black-and-navy-together-762234
- COL-31 블랙 + 브라운 신발·가방: 캐주얼 0, 비즈니스 −2 (L* < 30이면 0), 블랙타이 −8/거절; 탄·코냑은 ΔL* ≥ 20. Contested. https://www.fashionbeans.com/article/how-to-wear-brown-shoes-black-trousers/ ; https://www.permanentstyle.com/2009/07/how-to-wear-brown-shoes.html
- COL-32 데님·카키·네이비·카멜·올리브는 무채색처럼 (계열 수에 안 셈), 온도·비슷한 색 검사는 받음. High (네이비·데님), contested (카멜).
- COL-33 데님 두 벌 ΔE00 4–12 → −3; < 4 0; ΔL* ≥ 15 +1. Medium (파생).
- COL-34 웜(RYB 0–150°) VIVID와 쿨 VIVID가 큰 옷에 함께 있고 무채색 < 30% → −2. Contested.
- COL-35 퍼스널컬러 (얼굴 가까운 옷만, 사용자 계절 필요) −4..+4. Medium (대중), 과학적 근거 약함.
- COL-36 얼굴 대비와 옷 대비 (사용자 속성 필요). Medium. https://bespokeunit.com/color/contrast/
- COL-37 격식 지수 = 면적 가중 (1 − L*/100) × (1 − min(C*, 60)/60); 비즈니스·격식에서 < 0.45 −5, 큰 VIVID −4. Medium-high. https://scienceon.kisti.re.kr/srch/selectPORSrchArticle.do?cn=JAKO201118565338342&dbt=NART
- COL-38 하객: 주색이 L* > 85, C* < 12 (흰색 바탕 프린트 포함) → 거절. High. https://www.theknot.com/content/wearing-white-to-wedding
- COL-39 조문: 면적 5% 넘는 VIVID 거절, 주색 L* > 40 −6. High (관습), 출처 미확인.
- COL-40 여름 평균 L* < 35 −2; 겨울 파스텔 주색 (L* > 80, C* 10–30) −1. Medium-low.
- COL-41 파랑 기반 짝이 더 조화롭다 — COL-17 안에 이미 있음. Medium.
- COL-42 가장 작은 유채색이 가장 큰 것보다 따뜻하고 밝음 → +1. Low.
- COL-43 금속 섞임 −1; 쿨 코디에 금 −1. Low.
- COL-44 "모두 비슷한 색" 또는 "두 색 + 흑백" 형태 → +3 (COL-07·01과 합쳐 상한). Medium. Zhang 2020.

## Conflicts
1 보색 (스타일리스트 vs 심리물리) · 2 Matsuda 템플릿 (약하게) · 3 RYB vs CIELAB 색상환 · 4 색 세는 법 (무채색·신발) · 5 포인트 한 곳 vs 메아리 · 6 웜쿨 섞기 · 7 블랙+네이비, 브라운+블랙 · 8 벨트·가방 맞춤 (격식만) · 9 카멜·올리브 · 10 톤 코디 ΔL (뚜렷한 차이 필요) · 11 Munsell vs Moon–Spencer 면적 공식.

## Missing attributes
색별 보이는 면적, 겉옷을 열고 입는지; 행사·격식; 착용자 퍼스널컬러·얼굴 대비; 무늬 크기·바탕색; 벨트·양말 종류; 금속 색; 표면 광택; 데님 워시; hex가 사진에서 잰 것인지 이름에서 온 것인지; 날씨 (이미 있음).

## Implement first
P1/P2 → COL-01 + 02 → COL-07 + 11 → COL-18 → COL-09 → COL-21 → COL-12 → COL-06 → COL-26 + 27 → COL-37 + 38 (행사 입력이 생기면). 다음 COL-17 (계수 확인 후).
