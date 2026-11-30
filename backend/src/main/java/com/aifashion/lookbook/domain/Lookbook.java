package com.aifashion.lookbook.domain;

import java.time.Instant;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import com.aifashion.lookbook.api.GenderMode;
import com.aifashion.lookbook.api.LookbookStatus;
import com.aifashion.lookbook.api.StylePreset;
import com.aifashion.platform.DomainException;

import static com.aifashion.lookbook.api.LookbookStatus.ANALYZING;
import static com.aifashion.lookbook.api.LookbookStatus.COMPOSED;
import static com.aifashion.lookbook.api.LookbookStatus.DRAFT;
import static com.aifashion.lookbook.api.LookbookStatus.EXPORTED;
import static com.aifashion.lookbook.api.LookbookStatus.GENERATING;
import static com.aifashion.lookbook.api.LookbookStatus.MODEL_READY;
import static com.aifashion.lookbook.api.LookbookStatus.OUTFITS_APPROVED;
import static com.aifashion.lookbook.api.LookbookStatus.REVIEW;
import static com.aifashion.lookbook.api.LookbookStatus.STYLING;

/**
 * The user's unit of work: one anchor garment turned into a carousel and a reel. Aggregate root.
 */
public final class Lookbook {

	/** L1: forward one step at a time, plus the few backward moves the UI offers (restyle, regenerate, re-edit). */
	private static final Map<LookbookStatus, Set<LookbookStatus>> ALLOWED = new EnumMap<>(LookbookStatus.class);

	static {
		ALLOWED.put(DRAFT, EnumSet.of(ANALYZING, STYLING));
		ALLOWED.put(ANALYZING, EnumSet.of(STYLING));
		ALLOWED.put(STYLING, EnumSet.of(OUTFITS_APPROVED));
		ALLOWED.put(OUTFITS_APPROVED, EnumSet.of(MODEL_READY, STYLING));
		ALLOWED.put(MODEL_READY, EnumSet.of(GENERATING, STYLING));
		ALLOWED.put(GENERATING, EnumSet.of(REVIEW));
		ALLOWED.put(REVIEW, EnumSet.of(COMPOSED, GENERATING, STYLING));
		ALLOWED.put(COMPOSED, EnumSet.of(EXPORTED, GENERATING, REVIEW));
		ALLOWED.put(EXPORTED, EnumSet.of(COMPOSED, GENERATING));
	}

	private final UUID id;
	private final UUID anchorGarmentId;
	private final Instant createdAt;
	private final int version;
	private String title;
	private LookbookStatus status;
	private StylePreset stylePreset;
	private GenderMode genderMode;
	private boolean aiDisclosure;
	private Instant archivedAt;
	private Instant updatedAt;

	private Lookbook(Snapshot s) {
		this.id = Objects.requireNonNull(s.id());
		this.anchorGarmentId = Objects.requireNonNull(s.anchorGarmentId());
		this.createdAt = s.createdAt();
		this.version = s.version();
		this.title = validTitle(s.title());
		this.status = Objects.requireNonNull(s.status());
		this.stylePreset = Objects.requireNonNull(s.stylePreset());
		this.genderMode = Objects.requireNonNull(s.genderMode());
		this.aiDisclosure = s.aiDisclosure();
		this.archivedAt = s.archivedAt();
		this.updatedAt = s.updatedAt();
	}

	public static Lookbook start(UUID id, String title, UUID anchorGarmentId, StylePreset preset, GenderMode genderMode,
			Instant now) {
		return new Lookbook(new Snapshot(id, title, anchorGarmentId, DRAFT, preset, genderMode, true, null, now, now, 0));
	}

	public static Lookbook restore(Snapshot s) {
		return new Lookbook(s);
	}

	public void advanceTo(LookbookStatus target, Instant now) {
		if (target == status) {
			return;
		}
		if (!ALLOWED.getOrDefault(status, Set.of()).contains(target)) {
			throw new DomainException("LOOKBOOK_INVALID_TRANSITION", "lookbook " + id + " cannot go from " + status + " to " + target);
		}
		status = target;
		updatedAt = now;
	}

	public void rename(String title, Instant now) {
		this.title = validTitle(title);
		updatedAt = now;
	}

	public void archive(Instant now) {
		archivedAt = now;
		updatedAt = now;
	}

	private static String validTitle(String title) {
		if (title == null || title.isBlank() || title.strip().length() > 80) {
			throw new DomainException("LOOKBOOK_TITLE", "title must be 1..80 characters");
		}
		return title.strip();
	}

	public UUID id() {
		return id;
	}

	public LookbookStatus status() {
		return status;
	}

	public Snapshot snapshot() {
		return new Snapshot(id, title, anchorGarmentId, status, stylePreset, genderMode, aiDisclosure, archivedAt, createdAt,
				updatedAt, version);
	}

	public record Snapshot(UUID id, String title, UUID anchorGarmentId, LookbookStatus status, StylePreset stylePreset,
			GenderMode genderMode, boolean aiDisclosure, Instant archivedAt, Instant createdAt, Instant updatedAt,
			int version) {
	}

}
