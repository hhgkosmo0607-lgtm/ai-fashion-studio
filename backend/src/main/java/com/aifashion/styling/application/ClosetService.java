package com.aifashion.styling.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.jobs.api.JobRequest;
import com.aifashion.jobs.api.JobType;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.NotFoundException;
import com.aifashion.platform.id.Ids;
import com.aifashion.styling.api.ClosetSetView;
import com.aifashion.styling.application.port.ClosetRepository;
import com.aifashion.styling.domain.BuyPicks;
import com.aifashion.styling.domain.ClosetLook;
import com.aifashion.styling.domain.ClosetSet;
import com.aifashion.styling.domain.OutfitItem;
import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.WardrobeSnapshot;
import com.aifashion.wardrobe.api.GarmentCategory;
import com.aifashion.wardrobe.api.GarmentView;
import com.aifashion.wardrobe.api.Wardrobe;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use cases of the closet looks (docs/PLAN-CLOSET.md): make a set on request, make sure today's morning outfit and
 * midday pick exist, rate a look, say what was worn. The AI call runs in {@link ClosetJobs}.
 */
@Service
public class ClosetService {

	/** Fewer owned garments than this per needed slot cannot make three different looks. */
	static final int MIN_TOPS_AND_BOTTOMS = 2;

	private final ClosetRepository sets;
	private final StylingService styling;
	private final Wardrobe wardrobe;
	private final Jobs jobs;
	private final Clock clock;
	private final ZoneId zone;

	ClosetService(ClosetRepository sets, StylingService styling, Wardrobe wardrobe, Jobs jobs, Clock clock,
			@Value("${app.closet.zone:Asia/Seoul}") ZoneId zone) {
		this.sets = sets;
		this.styling = styling;
		this.wardrobe = wardrobe;
		this.jobs = jobs;
		this.clock = clock;
		this.zone = zone;
	}

	public LocalDate today() {
		return LocalDate.now(clock.withZone(zone));
	}

	/** "코디 짜기": looks from owned clothes and "buy this" looks, around a garment when one is given. */
	@Transactional
	public ClosetSetView request(UUID anchorGarmentId, String userNotes) {
		WardrobeSnapshot wardrobe = styling.snapshot();
		if (anchorGarmentId != null && wardrobe.find(anchorGarmentId).isEmpty()) {
			throw new DomainException("ANCHOR_NOT_CONFIRMED", "the chosen garment is not in the wardrobe or not analyzed yet");
		}
		requireEnough(wardrobe);
		ClosetSet set = ClosetSet.start(Ids.newId(clock), ClosetSet.Kind.ON_REQUEST, null, anchorGarmentId, userNotes,
				clock.instant());
		sets.insert(set);
		return enqueue(set);
	}

	/**
	 * The morning outfit or the midday pick for {@code day}: the existing one, or a new one being made. Called by the
	 * clock and by the app; the unique day index makes a second call harmless.
	 */
	@Transactional
	public Optional<ClosetSetView> ensureDaily(ClosetSet.Kind kind, LocalDate day) {
		return ensureDaily(kind, day, false);
	}

	/**
	 * @param retryFailed the app asked: a set that failed today is made once more. The clock never retries, so a set
	 *        that keeps failing does not spend a call every five minutes
	 */
	@Transactional
	public Optional<ClosetSetView> ensureDaily(ClosetSet.Kind kind, LocalDate day, boolean retryFailed) {
		if (kind == ClosetSet.Kind.ON_REQUEST) {
			throw new IllegalArgumentException("not a daily kind");
		}
		Optional<ClosetSet> existing = sets.daily(kind, day);
		if (existing.isPresent() && retryFailed && existing.get().status() == ClosetSet.Status.FAILED) {
			ClosetSet failed = existing.get();
			failed.retry(clock.instant());
			sets.update(failed);
			return Optional.of(enqueue(sets.findById(failed.id()).orElseThrow()));
		}
		if (existing.isPresent()) {
			return existing.map(this::view);
		}
		WardrobeSnapshot wardrobe = styling.snapshot();
		if (!enough(wardrobe)) {
			return Optional.empty();
		}
		ClosetSet set = ClosetSet.start(Ids.newId(clock), kind, day, null, null, clock.instant());
		if (!sets.insert(set)) {
			return sets.daily(kind, day).map(this::view);
		}
		return Optional.of(enqueue(set));
	}

	@Transactional(readOnly = true)
	public Optional<ClosetSetView> daily(ClosetSet.Kind kind, LocalDate day) {
		return sets.daily(kind, day).map(this::view);
	}

	@Transactional(readOnly = true)
	public ClosetSetView find(UUID id) {
		return view(load(id));
	}

	@Transactional(readOnly = true)
	public List<ClosetSetView> recent(int limit) {
		return sets.recent(ClosetSet.Kind.ON_REQUEST, Math.clamp(limit, 1, 50)).stream().map(this::view).toList();
	}

	@Transactional
	public ClosetSetView rate(UUID id, int position, ClosetLook.Rating rating) {
		ClosetSet set = load(id);
		set.rate(position, rating, clock.instant());
		sets.update(set);
		return view(set);
	}

	/** "이거 입음": what was worn; it keeps the next mornings from repeating it. */
	@Transactional
	public ClosetSetView worn(UUID id, int position) {
		ClosetSet set = load(id);
		ClosetLook look = set.look(position);
		var owned = look.items().stream().filter(OutfitItem::fromWardrobe).map(OutfitItem::garmentId).toList();
		// a morning outfit is worn on its own day; a set on request on the day it is tapped
		LocalDate day = set.kind() == ClosetSet.Kind.TODAY ? set.forDate() : today();
		sets.worn(day, set.id(), position, owned, clock.instant());
		return view(set);
	}

