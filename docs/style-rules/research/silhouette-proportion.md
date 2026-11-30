# 조사 원본: 실루엣 · 비율 · 핏 · 레이어드 (2026-11-29)

> 총괄이 맡긴 조사 에이전트의 보고 (영문 요약, 숫자는 그대로). 규칙 정리본은 [../../STYLE-RULES.md](../../STYLE-RULES.md).
> 대부분 에디토리얼·리테일러 조언이다. 학술 연구는 핏·컷 불일치가 흔한 비호환 원인임을 보여 주지만 숫자 규칙은 없다. 숫자는 에이전트의 공학적 번역이다. MR PORTER는 403이라 검색 요약만 썼다.

## 0. Normalized attributes

**A. BodyLevel** (fraction of height from the top of the head, 8-head figure)

| Level | Name | Fraction | Typical |
|---|---|---|---|
| 1 | UNDERBUST | 0.30 | very cropped top |
| 2 | WAIST | 0.38 (≈1/φ²) | cropped jacket, tucked top, high rise |
| 3 | HIGH_HIP | 0.44 | sweatshirt rib, short jacket |
| 4 | HIP | 0.48 | standard untucked tee/shirt |
| 5 | SEAT | 0.53 | blazer, long tee |
| 6 | MID_THIGH | 0.62 (≈1/φ) | tunic, short trench, short shorts |
| 7 | ABOVE_KNEE | 0.68 | mini, car coat |
| 8 | KNEE | 0.73 | bermuda, knee coat/skirt |
| 9 | BELOW_KNEE | 0.78 | |
| 10 | MID_CALF | 0.86 | midi, capri |
| 11 | ANKLE | 0.95 | cropped/ankle trousers, maxi |
| 12 | FLOOR | 1.00 | full length, pooling |

Free-text defaults: TOP 크롭 1–2, waist 2, regular 4, long 5, tunic 6. OUTER cropped 2, short/jacket 3–4, hip 4, blazer 5, 하프 6–7, 롱 8–10, maxi 11. Pants shorts 6, bermuda 8, 7부/capri 10, 9부/ankle 11, full 11.5, long/stacked 12. Skirt/dress mini 7, knee 8, midi 10, maxi 11–12.

**B. FitVolume** (upper): SLIM 0 (슬림, 머슬, fitted) · REGULAR 1 (레귤러, 스탠다드) · RELAXED 2 (루즈, 세미오버, boxy) · OVERSIZED 3 (오버핏, 빅). Shape: STRAIGHT | BOXY | FITTED | WAISTED | FLARED | COCOON.
**C. LegShape** (lower volume): SKINNY 0; SLIM 1; TAPERED 1; STRAIGHT 2 (일자); BOOTCUT 2; FLARE 2.5; WIDE 3; BAGGY 3; BARREL 3; BALLOON 3; PARACHUTE/wide cargo 3.
**D. SkirtShape**: PENCIL 0, SLIP 1, STRAIGHT 1, A_LINE 2, PLEATED 2, FLARE/CIRCLE 3, TIERED 3, MERMAID (1 hip / 3 hem), BALLOON 3.
**E. DressShape**: SHEATH, SLIP, SHIFT(H), A_LINE, FIT_AND_FLARE(X), WRAP(X), EMPIRE, TENT(A/O), SHIRT_DRESS, TIERED → upperVol, waistDefined, lowerVol.
**F. Rise**: LOW (waist ≈ level 3) | MID (2.5) | HIGH (2).
**G. Shoes**: bulk SLEEK | MEDIUM | CHUNKY; shaft LOW..OVER_KNEE; heel FLAT/LOW/HIGH; toe POINTED/ROUND/SQUARE.
**H. Neckline** + neckHeight: deep V/scoop 0, V 1, crew/boat 2, collared 3, mock 3, turtle 4, hood 5. OuterCollar: COLLARLESS, LAPEL, SHAWL, STAND, SHIRT, HOOD, FUNNEL, FUR/BIG.
**I. Others**: fabricWeight LIGHT/MID/HEAVY (from material), knitGauge FINE/MID/CHUNKY, structure STRUCTURED/SOFT, shoulder SET_IN/DROP/RAGLAN/PADDED/PUFF, sleeveLength, tuckable (shirt, blouse, tee, fine knit yes; hoodie, rib sweatshirt, tunic, peplum, overshirt no), engine output tuckState NONE/FRONT/FULL, volumeDetails flags, wornOpen, optional user heightBand/legRatio.

