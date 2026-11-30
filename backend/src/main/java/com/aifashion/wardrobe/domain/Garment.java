package com.aifashion.wardrobe.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.platform.DomainException;
import com.aifashion.wardrobe.api.GarmentCategory;
import com.aifashion.wardrobe.api.GarmentStatus;
import com.aifashion.wardrobe.api.OwnershipStatus;

/**
 * A piece of clothing the user uploaded, with all its image versions. Aggregate root.
 */
public final class Garment {

	private static final int MAX_NAME = 80;

	private final UUID id;
	private final Instant createdAt;
	private final int version;
	private final List<GarmentImage> images;
	private String displayName;
	private OwnershipStatus ownership;
	private GarmentCategory category;
	private GarmentStatus status;
	private String sourceNote;
	private Instant archivedAt;
	private Instant updatedAt;

	private Garment(Snapshot s) {
		this.id = Objects.requireNonNull(s.id());
		this.createdAt = s.createdAt();
		this.version = s.version();
		this.images = new ArrayList<>(s.images());
		this.displayName = validName(s.displayName());
		this.ownership = Objects.requireNonNull(s.ownership());
		this.category = s.category();
		this.status = Objects.requireNonNull(s.status());
		this.sourceNote = s.sourceNote();
		this.archivedAt = s.archivedAt();
		this.updatedAt = s.updatedAt();
		if (images.isEmpty()) {
			throw new IllegalStateException("garment " + id + " has no images");
		}
		if (images.stream().filter(GarmentImage::primary).count() != 1) {
			throw new IllegalStateException("garment " + id + " needs exactly one primary image");
		}
	}

	/** A new upload: the original bytes plus the normalized copy, which becomes the primary image. */
	public static Garment upload(UUID id, String displayName, OwnershipStatus ownership, String sourceNote,
			GarmentImage.Stored original, GarmentImage.Stored normalized, Instant now) {
		var originalImage = new GarmentImage(original.id(), ImageKind.ORIGINAL, 1, null, original.storageKey(),
				original.sha256(), original.mime(), original.width(), original.height(), original.bytes(), null, false);
		var normalizedImage = new GarmentImage(normalized.id(), ImageKind.NORMALIZED, 2, null, normalized.storageKey(),
				normalized.sha256(), normalized.mime(), normalized.width(), normalized.height(), normalized.bytes(), null, true);
		return new Garment(new Snapshot(id, displayName, ownership, null, GarmentStatus.DRAFT, sourceNote, null, now, now, 0,
				List.of(originalImage, normalizedImage)));
	}

	/**
	 * An item the AI only described ("살 만한 것") that the user wants to remember: a wishlist garment with no photo of
	 * its own, so its one image is a plain color swatch. It needs no reading by the AI (nothing to read in a swatch),
	 * so it is usable for styling at once.
	 */
	public static Garment described(UUID id, String displayName, GarmentCategory category, String sourceNote,
			GarmentImage.Stored swatch, Instant now) {
		var image = new GarmentImage(swatch.id(), ImageKind.NORMALIZED, 1, null, swatch.storageKey(), swatch.sha256(),
				swatch.mime(), swatch.width(), swatch.height(), swatch.bytes(), null, true);
		return new Garment(new Snapshot(id, displayName, OwnershipStatus.WISHLIST, Objects.requireNonNull(category),
				GarmentStatus.ACTIVE, sourceNote, null, now, now, 0, List.of(image)));
	}

	public static Garment restore(Snapshot snapshot) {
		return new Garment(snapshot);
	}

