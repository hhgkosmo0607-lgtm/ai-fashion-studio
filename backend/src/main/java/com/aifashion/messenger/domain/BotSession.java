package com.aifashion.messenger.domain;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

import com.aifashion.platform.DomainException;

/** Tracks one chat's progress and durable delivery checkpoints. */
public class BotSession {

	public enum DeliveredPart { ALBUM, FILES, VIDEO }

	private final UUID id;
	private final long chatId;
	private final UUID lookbookId;
	private final UUID garmentId;
	private final Mode mode;
	private final String notes;
	private final Instant createdAt;
	private Stage stage;
	private String lastNotice;
	private String pendingQuestion;
	private int analysisRetries;
	private String failure;
	private boolean finalApproved;
	private final EnumSet<DeliveredPart> deliveredParts;
	private Instant updatedAt;
	private long version;

	public BotSession(UUID id, long chatId, UUID lookbookId, UUID garmentId, Mode mode, Stage stage, String notes,
			String lastNotice, String pendingQuestion, int analysisRetries, String failure, Instant createdAt,
			Instant updatedAt, long version, boolean finalApproved, Set<DeliveredPart> deliveredParts) {
		this.id = id;
		this.chatId = chatId;
		this.lookbookId = lookbookId;
		this.garmentId = garmentId;
		this.mode = mode;
		this.stage = stage;
		this.notes = notes;
		this.lastNotice = lastNotice;
		this.pendingQuestion = pendingQuestion;
		this.analysisRetries = analysisRetries;
		this.failure = failure;
		this.finalApproved = finalApproved;
		this.deliveredParts = deliveredParts.isEmpty() ? EnumSet.noneOf(DeliveredPart.class) : EnumSet.copyOf(deliveredParts);
		this.createdAt = createdAt;
		this.updatedAt = updatedAt;
		this.version = version;
	}

	public static BotSession start(long chatId, UUID lookbookId, UUID garmentId, Mode mode, String notes, Instant now) {
		return new BotSession(UUID.randomUUID(), chatId, lookbookId, garmentId, mode, Stage.ANALYZING, notes,
				null, null, 0, null, now, now, 0, false, Set.of());
	}

	private void mutable() {
		if (!active()) {
			throw new DomainException("BOT_SESSION_FINISHED", "session is finished");
		}
	}

	public boolean active() {
		return stage != Stage.DELIVERED && stage != Stage.FAILED && stage != Stage.CANCELLED;
	}
	public void advanceTo(Stage value) {
		mutable();
		stage = value;
	}
	public boolean notice(String key) {
		mutable();
		if (key.equals(lastNotice)) {
			return false;
		}
		lastNotice = key;
		return true;
	}
	public void ask(String key) {
		mutable();
		pendingQuestion = key;
	}
	public void answer() {
		mutable();
		pendingQuestion = null;
	}
	public void approveFinal() {
		mutable();
		finalApproved = true;
	}
	public void retriedAnalysis() {
		mutable();
		analysisRetries++;
	}
	public void fail(String reason) {
		mutable();
		failure = reason;
		stage = Stage.FAILED;
	}
	public void cancel() {
		mutable();
		stage = Stage.CANCELLED;
	}
	public void deliver() {
		mutable();
		stage = Stage.DELIVERED;
	}
	public void delivered(DeliveredPart part) {
		mutable();
		deliveredParts.add(part);
	}
	public boolean hasDelivered(DeliveredPart part) {
		return deliveredParts.contains(part);
	}
	public Set<DeliveredPart> deliveredParts() {
		return Set.copyOf(deliveredParts);
	}
	public boolean finalApproved() {
		return finalApproved;
	}
	public void updated(Instant now) {
		updatedAt = now;
	}
	public void incrementVersion() {
		version++;
	}
	public UUID id() {
		return id;
	}
	public long chatId() {
		return chatId;
	}
	public UUID lookbookId() {
		return lookbookId;
	}
	public UUID garmentId() {
		return garmentId;
	}
	public Mode mode() {
		return mode;
	}
	public Stage stage() {
		return stage;
	}
	public String notes() {
		return notes;
	}
	public String lastNotice() {
		return lastNotice;
	}
	public String pendingQuestion() {
		return pendingQuestion;
	}
	public int analysisRetries() {
		return analysisRetries;
	}
	public String failure() {
		return failure;
	}
	public Instant createdAt() {
		return createdAt;
	}
	public Instant updatedAt() {
		return updatedAt;
	}
	public long version() {
		return version;
	}
}
