package com.aifashion.styling.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

import com.aifashion.platform.DomainException;

/**
 * One round of styling for a lookbook: the inputs (mode, anchor, confirmed analysis) and the up-to-six outfits that
 * came back. A new revision replaces it; old revisions stay for history. Aggregate root.
 */
public final class StylingRequest {

	public enum Status {

		SUGGESTING, PROPOSED, FAILED

	}

	private final UUID id;
	private final UUID lookbookId;
	private final int revision;
	private final StylingMode mode;
	private final UUID anchorGarmentId;
	private final UUID anchorAnalysisId;
	private final boolean includeWishlist;
	private final String userNotes;
	private final Instant createdAt;
	private final int version;
	private final List<Outfit> outfits;
	private Status status;
	private boolean active;
	private String notice;
	private UUID jobId;
	private Instant updatedAt;

	private StylingRequest(Snapshot s) {
		this.id = Objects.requireNonNull(s.id());
		this.lookbookId = Objects.requireNonNull(s.lookbookId());
		this.revision = s.revision();
		this.mode = Objects.requireNonNull(s.mode());
		this.anchorGarmentId = Objects.requireNonNull(s.anchorGarmentId());
		this.anchorAnalysisId = Objects.requireNonNull(s.anchorAnalysisId());
		this.includeWishlist = s.includeWishlist();
		this.userNotes = s.userNotes();
		this.createdAt = s.createdAt();
		this.version = s.version();
		this.outfits = new ArrayList<>(s.outfits());
		this.status = s.status();
		this.active = s.active();
		this.notice = s.notice();
		this.jobId = s.jobId();
		this.updatedAt = s.updatedAt();
	}

	public static StylingRequest open(UUID id, UUID lookbookId, int revision, StylingMode mode, UUID anchorGarmentId,
			UUID anchorAnalysisId, boolean includeWishlist, String userNotes, Instant now) {
		return new StylingRequest(new Snapshot(id, lookbookId, revision, mode, anchorGarmentId, anchorAnalysisId,
				includeWishlist, userNotes == null || userNotes.isBlank() ? null : userNotes.strip(), Status.SUGGESTING, true,
				null, null, now, now, 0, List.of()));
	}

	public static StylingRequest restore(Snapshot s) {
		return new StylingRequest(s);
	}

	public void attachJob(UUID jobId) {
		this.jobId = jobId;
	}

	/**
	 * Stores the outfits that passed the policy. Fewer than six is allowed; the notice tells the user why (O1).
	 */
	public void accept(List<OutfitDraft> valid, String notice, Supplier<UUID> ids, Instant now) {
		if (status != Status.SUGGESTING) {
			throw new DomainException("STYLING_INVALID_STATE", "styling " + id + " is " + status);
		}
		if (valid.stream().map(OutfitDraft::position).distinct().count() != valid.size()) {
			throw new DomainException("OUTFIT_POSITION_TAKEN", "two outfits for the same position");
		}
		for (OutfitDraft draft : valid) {
			outfits.add(new Outfit(ids.get(), draft, OutfitStatus.PROPOSED, 1, false, now, now));
		}
		outfits.sort(Comparator.comparingInt(Outfit::position));
		this.notice = notice;
		this.status = valid.isEmpty() ? Status.FAILED : Status.PROPOSED;
		this.updatedAt = now;
	}

	public void fail(String notice, Instant now) {
		this.status = Status.FAILED;
		this.notice = notice;
		this.updatedAt = now;
	}

	/** The user changed an outfit's items; the caller has already run the policy on the result. */
	public Outfit revise(int position, OutfitDraft content, Instant now) {
		Outfit outfit = outfit(position);
		if (content.position() != position) {
			throw new DomainException("OUTFIT_POSITION_MISMATCH", "content is for position " + content.position());
		}
		outfit.replaceContent(content, now);
		updatedAt = now;
		return outfit;
	}

	public void approve(int position, Instant now) {
		outfit(position).approve(now);
		updatedAt = now;
	}

	public void reject(int position, Instant now) {
		outfit(position).reject(now);
		updatedAt = now;
	}

	public boolean allApproved() {
		return !outfits.isEmpty() && outfits.stream().allMatch(o -> o.status() == OutfitStatus.APPROVED);
	}

	/** A newer revision takes over; this one is kept read-only. */
	public void retire(Instant now) {
		active = false;
		updatedAt = now;
	}

	private Outfit outfit(int position) {
		requireProposed();
		return outfits.stream()
			.filter(o -> o.position() == position)
			.findFirst()
			.orElseThrow(() -> new DomainException("OUTFIT_NOT_FOUND", "no outfit at position " + position));
	}

	private void requireProposed() {
		if (status != Status.PROPOSED || !active) {
			throw new DomainException("STYLING_INVALID_STATE", "styling " + id + " cannot be changed now (" + status + ")");
		}
	}

	public UUID id() {
		return id;
	}

	public UUID lookbookId() {
		return lookbookId;
	}

	public StylingMode mode() {
		return mode;
	}

	public UUID anchorGarmentId() {
		return anchorGarmentId;
	}

	public UUID anchorAnalysisId() {
		return anchorAnalysisId;
	}

	public boolean includeWishlist() {
		return includeWishlist;
	}

	public String userNotes() {
		return userNotes;
	}

	public Status status() {
		return status;
	}

	public List<Outfit> outfits() {
		return Collections.unmodifiableList(outfits);
	}

	public Snapshot snapshot() {
		return new Snapshot(id, lookbookId, revision, mode, anchorGarmentId, anchorAnalysisId, includeWishlist, userNotes,
				status, active, notice, jobId, createdAt, updatedAt, version, List.copyOf(outfits));
	}

	public record Snapshot(UUID id, UUID lookbookId, int revision, StylingMode mode, UUID anchorGarmentId,
			UUID anchorAnalysisId, boolean includeWishlist, String userNotes, Status status, boolean active, String notice,
			UUID jobId, Instant createdAt, Instant updatedAt, int version, List<Outfit> outfits) {
	}

}
