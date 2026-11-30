package com.aifashion.styling.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.aifashion.platform.DomainException;

/**
 * A set of closet looks made in one AI call (docs/PLAN-CLOSET.md §1, §0.1).
 * <ul>
 * <li>ON_REQUEST: "코디 짜기" — looks from owned clothes and "buy this" looks, around an optional anchor garment</li>
 * <li>TODAY: the morning outfit for {@code forDate}, owned clothes only; the first look is the main one</li>
 * <li>PICK: the midday "worth buying" for {@code forDate}: looks that share one new item</li>
 * </ul>
 */
public final class ClosetSet {

	public enum Kind {
		ON_REQUEST(3, 3), TODAY(3, 0), PICK(0, 2);

		private final int owned;
		private final int buy;

		Kind(int owned, int buy) {
			this.owned = owned;
			this.buy = buy;
		}

		/** How many looks of each group the AI is asked for. */
		public int owned() {
			return owned;
		}

		public int buy() {
			return buy;
		}
	}

	public enum Status { SUGGESTING, READY, FAILED }

	public record Snapshot(UUID id, Kind kind, LocalDate forDate, UUID anchorGarmentId, String userNotes, Status status,
			UUID jobId, List<ClosetLook> looks, String notice, String failure, Instant createdAt, Instant updatedAt,
			int version) {
	}

	private final UUID id;
	private final Kind kind;
	private final LocalDate forDate;
	private final UUID anchorGarmentId;
	private final String userNotes;
	private Status status;
	private UUID jobId;
	private List<ClosetLook> looks;
	private String notice;
	private String failure;
	private final Instant createdAt;
	private Instant updatedAt;
	private final int version;

	private ClosetSet(Snapshot s) {
		this.id = Objects.requireNonNull(s.id());
		this.kind = Objects.requireNonNull(s.kind());
		if ((kind == Kind.ON_REQUEST) != (s.forDate() == null)) {
			throw new IllegalArgumentException("only daily sets have a date");
		}
		this.forDate = s.forDate();
		this.anchorGarmentId = s.anchorGarmentId();
		this.userNotes = s.userNotes() == null || s.userNotes().isBlank() ? null : s.userNotes().strip();
		this.status = s.status();
		this.jobId = s.jobId();
		this.looks = List.copyOf(s.looks());
		this.notice = s.notice();
		this.failure = s.failure();
		this.createdAt = s.createdAt();
		this.updatedAt = s.updatedAt();
		this.version = s.version();
	}

	public static ClosetSet start(UUID id, Kind kind, LocalDate forDate, UUID anchorGarmentId, String userNotes, Instant now) {
		if (userNotes != null && userNotes.length() > 300) {
			throw new DomainException("CLOSET_NOTES", "notes are at most 300 characters");
		}
		if (kind != Kind.ON_REQUEST && anchorGarmentId != null) {
			throw new IllegalArgumentException("daily sets have no anchor");
		}
		return new ClosetSet(new Snapshot(id, kind, forDate, anchorGarmentId, userNotes, Status.SUGGESTING, null, List.of(),
				null, null, now, now, 0));
	}

	public static ClosetSet restore(Snapshot s) {
		return new ClosetSet(s);
	}

	public void suggestingIn(UUID job) {
		this.jobId = job;
	}

	/** The looks that passed the policy; a set where none passed has failed. */
	public void accept(List<ClosetLook> valid, String noticeText, Instant now) {
		require(Status.SUGGESTING);
		if (valid.isEmpty()) {
			fail("CLOSET_NO_VALID_LOOK", now);
			this.notice = noticeText;
			return;
		}
		this.looks = List.copyOf(valid);
		this.notice = noticeText;
		this.status = Status.READY;
		this.updatedAt = now;
	}

	public void fail(String code, Instant now) {
		require(Status.SUGGESTING);
		this.failure = code;
		this.status = Status.FAILED;
		this.updatedAt = now;
	}

	/** A failed daily set asked for again from the app: the same set (one per day) is made once more. */
	public void retry(Instant now) {
		require(Status.FAILED);
		this.status = Status.SUGGESTING;
		this.failure = null;
		this.notice = null;
		this.updatedAt = now;
	}

	public void rate(int position, ClosetLook.Rating rating, Instant now) {
		require(Status.READY);
		List<ClosetLook> next = new ArrayList<>();
		boolean found = false;
		for (ClosetLook look : looks) {
			if (look.position() == position) {
				next.add(look.rated(rating));
				found = true;
			}
			else {
				next.add(look);
			}
		}
		if (!found) {
			throw new DomainException("CLOSET_LOOK_NOT_FOUND", "no look at position " + position);
		}
		this.looks = List.copyOf(next);
		this.updatedAt = now;
	}

	public ClosetLook look(int position) {
		return looks.stream().filter(l -> l.position() == position).findFirst()
			.orElseThrow(() -> new DomainException("CLOSET_LOOK_NOT_FOUND", "no look at position " + position));
	}

	private void require(Status expected) {
		if (status != expected) {
			throw new DomainException("CLOSET_INVALID_STATE", "set is " + status);
		}
	}

	public UUID id() {
		return id;
	}

	public Kind kind() {
		return kind;
	}

	public LocalDate forDate() {
		return forDate;
	}

	public UUID anchorGarmentId() {
		return anchorGarmentId;
	}

	public String userNotes() {
		return userNotes;
	}

	public Status status() {
		return status;
	}

	public List<ClosetLook> looks() {
		return looks;
	}

	public Snapshot snapshot() {
		return new Snapshot(id, kind, forDate, anchorGarmentId, userNotes, status, jobId, looks, notice, failure, createdAt,
				updatedAt, version);
	}

}
