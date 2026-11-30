# 조사 원본: 옷장 이론 · 코디 생성 · 다양성 · 구매 가치 (2026-11-29)

> 총괄이 맡긴 조사 에이전트의 보고 그대로 (영문). 규칙 정리본은 [../../STYLE-RULES.md](../../STYLE-RULES.md).
> "engineering"이라 적힌 숫자는 출처가 없는 시작값이며 조정 대상이다.

Key results: Hsiao & Grauman (CVPR 2018) score a capsule as compatibility C(y) + versatility V(y); V is diminishing-returns style coverage Σ_style 1 − Π(1 − P(style|outfit)). Greedy layer-wise addition; adding a piece adds (piece × selected pieces in other layers) outfits. MMR alone gave nearly the same capsule regardless of seed wardrobe; most compatible outfits contain a plain neutral basic.

## GEN — scoring and generation
- GEN-01 Filter then rank. Hard: missing required slots; warmth > 1 band off the feels-like target; formality gap ≥ 2 on 0–4; unavailable item; vetoed pair/outfit; exclusive types (dress + bottom). Consensus high (constraint-based / MAUT recommenders; Magic Closet separates occasion from compatibility). Sources: Felfernig et al. https://web-ainf.aau.at/pub/jannach/files/BookChapter_Constraint-BasedRS_2015.pdf ; Jannach et al. ch.4 https://khoury.northeastern.edu/home/vip/teach/DMcourse/6_graph_analysis/notes_slides/collab_filter/Aggrawal_recomm_systems/Recommender_Systems_An_Introduction_Chapter04_Knowledge-based_recommendation.pdf ; Liu et al. Magic Closet ACM MM 2012 https://core.ac.uk/download/232829884.pdf
- GEN-02 S = Σ w_k s_k, s_k ∈ [0,1]. Weights (engineering): color 0.30, silhouette 0.20, formality 0.20, weather 0.20, preference 0.10. Reject if any s_k < 0.3. Good = passes filters and S ≥ θ = 0.60. Consensus medium (Loom arXiv 2605.09830 combines six signals, no weights; https://arxiv.org/abs/2007.02388 argues learned color beats rules).
- GEN-03 compat = mean of pair scores with type pair tables: top–bottom 0.4, top–shoes 0.2, bottom–shoes 0.2, outer–top 0.2; plus outfit-level rules. Consensus high (Vasileva ECCV 2018 https://openaccess.thecvf.com/content_ECCV_2018/papers/Mariya_Vasileva_Learning_Type-Aware_Embeddings_ECCV_2018_paper.pdf ; Han 2017 https://arxiv.org/abs/1707.05691 for k-way effects).
- GEN-04 +0.1 if ≥1 neutral plain basic; −0.15 per statement piece beyond 1 (2 for bold users). Consensus medium-high (Hsiao; Vogue Korea 2×2 https://www.vogue.co.kr/2025/11/24/ ; stylist 80/20 https://www.whowhatwear.com/stylist-classic-wardrobe-staples).
- GEN-05 Outfit = (top + bottom) or one-piece, + shoes. Outer required when feels-like < ~12 °C (engineering). Bag/accessories optional. Consensus high (Hsiao §3.1 https://arxiv.org/pdf/1712.02662).
- GEN-06 Filter items individually → top×bottom pairs with pair ≥ 0.4 → extend with shoes, outer, pruning by upper bound. 20×10×6×4 = 4,800 combos: full enumeration fine; beam 200 only above ~200k. Consensus high.
- GEN-07 Top-K (3–5) with MMR over S ≥ θ: argmax λS − (1−λ) max sim, λ = 0.7; sim = shared items weighted top 0.4, bottom 0.3, shoes 0.15, outer 0.15. Consensus high in IR (Carbonell & Goldstein SIGIR 1998 https://www.cs.cmu.edu/~jgc/publication/MMR_DiversityBased_Reranking_SIGIR_1998.pdf ; Ziegler WWW 2005 https://www.doi.org/10.1145/1060745.1060754), medium in fashion.
- GEN-08 Within a day's list no two outfits share top+bottom; each top and bottom at most once; shoes/outer up to twice. Medium (engineering).
- GEN-09 Near-ties (|ΔS| < 0.02) broken by hash(userId, date). Low (engineering), keeps the engine pure and testable.

## VAR — variety and feedback
- VAR-01 Item recency: min gap tees/shirts 2 days, knits 2, bottoms 1, shoes/outer 0; inside gap S × 0.5; after it −0.15·exp(−d/3). Medium (ACI https://cleaninginstitute.org/clean_living/do_i_need_to_wash_this.aspx ; USU https://extension.usu.edu/news_sections/home_family_and_food/the-dirt-on-laundry-how-often-to-wash ; Anderson WWW 2014 repeat consumption https://www.cs.toronto.edu/~ashton/slides/repeat-consumption-www2014-slides.pdf).
- VAR-02 Exact same outfit hard-excluded 14 days; same top+bottom −0.2 for 7 days; N = min(14, floor(goodCount/2)). Low-medium (10×10 https://stylebee.ca/?p=14557 ; Lucy & Yak survey https://lucyandyak.com/en-al/blogs/news/are-we-affected-by-wear-it-once-culture).
- VAR-03 Under-worn boost 0.10·min(1, daysSinceWorn/30) + 0.05 if wearCount < median/2, cap 0.15. Medium (Indyx https://indyxapp.substack.com/p/the-state-of-our-wardrobes-isconcerning ; Ellen MacArthur 2017 via SESYNC; Cladwell). "20/80" claim is poorly sourced.
- VAR-04 Worn → lastWorn, wearCount, coWear per pair; positive weight 0.5 (like = 1.0). Medium (Pazzani & Billsus https://cs.fit.edu/~pkc/apweb/related/pazzani07aw.pdf).
- VAR-05 pref = (L+1)/(L+D+2) → 2·pref−1; Wilson lower bound for confidence ranking; outfit dislike goes to pair counts, item dislike to the item. Medium (https://www.evanmiller.org/how-not-to-sort-by-average-rating.html).
- VAR-06 Rocchio profile over attributes (color family, formality, silhouette, pattern): P ← P + 0.75 mean(liked) − 0.15 mean(disliked); preference = cosine. Medium (https://nlp.stanford.edu/IR-book/html/htmledition/the-rocchio-algorithm-for-relevance-feedback-1.html).
- VAR-07 Feedback decay 0.5^(age/90 d). Low (engineering).
- VAR-08 "Never suggest" = hard filter; ≥3 net dislikes on an item → S × 0.3; 1 of K slots for best outfit with a new/under-worn item. Low-medium (Acloset https://apps.apple.com/kr/app/id1542311809).

## BUY — purchase value
- BUY-01 ΔN(x) = |Good(W ∪ {x})| − |Good(W)|, enumerate only outfits containing x. High (Hsiao; BOXREC https://arxiv.org/abs/2402.16660 ; Patil, Banerjee & Sural TOIS 2022 doi 10.1145/3457182).
- BUY-02 Contexts = formality (0–4) × weather band (~5) × occasion; covered if ≥ 3 good outfits; Value = 0.5·ΔN/ΔN_max + 0.5·ΔCoverage/#contexts. High (Hsiao eq. 3–5).
- BUY-03 Slot × weather-band minimums (engineering): tops 3, bottoms 2, shoes 1, outer 1 in cold bands. Zero count ranks first. Medium-high (Project 333 https://www.homesandgardens.com/solved/project-333-decluttering-method ; Vivienne Files 4×4 https://www.theviviennefiles.com/four-by-four-wardrobes/).
- BUY-04 Neutral share < 50% in a slot or zero neutrals in a core slot → neutral candidates +0.15. Medium-high (Vivienne Files; Vogue Korea capsule https://www.vogue.co.kr/2025/01/21/).
- BUY-05 Each declared occasion needs ≥ 3 good outfits; else restrict candidates to that formality. Medium (Magic Closet; Acloset reviews).
- BUY-06 Near-twin swap counts 0.2 in ΔN; bridge bonus +0.1 if x pairs with ≥ 2 palette colors. Medium (GQ Korea https://www.gqkorea.co.kr/?p=321183 ; Vivienne Files https://www.theviviennefiles.com/2016/02/version-2-how-to-build-wardrobe-one.html/).
- BUY-07 wears/yr and CPW only when price is known; "worth it" if ≥ 30 wears. Medium (Moral Fibres https://moralfibres.co.uk/cost-per-wear-ethical-shoppng/ ; Who What Wear).
- BUY-08 Greedy one at a time for multi-buy (≥ 1 − 1/e of optimal; Hsiao 87%). High.
- BUY-09 Weight context gains by need frequency; rare-context gaps shown separately. Medium (Dong et al. MM 2019 https://xuemengsong.github.io/MM2019_CapsuleWardrobe.pdf).
- BUY-10 Candidates from templates: (slot, type, color family, formality, warmth, silhouette, solid); colors = 6 neutrals + user's top 3; prefilter to gaps. Medium.
- BUY-11 Score candidates with the same engine; ΔN as min–max over 2–3 variants, rank by min; × 0.85 confidence; describe as "color + type" with 3 example outfits. Low-medium.
- BUY-12 Capsule sizes (33/16/10) only a soft signal: > ~40 items per season and small ΔN → suggest re-wear instead. Medium (Project 333 https://bemorewithless.com/books/project-333/ ; https://www.wikipedia.org/wiki/Capsule_wardrobe).

## Conflicts
1. Hard vs soft for formality/weather → hard only for gross violations.
2. MMR vs coherence → θ floor before MMR + GEN-08 caps.
3. Balanced vs top-heavy wardrobe → laundry-aware minimums (BUY-03).
4. Avoiding repeats vs real re-wear behaviour → soft item recency, hard only for exact outfit.
5. Raw ΔN favours basics forever → coverage term + redundancy discount.
6. General versatility vs taste → VAR-06 weighting.
7. Hand rules vs learned color compatibility → keep tables small, tune against feedback.

## Not verified by the agent
Korean 기온별 옷차림 tables (separate weather research); Bi-LSTM decoding; Ziegler algorithm detail; exact ACI figures.
