package com.aifashion.export.domain;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;

import com.aifashion.platform.Hashes;

/**
 * One page of the carousel or one scene of the reel. Text lives in {@code content} and can be edited without
 * touching the image (PRD F7.3: editing costs nothing).
 *
 * @param cropX horizontal focus of the photo in percent (CSS object-position), 50 = centered
 */
public record Slide(UUID id, ExportOwner owner, SlideFormat format, int position, SlideType type, String templateKey,
		UUID outfitId, UUID assetId, double cropX, double cropY, Map<String, Object> content, int contentRevision,
		Instant createdAt, Instant updatedAt) {

	public Slide {
		Objects.requireNonNull(id);
		Objects.requireNonNull(owner);
		Objects.requireNonNull(format);
		Objects.requireNonNull(type);
		if (position < 1 || position > 20) {
			throw new IllegalArgumentException("slide position must be 1..20");
		}
		if (cropX < 0 || cropX > 100 || cropY < 0 || cropY > 100) {
			throw new IllegalArgumentException("crop focus must be 0..100%");
		}
		content = deepCopy(content);
	}

	public static final int MAX_TEXT = 200;

	public Slide(UUID id, UUID lookbookId, SlideFormat format, int position, SlideType type, String templateKey,
			UUID outfitId, UUID assetId, double cropX, double cropY, Map<String, Object> content, int contentRevision,
			Instant createdAt, Instant updatedAt) {
		this(id, ExportOwner.lookbook(lookbookId), format, position, type, templateKey, outfitId, assetId, cropX, cropY,
				content, contentRevision, createdAt, updatedAt);
	}

	public UUID lookbookId() { return owner.kind() == ExportOwner.Kind.LOOKBOOK ? owner.id() : null; }

	/**
	 * The user's text edits (F7.2). Only fields that already hold text may change, so a slide keeps its structure
	 * (colors, items, numbers) whatever the client sends.
	 */
	public Slide editText(Map<String, String> edits, Instant now) {
		Map<String, Object> next = new java.util.LinkedHashMap<>(content);
		edits.forEach((key, value) -> {
			if (!(content.get(key) instanceof String)) {
				throw new com.aifashion.platform.DomainException("SLIDE_FIELD_NOT_EDITABLE", key + " cannot be edited as text");
			}
			if (value == null || value.length() > MAX_TEXT) {
				throw new com.aifashion.platform.DomainException("SLIDE_TEXT_LENGTH", key + " must be 0.." + MAX_TEXT + " characters");
			}
			next.put(key, value);
		});
		return withContent(next, now);
	}

	public Slide withContent(Map<String, Object> newContent, Instant now) {
		return new Slide(id, owner, format, position, type, templateKey, outfitId, assetId, cropX, cropY, newContent,
				contentRevision + 1, createdAt, now);
	}

	public Slide withCrop(double x, double y, Instant now) {
		return new Slide(id, owner, format, position, type, templateKey, outfitId, assetId, x, y, content,
				contentRevision + 1, createdAt, now);
	}

	/** Nested lists and maps are copied too, so nobody can change a slide's content behind its revision. */
	@SuppressWarnings("unchecked")
	private static Map<String, Object> deepCopy(Map<String, Object> source) {
		Map<String, Object> copy = new java.util.LinkedHashMap<>();
		source.forEach((k, v) -> copy.put(k, freeze(v)));
		return java.util.Collections.unmodifiableMap(copy);
	}

	@SuppressWarnings("unchecked")
	private static Object freeze(Object value) {
		if (value instanceof Map<?, ?> map) {
			return deepCopy((Map<String, Object>) map);
		}
		if (value instanceof java.util.List<?> list) {
			return java.util.Collections.unmodifiableList(list.stream().map(Slide::freeze).toList());
		}
		return value;
	}

	/** Changes when anything that affects the pixels changes; unchanged slides are not rendered again. */
	public String renderHash(String templateVersion) {
		return Hashes.sha256((templateVersion + templateKey + format + assetId + cropX + "/" + cropY
				+ new TreeMap<>(content)).getBytes(StandardCharsets.UTF_8));
	}

}