	private ClosetSetView enqueue(ClosetSet set) {
		// a new key per try: a set can fail with a finished job (no look passed the rules), which the same key would return
		var job = jobs.enqueue(new JobRequest(JobType.SUGGEST_CLOSET_LOOKS,
				"CLOSET:" + set.id() + ":" + set.snapshot().updatedAt().toEpochMilli(), null, "closet_set", set.id(),
				null, set.kind() == ClosetSet.Kind.ON_REQUEST ? 5 : 3, false, null));
		set.suggestingIn(job.id());
		sets.update(set);
		return view(sets.findById(set.id()).orElseThrow());
	}

	private ClosetSet load(UUID id) {
		return sets.findById(id).orElseThrow(() -> new NotFoundException("closet set", id));
	}

	private static boolean enough(WardrobeSnapshot wardrobe) {
		long tops = wardrobe.entries().stream().filter(e -> e.owned() && !e.archived()
				&& (e.slot() == com.aifashion.styling.domain.Slot.TOP || e.slot() == com.aifashion.styling.domain.Slot.DRESS)).count();
		long bottoms = wardrobe.entries().stream().filter(e -> e.owned() && !e.archived()
				&& (e.slot() == com.aifashion.styling.domain.Slot.BOTTOM || e.slot() == com.aifashion.styling.domain.Slot.DRESS)).count();
		return tops >= MIN_TOPS_AND_BOTTOMS && bottoms >= MIN_TOPS_AND_BOTTOMS;
	}

	private static void requireEnough(WardrobeSnapshot wardrobe) {
		if (!enough(wardrobe)) {
			throw new DomainException("WARDROBE_INSUFFICIENT",
					"register at least " + MIN_TOPS_AND_BOTTOMS + " owned tops and " + MIN_TOPS_AND_BOTTOMS + " owned bottoms (or dresses)");
		}
	}

	/**
	 * "사고 싶은 옷에 넣기" for an item of "살 만한 것" that the AI only described: it becomes a wishlist garment (a color
	 * swatch for a photo), so the next sets can build "buy this" looks around it.
	 *
	 * @param index the item's place in the set's picks, from 0, as the app shows them
	 */
	@Transactional
	public GarmentView keepPick(UUID setId, int index) {
		ClosetSet set = sets.findById(setId).orElseThrow(() -> new NotFoundException("closet set", setId));
		var picks = BuyPicks.of(set.snapshot().looks(), styling.snapshot());
		if (index < 0 || index >= picks.size()) {
			throw new NotFoundException("pick " + index + " of closet set", setId);
		}
		OutfitItem item = picks.get(index).item();
		if (item.fromWardrobe()) {
			throw new DomainException("PICK_ALREADY_IN_WARDROBE", "this item is already in the wardrobe");
		}
		var s = item.suggestion();
		return wardrobe.addDescribed(s.descriptionKo(), category(item.slot()), s.hex(), null);
	}

	static GarmentCategory category(Slot slot) {
		return switch (slot) {
			case OUTER -> GarmentCategory.OUTER;
			case TOP, MID_LAYER -> GarmentCategory.TOP;
			case BOTTOM -> GarmentCategory.BOTTOM;
			case DRESS -> GarmentCategory.DRESS;
			case SHOES -> GarmentCategory.SHOES;
			case BAG -> GarmentCategory.BAG;
			case ACCESSORY, SCARF, EYEWEAR -> GarmentCategory.ACCESSORY;
		};
	}

	ClosetSetView view(ClosetSet set) {
		var s = set.snapshot();
		WardrobeSnapshot wardrobe = styling.snapshot();
		Integer worn = s.kind() == ClosetSet.Kind.TODAY ? sets.wornPosition(s.forDate(), s.id()).orElse(null) : null;
		return new ClosetSetView(s.id(), s.kind().name(), s.forDate(), s.anchorGarmentId(), s.userNotes(), s.status().name(),
				s.jobId(), s.notice(), s.failure(), s.createdAt(),
				s.looks().stream().map(l -> new ClosetSetView.ClosetLookView(l.position(), l.group().name(), l.titleKo(), l.why(),
						l.withThis(), l.palette().stream().map(p -> new ClosetSetView.ClosetColorView(p.nameKo(), p.hex())).toList(),
						l.items().stream().map(i -> item(i, wardrobe, s.anchorGarmentId())).toList(),
						l.rating() == null ? null : l.rating().name())).toList(),
				BuyPicks.of(s.looks(), wardrobe).stream()
					.map(p -> new ClosetSetView.ClosetPickView(item(p.item(), wardrobe, s.anchorGarmentId()), p.positions()))
					.toList(),
				worn);
	}

	private static ClosetSetView.ClosetItemView item(OutfitItem i, WardrobeSnapshot wardrobe, UUID anchor) {
		if (i.fromWardrobe()) {
			var entry = wardrobe.find(i.garmentId());
			return new ClosetSetView.ClosetItemView(i.slot().name(), i.garmentId(), entry.map(WardrobeSnapshot.Entry::nameKo).orElse(""),
					entry.map(WardrobeSnapshot.Entry::owned).orElse(false), i.garmentId().equals(anchor), null, null, null, null);
		}
		var g = i.suggestion();
		return new ClosetSetView.ClosetItemView(i.slot().name(), null, g.descriptionKo(), false, false, g.descriptionKo(), g.colorNameKo(),
				g.hex(), g.material());
	}

}
