package com.aifashion.explainer.domain;

/**
 * The clothing genre of a piece. It picks the page design (paper, ink, accent, title face) so a military jacket and a
 * knit cardigan do not look alike (user 2026-11-18: "옷 장르마다 디자인 템플릿을 다르게"). docs/CLOSET-ARCHIVE.md §8.
 */
public enum Genre {
	/** classic tailoring, British country, ivy: cream paper, gold accent, serif titles */
	HERITAGE,
	/** flight jackets, field gear: stone and olive, signal orange, stencil-like labels */
	MILITARY,
	/** denim, chore coats, americana: ecru and indigo, rust accent, sturdy sans titles */
	WORKWEAR,
	/** contemporary, monochrome, technical: white and grey, black accent, light sans titles */
	MINIMAL,
	/** sportswear and streetwear: dark pages, vivid accent, bold sans titles */
	STREET,
	/** knitwear, romantic, soft tailoring: blush paper, rosewood accent, serif titles */
	SOFT
}
