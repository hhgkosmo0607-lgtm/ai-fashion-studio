package com.aifashion.messenger.domain;

/**
 * What a photo's caption asks for (docs/SIZE-CHART.md §5).
 * "사이즈 M" → size chart for the last garment, bought size M; "옷장 ..." → keep the garment, no lookbook;
 * "설명 ..." → an explainer about this garment (F11); anything else → lookbook.
 */
public record PhotoIntent(Kind kind, String ownedSize, String note) {

	public enum Kind {
		LOOKBOOK, SIZE_CHART, CLOSET, EXPLAIN
	}

	private static final String SIZE = "사이즈";
	private static final String CLOSET = "옷장";
	private static final String EXPLAIN = "설명";
	private static final int MAX_SIZE_LABEL = 20;

	public static PhotoIntent of(String caption) {
		String text = caption == null ? "" : caption.strip();
		if (text.startsWith(SIZE)) {
			String rest = text.substring(SIZE.length()).strip();
			String size = rest.isEmpty() ? null : rest.split("\\s+")[0];
			if (size != null && size.length() > MAX_SIZE_LABEL) {
				size = null;
			}
			return new PhotoIntent(Kind.SIZE_CHART, size, null);
		}
		if (text.startsWith(EXPLAIN)) {
			String rest = text.substring(EXPLAIN.length()).strip();
			return new PhotoIntent(Kind.EXPLAIN, null, rest.isEmpty() ? null : rest);
		}
		if (text.startsWith(CLOSET)) {
			String rest = text.substring(CLOSET.length()).strip();
			return new PhotoIntent(Kind.CLOSET, null, rest.isEmpty() ? null : rest);
		}
		return new PhotoIntent(Kind.LOOKBOOK, null, text.isEmpty() ? null : text);
	}

}
