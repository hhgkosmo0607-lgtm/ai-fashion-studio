package com.aifashion.wardrobe.application;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.platform.DomainException;
import com.aifashion.platform.Hashes;
import com.aifashion.platform.NotFoundException;
import com.aifashion.platform.id.Ids;
import com.aifashion.platform.storage.FileStorage;
import com.aifashion.platform.storage.StorageKey;
import com.aifashion.wardrobe.api.GarmentCategory;
import com.aifashion.wardrobe.api.GarmentImageRef;
import com.aifashion.wardrobe.api.GarmentStatus;
import com.aifashion.wardrobe.api.GarmentUploaded;
import com.aifashion.wardrobe.api.GarmentView;
import com.aifashion.wardrobe.api.OwnershipStatus;
import com.aifashion.wardrobe.api.Wardrobe;
import com.aifashion.wardrobe.application.port.GarmentRepository;
import com.aifashion.wardrobe.application.port.ImagePreprocessor;
import com.aifashion.wardrobe.domain.CropBox;
import com.aifashion.wardrobe.domain.Garment;
import com.aifashion.wardrobe.domain.GarmentImage;
import com.aifashion.wardrobe.domain.ImageKind;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WardrobeService implements Wardrobe {

	static final int MAX_UPLOAD_BYTES = 30 * 1024 * 1024;

	private final GarmentRepository garments;
	private final ImagePreprocessor preprocessor;
	private final FileStorage storage;
	private final ApplicationEventPublisher events;
	private final Clock clock;

	WardrobeService(GarmentRepository garments, ImagePreprocessor preprocessor, FileStorage storage,
			ApplicationEventPublisher events, Clock clock) {
		this.garments = garments;
		this.preprocessor = preprocessor;
		this.storage = storage;
		this.events = events;
		this.clock = clock;
	}

	public sealed interface UploadResult {

		GarmentView garment();

		record Created(GarmentView garment) implements UploadResult {
		}

		/** G3: the same file was uploaded before; nothing new was stored. */
		record Duplicate(GarmentView garment) implements UploadResult {
		}

	}

	@Transactional
	public UploadResult upload(byte[] bytes, String displayName, OwnershipStatus ownership, String sourceNote) {
		if (bytes.length == 0 || bytes.length > MAX_UPLOAD_BYTES) {
			throw new DomainException("UPLOAD_SIZE", "upload must be between 1 byte and 30 MB");
		}
		String sha = Hashes.sha256(bytes);
		Optional<UUID> existing = garments.findGarmentIdByOriginalSha256(sha);
		if (existing.isPresent()) {
			return new UploadResult.Duplicate(view(load(existing.get())));
		}
		var prepared = preprocessor.prepare(bytes);
		UUID garmentId = Ids.newId(clock);
		UUID originalId = Ids.newId(clock);
		UUID normalizedId = Ids.newId(clock);
		var original = store(garmentId, originalId, extension(prepared.originalMime()), bytes, prepared.originalMime(),
				prepared.originalWidth(), prepared.originalHeight());
		var normalized = store(garmentId, normalizedId, "png", prepared.normalizedPng(), "image/png", prepared.width(),
				prepared.height());
		Garment garment = Garment.upload(garmentId, nameOrDefault(displayName), ownership, sourceNote, original, normalized,
				clock.instant());
		garments.insert(garment);
		events.publishEvent(new GarmentUploaded(garmentId, normalizedId));
		return new UploadResult.Created(view(garment));
	}

	@Override
	@Transactional
	public GarmentView uploadCapture(byte[] bytes, String sourceNote) {
		return upload(bytes, null, OwnershipStatus.WISHLIST, sourceNote).garment();
	}

	@Override
	@Transactional
	public GarmentView registerOwned(byte[] bytes, String sourceNote) {
		return upload(bytes, null, OwnershipStatus.OWNED, sourceNote).garment();
	}

	/** Swatch size: the same 3:4 as the garment cards in the app. */
	private static final int SWATCH_WIDTH = 600;
	private static final int SWATCH_HEIGHT = 800;
	static final String DESCRIBED_NOTE = "AI 제안";

	@Override
	@Transactional
	public GarmentView addDescribed(String nameKo, GarmentCategory category, String hex, String sourceNote) {
		String name = nameKo == null ? "" : nameKo.strip();
		if (name.isEmpty()) {
			throw new DomainException("DESCRIBED_NAME", "a described item needs a name");
		}
		name = name.length() > 80 ? name.substring(0, 80) : name;
		byte[] png = swatch(hex);
		String sha = Hashes.sha256(png);
		String finalName = name;
		// the same item kept twice (two taps, or the same pick in two sets) stays one garment
		for (var g : activeGarments()) {
			if (g.ownership() == OwnershipStatus.WISHLIST && g.displayName().equals(finalName) && g.category() == category
					&& g.sourceNote() != null && g.sourceNote().startsWith(DESCRIBED_NOTE)
					&& load(g.id()).snapshot().images().stream().anyMatch(i -> i.sha256().equals(sha))) {
				return g;
			}
		}
		UUID garmentId = Ids.newId(clock);
		var stored = store(garmentId, Ids.newId(clock), "png", png, "image/png", SWATCH_WIDTH, SWATCH_HEIGHT);
		String note = sourceNote == null || sourceNote.isBlank() ? DESCRIBED_NOTE : DESCRIBED_NOTE + " · " + sourceNote;
		Garment garment = Garment.described(garmentId, name, category, note, stored, clock.instant());
		garments.insert(garment);
		return view(garment);
	}

	static byte[] swatch(String hex) {
		java.awt.Color color = new java.awt.Color(0xD9D2C5);
		if (hex != null && hex.matches("#[0-9A-Fa-f]{6}")) {
			color = new java.awt.Color(Integer.parseInt(hex.substring(1), 16));
		}
		var image = new java.awt.image.BufferedImage(SWATCH_WIDTH, SWATCH_HEIGHT, java.awt.image.BufferedImage.TYPE_INT_RGB);
		var g = image.createGraphics();
		try {
			g.setColor(color);
			g.fillRect(0, 0, SWATCH_WIDTH, SWATCH_HEIGHT);
		}
		finally {
			g.dispose();
		}
		try (var out = new java.io.ByteArrayOutputStream()) {
			javax.imageio.ImageIO.write(image, "png", out);
			return out.toByteArray();
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	@Override
	@Transactional
	public GarmentImageRef addSizeChart(UUID garmentId, byte[] bytes) {
		if (bytes.length == 0 || bytes.length > MAX_UPLOAD_BYTES) {
			throw new DomainException("UPLOAD_SIZE", "upload must be between 1 byte and 30 MB");
		}
		Garment garment = load(garmentId);
		var prepared = preprocessor.prepare(bytes);
		var stored = store(garmentId, Ids.newId(clock), "png", prepared.normalizedPng(), "image/png", prepared.width(),
				prepared.height());
		GarmentImage image = garment.attachSizeChart(stored, clock.instant());
		garments.update(garment);
		return ref(garmentId, image);
	}

	@Transactional
	public GarmentView crop(UUID garmentId, UUID parentImageId, CropBox box) {
		Garment garment = load(garmentId);
		GarmentImage parent = garment.image(parentImageId)
			.orElseThrow(() -> new NotFoundException("image", parentImageId));
		byte[] croppedPng = preprocessor.crop(read(parent.storageKey()), box.x0(), box.y0(), box.x1(), box.y1());
		UUID cropId = Ids.newId(clock);
		var dims = pngSize(croppedPng);
		var stored = store(garmentId, cropId, "png", croppedPng, "image/png", dims[0], dims[1]);
		garment.crop(parentImageId, box, stored, clock.instant());
		garments.update(garment);
		return view(garment);
	}

	@Transactional
	public GarmentView update(UUID garmentId, String displayName, OwnershipStatus ownership, String sourceNote) {
		Garment garment = load(garmentId);
		if (displayName != null) {
			garment.rename(displayName, clock.instant());
		}
		if (ownership != null) {
			garment.changeOwnership(ownership, clock.instant());
		}
		if (sourceNote != null) {
			garment.editSourceNote(sourceNote, clock.instant());
		}
		garments.update(garment);
		return view(garment);
	}

	@Transactional
	public GarmentView archive(UUID garmentId) {
		Garment garment = load(garmentId);
		garment.archive(clock.instant());
		garments.update(garment);
		return view(garment);
	}

	@Transactional(readOnly = true)
	public List<GarmentView> list(GarmentStatus status, OwnershipStatus ownership, GarmentCategory category,
			boolean includeArchived) {
		var filter = new GarmentRepository.Filter(status, ownership, category, includeArchived);
		return garments.list(filter).stream().map(WardrobeService::view).toList();
	}

	/** Image bytes for the phone (thumbnails, previews) and for AI adapters. */
	public Optional<InputStream> imageContent(UUID imageId) {
		return image(imageId).flatMap(ref -> storage.read(new StorageKey(ref.storageKey())));
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<GarmentView> find(UUID garmentId) {
		return garments.findById(garmentId).map(WardrobeService::view);
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<GarmentImageRef> image(UUID imageId) {
		return garments.findByImageId(imageId).flatMap(g -> g.image(imageId).map(i -> ref(g.id(), i)));
	}

	@Override
	@Transactional(readOnly = true)
	public List<GarmentView> activeGarments() {
		return list(GarmentStatus.ACTIVE, null, null, false);
	}

	@Override
	@Transactional
	public void activate(UUID garmentId, GarmentCategory category) {
		Garment garment = load(garmentId);
		garment.activate(category, clock.instant());
		garments.update(garment);
	}

	private Garment load(UUID garmentId) {
		return garments.findById(garmentId).orElseThrow(() -> new NotFoundException("garment", garmentId));
	}

	private GarmentImage.Stored store(UUID garmentId, UUID imageId, String ext, byte[] bytes, String mime, int width,
			int height) {
		var key = StorageKey.of("garments", garmentId.toString(), imageId + "." + ext);
		storage.write(key, new ByteArrayInputStream(bytes));
		return new GarmentImage.Stored(imageId, key.value(), Hashes.sha256(bytes), mime, width, height, bytes.length);
	}

	private byte[] read(String key) {
		try (InputStream in = storage.read(new StorageKey(key))
			.orElseThrow(() -> new DomainException("IMAGE_MISSING", "stored image is missing: " + key))) {
			return in.readAllBytes();
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static int[] pngSize(byte[] png) {
		// IHDR is always the first chunk: width and height are big-endian ints at offsets 16 and 20
		return new int[] { java.nio.ByteBuffer.wrap(png, 16, 4).getInt(), java.nio.ByteBuffer.wrap(png, 20, 4).getInt() };
	}

	private static String extension(String mime) {
		return switch (mime) {
			case "image/jpeg" -> "jpg";
			case "image/png" -> "png";
			case "image/webp" -> "webp";
			case "image/heic" -> "heic";
			default -> "bin";
		};
	}

	private static String nameOrDefault(String name) {
		return name == null || name.isBlank() ? "새 옷" : name;
	}

	static GarmentView view(Garment garment) {
		var s = garment.snapshot();
		return new GarmentView(s.id(), s.displayName(), s.ownership(), s.category(), s.status(), s.sourceNote(),
				garment.primaryImage().id(),
				s.images().stream().filter(i -> i.kind() != ImageKind.ORIGINAL).map(i -> ref(s.id(), i)).toList(),
				s.createdAt());
	}

	private static GarmentImageRef ref(UUID garmentId, GarmentImage i) {
		return new GarmentImageRef(i.id(), garmentId, i.kind().name(), i.storageKey(), i.mime(), i.width(), i.height());
	}

}