	/** Adds a crop of an existing image as the next version and makes it the primary image. */
	public GarmentImage crop(UUID parentImageId, CropBox box, GarmentImage.Stored cropped, Instant now) {
		requireNotArchived();
		GarmentImage parent = image(parentImageId)
			.orElseThrow(() -> new DomainException("IMAGE_NOT_IN_GARMENT", "image " + parentImageId + " is not part of " + id));
		if (parent.kind() == ImageKind.ORIGINAL) {
			throw new DomainException("CROP_FROM_ORIGINAL", "crop the normalized image, not the original upload");
		}
		int nextVersion = images.stream().mapToInt(GarmentImage::version).max().orElse(0) + 1;
		var crop = new GarmentImage(cropped.id(), ImageKind.GARMENT_CROP, nextVersion, parent.id(), cropped.storageKey(),
				cropped.sha256(), cropped.mime(), cropped.width(), cropped.height(), cropped.bytes(), box, true);
		images.replaceAll(i -> i.asPrimary(false));
		images.add(crop);
		updatedAt = now;
		return crop;
	}

	/** Keeps a size chart screenshot next to the garment's photos; it never becomes the primary image. */
	public GarmentImage attachSizeChart(GarmentImage.Stored chart, Instant now) {
		requireNotArchived();
		int nextVersion = images.stream().mapToInt(GarmentImage::version).max().orElse(0) + 1;
		var image = new GarmentImage(chart.id(), ImageKind.SIZE_CHART, nextVersion, null, chart.storageKey(), chart.sha256(),
				chart.mime(), chart.width(), chart.height(), chart.bytes(), null, false);
		images.add(image);
		updatedAt = now;
		return image;
	}

	/** The confirmed analysis sets the category; from now on styling may use this garment. */
	public void activate(GarmentCategory category, Instant now) {
		requireNotArchived();
		this.category = Objects.requireNonNull(category);
		this.status = GarmentStatus.ACTIVE;
		updatedAt = now;
	}

	public void rename(String displayName, Instant now) {
		this.displayName = validName(displayName);
		updatedAt = now;
	}

	public void changeOwnership(OwnershipStatus ownership, Instant now) {
		this.ownership = Objects.requireNonNull(ownership);
		updatedAt = now;
	}

	public void editSourceNote(String note, Instant now) {
		this.sourceNote = note == null || note.isBlank() ? null : note.strip();
		updatedAt = now;
	}

	/** G2: archived garments disappear from new styling, but existing outfits keep pointing at them. */
	public void archive(Instant now) {
		if (status == GarmentStatus.ARCHIVED) {
			return;
		}
		status = GarmentStatus.ARCHIVED;
		archivedAt = now;
		updatedAt = now;
	}

	public Optional<GarmentImage> image(UUID imageId) {
		return images.stream().filter(i -> i.id().equals(imageId)).findFirst();
	}

	public GarmentImage primaryImage() {
		return images.stream().filter(GarmentImage::primary).findFirst().orElseThrow();
	}

	public GarmentImage original() {
		return images.stream().filter(i -> i.kind() == ImageKind.ORIGINAL).findFirst().orElseThrow();
	}

	private void requireNotArchived() {
		if (status == GarmentStatus.ARCHIVED) {
			throw new DomainException("GARMENT_ARCHIVED", "garment " + id + " is archived");
		}
	}

	private static String validName(String name) {
		if (name == null || name.isBlank()) {
			throw new DomainException("GARMENT_NAME_REQUIRED", "a garment needs a name");
		}
		String stripped = name.strip();
		if (stripped.length() > MAX_NAME) {
			throw new DomainException("GARMENT_NAME_TOO_LONG", "name longer than " + MAX_NAME + " characters");
		}
		return stripped;
	}

	public UUID id() {
		return id;
	}

	public GarmentStatus status() {
		return status;
	}

	public List<GarmentImage> images() {
		return Collections.unmodifiableList(images);
	}

	public Snapshot snapshot() {
		return new Snapshot(id, displayName, ownership, category, status, sourceNote, archivedAt, createdAt, updatedAt,
				version, List.copyOf(images));
	}

	public record Snapshot(UUID id, String displayName, OwnershipStatus ownership, GarmentCategory category,
			GarmentStatus status, String sourceNote, Instant archivedAt, Instant createdAt, Instant updatedAt, int version,
			List<GarmentImage> images) {
	}

}