## 1. Rules (0–100 scale; W = max points; HARD = reject/flag)

### Volume and lines
- SIL-01 Volume contrast: |U−L| ≥ 2 → +8. Both ≤ 1 neutral. High. (Bonne Gueule https://bonnegueule.fr/en/blogs/medias/conseils-comment-creer-des-looks-oversized-et-loose ; Elle Korea https://www.elle.co.kr/article/1910828 ; Vogue Korea https://www.vogue.co.kr/?p=638337 ; Levi's https://www.levi.com/GB/en_GB/blog/article/how-to-wear-oversized-clothing)
- SIL-02 Both oversized (U ≥ 2 and L ≥ 2) −7 unless street/oversized style, boxy short top or tuck/crop (break ≤ 3), or bottom ≤ 11 with medium/chunky shoes → +3.5. Contested. (Highsnobiety https://highsnobiety.com/p/oversized-fashion-mens ; Who What Wear petite; Elle Korea)
- SIL-03 I-line (both ≤ 1) 0; +3 with a long open outer (≥ 8) or column dress; −1.5 in street. High. (Kinarino https://kinarino.jp/cat1/28896 ; Elle Korea https://www.elle.co.kr/article/1905112)
- SIL-04 Effective U = outermost visible layer: closed outer → outer; open outer → max(outer, top) − 0.5; else max(mid, top); dress bodice/skirt; drop/puff shoulder +0.5; padded shoulder → T flag. Derived. (USU https://extension.usu.edu/research/principles-of-design)
- SIL-05 Letter line, first match: X (defined waist + L ≥ 2), Y (U ≥ 2, L ≤ 1), T (padded shoulder, L ≤ 1), A (U ≤ 1, L ≥ 2), O (U ≥ 2, L ≥ 2, no waist), I (both ≤ 1), H (1–2 straight, no waist), else MUDDLED −6. Style affinity +3: MINIMAL I/H; CLASSIC I/H/X/T; FEMININE X/A; STREET O/Y/A; MODE O/A/cocoon. Medium (T/Y definitions differ). (allabout https://allabout.co.jp/gm/gc/486678/ ; Kinarino https://kinarino.jp/cat1/41775 ; Lydenim https://lydenim.com/?p=5207)
- SIL-06 U = 3 with L 1–2 needs a break (tuck, boxy ≤ 4, cuffed/tapered ankle), else −4. Medium.
- SIL-07 L ≥ 3 with compact top (tucked, level ≤ 3 or U ≤ 1) +6; with untucked level ≥ 5 and U ≥ 2 −6. High. (Vogue/Elle Korea; precious.jp https://precious.jp/articles/-/28512)

### Proportion and breakpoints
- SIL-08 Thirds: dominant break b (waist if tucked/cropped, else top hem, closed outer hem) in [0.34, 0.42] or [0.58, 0.67] +8; [0.46, 0.55] −8; linear between. High (approximate). (PureWow https://purewow.com/fashion/rule-of-thirds-outfits-fashion-hack ; Eileen Fisher https://www.eileenfisher.com/a-sustainable-life/journal/a-simple-wardrobe/three-easy-proportions.html ; Inside Out Style https://insideoutstyleblog.com/2011/12/how-to-use-the-golden-mean-proportions-when-dressing.html)
- SIL-09 Golden ratio ±0.02 of 0.382/0.618 → +1 tie-break only. Low (body studies do not find 1.618: https://koreascience.kr/article/JAKO202210057600339.page?lang=en ; https://hrcak.srce.hr/file/505376).
- SIL-10 Upper break ≤ 2.5 and bottom ≥ 11 → +6 (+1 if shoes share bottom color). High. (W Korea 2025-05-09 비율 공식; Stitch Fix)
- SIL-11 Tuck output: tuckable top, level ≥ 4, mid/high rise, untucked b in halving zone → tuck and re-score. FULL for classic shirts with trousers; FRONT for casual/relaxed tees/mid knits; never heavy knit, hoodie, tunic, peplum, layered overshirt. High. (PureWow; Harper's Bazaar Korea https://www.harpersbazaar.co.kr/article/1894378)
- SIL-12 Crop (≤ 2): high rise +5, mid 0, low −5 (off for Y2K); exposed midriff in formal/office HARD flag. Medium.
- SIL-13 Untucked shirt as outermost: level 4–5 good; ≥ 6 with slim/regular −3. Medium. (Proper Cloth https://propercloth.com/reference/?p=306)
- SIL-14 Stacked visible hems: Δ = 0 +1; Δ ≥ 2 0; Δ = 1 −3 (0 if same color family). Low–medium.
- SIL-15 Untucked top ≥ bottom level − 0.5 over shorts/mini (≤ 7) −4, unless lounge/no-pants look or oversized + chunky. Medium. (W Korea 2025-05-20 반바지 기장별)

### Layering geometry
- SIL-16 d = inner − outer hem: ≤ 0 OK; ≤ 1 OK in casual/street (+1 street), −3 classic; ≥ 2 −6 (except intentional open cropped/boxy in street); tailored outer over untucked shirt with d ≥ 1 HARD. High default, contested peek. (Art of Manliness https://www.artofmanliness.com/style/clothing/how-to-layer-clothing-men/ ; Man of Many https://manofmany.com/style/how-to-layer-clothes-mens-guide)
- SIL-17 Shirt peeking under knit by ~1 level: casual/street/preppy +3, classic −3; > 1 level −3. Contested. (AoM vs GQ Korea https://www.gqkorea.co.kr/?p=374714 , Elle Korea https://www.elle.co.kr/article/1911787)
- SIL-18 Two outers: coat level ≥ jacket level, else HARD. High.
- SIL-19 Outer volume ≥ inner (+1 for chunky/heavy inner): inner − outer ≥ 2 HARD; = 1 −6; size-chart ease check overrides. High.
- SIL-20 Fabric weight non-decreasing outward, −4 per inversion; technical shell exempt. High.
- SIL-21 Visible upper layers (scarf 0.5): ≤ 3 OK; 4 only winter with ≥ 2 light/mid, else −3; ≥ 5 −6. Medium. (Tie Bar https://www.thetiebar.com/blogs/news/full-guide-to-layering-clothes-mens-style-guide)
- SIL-22 Neckline nesting: inner neckHeight ≥ outer → +1; turtle under closed collared shirt −8; turtle under crew −4 (not street); hood under hooded outer −4; hoodie under tailoring street +1 / classic −4; chunky turtle under lapel blazer −4. Medium. (AoM V-neck; Men's Wearhouse https://www.menswearhouse.com/blog/?p=9300 ; Aran https://www.aran.com/blog/how-to-layer-a-v-neck-sweater)
- SIL-23 Neck elements (high neck, big collar, hood, scarf) ≥ 3 −3; scarf + turtle −1.5. Low–medium.
- SIL-24 Sleeves: inner ≥ outer OK, cuff peek +1; long under short sleeve street 0, classic −1. Medium. (W Korea 2024-10-29 일교차 레이어드)
- SIL-25 Vest must reach the rise; shirt gap −2. High (classic).

### Outer vs bottoms and dresses
- SIL-26 g = skirt hem − outer hem: ≤ 0 +6; outer ≤ 3 over skirt ≥ 8 +6; 1 ≤ g ≤ 2 −6 (−3 if flared skirt + structured outer); maxi ≥ 11 with outer 6–9 −9. Medium. (Petite Dressing https://blog.petitedressing.com/7-hemline-rules-that-actually-matter-in-winter/ ; YouLookFab; Lovau; Who What Wear)
- SIL-27 Full dress (lowerVol ≥ 2) + oversized closed outer ≥ 6 −4; full dress with cropped/fitted/belted outer +2. Medium.
- SIL-28 Full skirt with untucked top ≥ 4 and U ≥ 1 −5; tucked/cropped/belted +2.5; pencil + oversized OK if tucked or ≤ 4. High. (precious.jp; Kinarino https://kinarino.jp/cat1/43393)
- SIL-29 Open straight outer ≥ 8 over slim inner (U ≤ 1, L ≤ 2) +3. Medium.
- SIL-30 Bermuda + oversized jacket +3; short shorts + tidy/tucked top +1.5; long coat covering short shorts classic −3. Low–medium.
- SIL-31 Cropped outer ≤ 3 over untucked relaxed top ≥ 2 levels longer −4. Medium (weak source).

### Trousers, break, shoes
- SIL-32 Break from level (≤ 11 none, 11.5 half, 12 full): skinny/slim/tapered with full break −4 (stacked denim in street 0); pooling with low sneakers in classic −2. High. (Black Lapel https://www.blacklapel.com/thecompass/guide-to-dress-pant-breaks ; Gentleman's Gazette https://www.gentlemansgazette.com/proper-pants-break/)
- SIL-33 Wide full-length (≥ 11.5) with chunky/platform/heel +5; with sleek flat −2.5 (pointed toe cancels); wide cropped (≤ 11) with sleek/loafer +5; skinny/slim with chunky sneaker −2.5 (combat boots and street 0); skinny with sleek/medium boot +2.5. Contested direction. (Clarks https://www.clarks.com/editorial/shoes-with-wide-leg-pants ; Charles & Keith https://www.charleskeith.com/us/guides/shoes-to-wear-with-wide-leg-pants.html ; MR PORTER snippet)
- SIL-34 Boot shaft vs hem: tall shaft with skinny → tuck in +1; skirt gap ≥ 3 levels with tall boots −1. Low.
- SIL-35 Sneakers/loafers prefer ≤ 11.5; mismatch −2. Medium.
- SIL-36 Visual weight: upper = U + fabric (0/0.5/1.5) + 0.5 per volume detail; lower = L + shoe bulk (0/0.5/1.5); upper − lower ≥ 3 −4; lower − upper ≥ 3 with U = 0 −2. Medium.
- SIL-37 Volume statements ≥ 3 −3 (off for street/avant). Medium (emphasis principle; INFLIBNET https://ebooks.inflibnet.ac.in/hsp07/chapter/apparel-designing-fundamentals-principles-of-design).
- SIL-38 Dress over trousers: wide pants with full dress −2; dress hem ≥ 2 levels above pants hem. Low.

### Tailoring
- SIL-39 Blazer level 5; ≤ 4 on non-cropped −2; ≥ 7 −1. High classic. (Proper Cloth https://propercloth.com/reference/?p=5239 ; Black Lapel; Permanent Style)
- SIL-40 Soft outer over structured jacket in classic −2. Low.

### SIL-41 Style profile modifiers

| Profile | Lines | Weights | Effect |
|---|---|---|---|
| STREET | O, Y, A | SIL-02 off | inner peek ≤ 1 OK; SIL-33 cone off; stacked break OK; SIL-37 off |
| MINIMAL | I, H | SIL-14, SIL-37 ×1.5 | peeks penalized; ≤ 1 volume statement |
| CLASSIC_MENSWEAR | I, H, T | SIL-16/32/35/39 ×1.5 | hidden hems; no chunky shoes with tailoring |
| FEMININE | X, A | SIL-28 ×1.5 | crop/tuck bonuses |
| Y2K | — | SIL-12 low-rise off | — |
| MODE/AVANT | O, A, cocoon | SIL-02, SIL-37 off | SIL-05 muddled halved |

### SIL-42 Missing data
Unknown fit/length → rule returns UNKNOWN (0 points, lower confidence). Hard rejects only for SIL-12 (formal), SIL-16 (tailored), SIL-18, SIL-19 and only with explicit data.

## 2. Conflicts
1 both oversized · 2 inner hem peek · 3 wide-leg + shoe (reconciled by hem length) · 4 skinny + chunky (combat boots exception) · 5 coat vs dress length · 6 golden ratio (tie-break only) · 7 low rise + crop (Y2K) · 8 hoodie under tailoring · 9 full break (style dependent) · 10 T/Y letter definitions (fix internally).

## 3. Implement first
SIL-04 → SIL-01 → SIL-02 → SIL-05 → SIL-08 + SIL-11 → SIL-16 → SIL-19 → SIL-26 → SIL-33 → SIL-12; SIL-41 right after.

## Extra sources
Wang et al. MM 2019 https://arxiv.org/pdf/1907.11496.pdf · Vasileva ECCV 2018 https://arxiv.org/pdf/1803.09196 · Hsiao & Grauman https://arxiv.org/pdf/1712.02662 · ViBE CVPR 2020 https://arxiv.org/pdf/1912.06697 · ViBA-Net WACV 2024 https://openaccess.thecvf.com/content/WACV2024/papers/Pang_Learning_Visual_Body-Shape-Aware_Embeddings_for_Fashion_Compatibility_WACV_2024_paper.pdf · COS fit guide https://www.cos.com/ko-kr/fitguide/women-trousers-fit-guide.html
