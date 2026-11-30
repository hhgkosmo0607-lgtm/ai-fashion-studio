package com.aifashion.styling.application;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.aifashion.styling.application.port.WeatherForecast;
import com.aifashion.styling.domain.ClosetLook;
import com.aifashion.styling.domain.ClosetPolicy;
import com.aifashion.styling.domain.ClosetSet;
import com.aifashion.styling.domain.OutfitItem;
import com.aifashion.styling.domain.PaletteColor;
import com.aifashion.styling.domain.SelectionViolation;
import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.SuggestedItem;
import com.aifashion.styling.domain.WardrobeSnapshot;
import com.aifashion.styling.domain.engine.Candidate;
import com.aifashion.styling.domain.engine.Context;
import com.aifashion.styling.domain.engine.Occasion;
import com.aifashion.styling.domain.engine.ScoredOutfit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Closet sets by the rule engine, no AI call: the morning look (SR-4), the midday pick (SR-6) and "코디 짜기" (SR-7).
 * Each gives the looks and notice to keep, or empty when the AI should make the set instead. Saving stays in
 * {@link ClosetJobs}.
 */
@Component
class ClosetRules {

	/** Looks made by the rules and the notice shown with them. */
	record Made(List<ClosetLook> looks, String notice) {
	}

	/** Words the notes may hold besides the occasion words and still be read by the rules ("출근룩", "하객 코디"). */
	private static final List<String> FILLER_WORDS = List.of("갈 때", "갈때", "코디", "룩", "용");

	private static final List<Map.Entry<String, Occasion>> OCCASION_WORDS = occasionWords();

	// the job's logger: the log lines read as before the split (SR-8)
	private static final Logger log = LoggerFactory.getLogger(ClosetJobs.class);

	private final EngineWardrobe engineWardrobe;
	private final EnginePick enginePick;
	private final ClosetPolicy policy = new ClosetPolicy();

	ClosetRules(EngineWardrobe engineWardrobe, EnginePick enginePick) {
		this.engineWardrobe = engineWardrobe;
		this.enginePick = enginePick;
	}

	/**
	 * The morning look. Empty when the engine finds nothing good enough or every look breaks the closet policy: the
	 * AI then makes the morning so it is never blank.
	 */
	Optional<Made> today(ClosetSet set, LocalDate day, WardrobeSnapshot wardrobe, WeatherForecast.DayWeather forecast,
			Set<Set<UUID>> recentSignatures) {
		long started = System.nanoTime();
		EngineWardrobe.Input input = engineWardrobe.input(day, wardrobe, forecast);
		int asked = set.kind().owned();
		List<ScoredOutfit> best = engineWardrobe.engine().best(input.wardrobe(), input.context(), asked);
		List<ClosetLook> looks = new ArrayList<>();
		for (ScoredOutfit outfit : best) {
			looks.add(look(ClosetLook.Group.OWNED, looks.size() + 1, outfit, wardrobe, input.colors(), Map.of(), Map.of(),
					null));
		}
		List<ClosetLook> valid = keepValid(set, looks, wardrobe, recentSignatures);
		log.info("closet today by rules: {} looks in {} ms", valid.size(), (System.nanoTime() - started) / 1_000_000);
		if (valid.isEmpty()) {
			return Optional.empty();
		}
		String notice = valid.size() < asked ? "옷이 더 있으면 코디가 늘어요" : null;
		return Optional.of(new Made(valid, notice));
	}

	/**
	 * The midday pick: two looks that both hold the one candidate worth buying. Empty when no candidate adds three
	 * good outfits or a look breaks the closet policy: the AI then picks.
	 */
	Optional<Made> pick(ClosetSet set, LocalDate day, WardrobeSnapshot wardrobe, WeatherForecast.DayWeather forecast,
			Set<Set<UUID>> recentSignatures) {
		long started = System.nanoTime();
		Optional<EnginePick.Choice> choice = enginePick.choose(day, wardrobe, forecast);
		log.info("closet pick by rules: {} in {} ms", choice.isPresent() ? "found" : "none",
				(System.nanoTime() - started) / 1_000_000);
		if (choice.isEmpty()) {
			return Optional.empty();
		}
		EnginePick.Choice c = choice.get();
		String withThis = "이게 있으면 좋은 코디 " + Math.round(c.pick().gain()) + "개가 새로 생겨요";
		List<ClosetLook> looks = new ArrayList<>();
		for (ScoredOutfit outfit : c.pick().looks()) {
			looks.add(look(ClosetLook.Group.BUY, looks.size() + 1, outfit, wardrobe, c.colors(), c.names(),
					c.suggested(), withThis));
		}
		// both looks share the pick, so one broken look leaves no pick: all or nothing
		if (!validate(set, looks, wardrobe, recentSignatures).isEmpty()) {
			return Optional.empty();
		}
		return Optional.of(new Made(looks, null));
	}

	/**
	 * "코디 짜기": three looks of the user's own clothes (with the chosen garment when it is owned), then up to three
	 * "이걸 사면" looks of different candidates. Empty when the notes ask for more than an occasion, or no owned look is
	 * made or passes the closet policy: the AI then makes the whole set, never half of it.
	 */
	Optional<Made> request(ClosetSet set, LocalDate day, WardrobeSnapshot wardrobe,
			WeatherForecast.DayWeather forecast, Set<Set<UUID>> recentSignatures) {
		Optional<Occasion> read = occasion(set.userNotes());
		if (read.isEmpty()) {
			return Optional.empty();
		}
		Occasion occasion = read.get();
		long started = System.nanoTime();
		EngineWardrobe.Input input = engineWardrobe.input(day, wardrobe, forecast, occasion, false);
		UUID anchor = set.anchorGarmentId();
		boolean ownedAnchor = anchor != null
				&& wardrobe.find(anchor).map(WardrobeSnapshot.Entry::owned).orElse(false);
		Context c = input.context();
		Context owned = new Context(c.day(), c.seed(), c.weather(), c.occasion(), c.recent(), c.coldOffsetC(),
				ownedAnchor ? anchor : null);
		List<ClosetLook> looks = new ArrayList<>();
		for (ScoredOutfit outfit : engineWardrobe.engine().best(input.wardrobe(), owned, set.kind().owned())) {
			looks.add(look(ClosetLook.Group.OWNED, looks.size() + 1, outfit, wardrobe, input.colors(), Map.of(),
					Map.of(), null));
		}
		if (looks.isEmpty()) {
			log.info("closet request by rules: no owned look in {} ms", (System.nanoTime() - started) / 1_000_000);
			return Optional.empty();
		}
		EnginePick.Offers offers = enginePick.offers(input, wardrobe, anchor, set.kind().buy());
		for (EnginePick.Offer offer : offers.offers()) {
			// at least one: the look shown is itself a good outfit the candidate makes
			String withThis = "이게 있으면 좋은 코디 " + Math.max(1, Math.round(offer.gain())) + "개가 새로 생겨요";
			looks.add(look(ClosetLook.Group.BUY, looks.size() + 1, offer.look(), wardrobe, offers.colors(),
					offers.names(), offers.suggested(), withThis));
		}
		List<ClosetLook> valid = keepValid(set, looks, wardrobe, recentSignatures);
		long ownedLooks = valid.stream().filter(l -> l.group() == ClosetLook.Group.OWNED).count();
		long buyLooks = valid.size() - ownedLooks;
		log.info("closet request by rules ({}): {} owned and {} buy looks in {} ms", occasion, ownedLooks, buyLooks,
				(System.nanoTime() - started) / 1_000_000);
		if (ownedLooks == 0) {
			return Optional.empty();
		}
		String notice = buyLooks == 0 ? "지금 옷장에 더할 만한 옷을 찾지 못했어요"
				: ownedLooks < set.kind().owned() ? "옷이 더 있으면 코디가 늘어요" : null;
		return Optional.of(new Made(valid, notice));
	}

	/**
	 * The occasion the notes ask for, when the rules can read them: DAILY for no notes, the first occasion word's
	 * occasion when nothing but occasion and filler words, spaces and punctuation is left. Empty otherwise (a colour,
	 * a mood …: the AI reads those).
	 */
	static Optional<Occasion> occasion(String notes) {
		if (notes == null || notes.isBlank()) {
			return Optional.of(Occasion.DAILY);
		}
		StringBuilder text = new StringBuilder(notes.toLowerCase(Locale.ROOT));
		int first = Integer.MAX_VALUE;
		Occasion found = Occasion.DAILY;
		// longest words first, blanked in place so the positions of the others stay put
		for (Map.Entry<String, Occasion> w : OCCASION_WORDS) {
			for (int i = text.indexOf(w.getKey()); i >= 0; i = text.indexOf(w.getKey(), i + 1)) {
				if (i < first) {
					first = i;
					found = w.getValue();
				}
				text.replace(i, i + w.getKey().length(), " ".repeat(w.getKey().length()));
			}
		}
		String rest = text.toString();
		for (String filler : FILLER_WORDS) {
			rest = rest.replace(filler, " ");
		}
		return rest.replaceAll("[\\s\\p{Punct}\\p{IsPunctuation}]", "").isEmpty() ? Optional.of(found)
				: Optional.empty();
	}

	/** occasion-words.csv, longest keyword first. */
	private static List<Map.Entry<String, Occasion>> occasionWords() {
		List<Map.Entry<String, Occasion>> out = new ArrayList<>();
		for (List<String> r : StyleTables.readCsv("style/occasion-words.csv").rows()) {
			out.add(Map.entry(r.get(0).toLowerCase(Locale.ROOT), Occasion.valueOf(r.get(1))));
		}
		out.sort(Comparator.comparingInt((Map.Entry<String, Occasion> e) -> -e.getKey().length()));
		return List.copyOf(out);
	}

	/** The looks that pass the closet policy, renumbered from 1. */
	private List<ClosetLook> keepValid(ClosetSet set, List<ClosetLook> looks, WardrobeSnapshot wardrobe,
			Set<Set<UUID>> recentSignatures) {
		Set<Integer> broken = validate(set, looks, wardrobe, recentSignatures).stream()
			.map(SelectionViolation::position)
			.collect(Collectors.toSet());
		List<ClosetLook> valid = new ArrayList<>();
		for (ClosetLook l : looks) {
			if (!broken.contains(l.position())) {
				valid.add(new ClosetLook(l.group(), valid.size() + 1, l.titleKo(), l.why(), l.withThis(), l.palette(),
						l.items(), null));
			}
		}
		return valid;
	}

	private List<SelectionViolation> validate(ClosetSet set, List<ClosetLook> looks, WardrobeSnapshot wardrobe,
			Set<Set<UUID>> recent) {
		return policy.validate(set.kind(), looks, wardrobe, set.anchorGarmentId(), recent);
	}

	/**
	 * An engine outfit as a closet look: title from the top (or dress) and the bottom (or outer).
	 *
	 * @param names names of garments the wardrobe does not hold (a template pick)
	 * @param suggested garments shown as described items rather than wardrobe garments (a template pick)
	 */
	private static ClosetLook look(ClosetLook.Group group, int position, ScoredOutfit outfit,
			WardrobeSnapshot wardrobe, Map<UUID, PaletteColor> colors, Map<UUID, String> names,
			Map<UUID, SuggestedItem> suggested, String withThis) {
		List<Candidate> items = outfit.items();
		List<OutfitItem> outfitItems = new ArrayList<>();
		List<PaletteColor> palette = new ArrayList<>();
		long tops = items.stream().filter(c -> c.traits().slot() == Slot.TOP).count();
		boolean midTaken = false;
		String upper = null;
		String lower = null;
		String outer = null;
		for (Candidate c : items) {
			Slot slot = c.traits().slot();
			// The engine returns outer, middle layer, top … in that order: of two tops the first is worn over the
			// other. Bags and accessories (a beanie, gloves, a scarf in deep cold: SR-3b K3) keep their own slot.
			if (slot == Slot.TOP && tops == 2 && !midTaken) {
				slot = Slot.MID_LAYER;
				midTaken = true;
			}
			SuggestedItem described = suggested.get(c.id());
			outfitItems.add(described != null ? OutfitItem.suggested(slot, described)
					: OutfitItem.wardrobe(slot, c.id(), false));
			PaletteColor color = colors.get(c.id());
			if (color != null && palette.stream().noneMatch(p -> p.hex().equals(color.hex()))) {
				palette.add(color);
			}
			String name = names.containsKey(c.id()) ? names.get(c.id())
					: wardrobe.find(c.id()).map(WardrobeSnapshot.Entry::nameKo).orElse("");
			switch (slot) {
				case MID_LAYER, TOP, DRESS -> upper = upper == null ? name : upper;
				case BOTTOM -> lower = name;
				case OUTER -> outer = name;
				default -> {
				}
			}
		}
		String second = lower != null ? lower : outer;
		String title = upper == null ? nz(second) : second == null ? upper : upper + " · " + second;
		// A buy look always names the new item first, also when it is the outer the title would leave out.
		String featured = items.stream().filter(c -> names.containsKey(c.id())).map(c -> names.get(c.id())).findFirst()
			.orElse(null);
		if (featured != null && !title.contains(featured)) {
			title = featured + " · " + (upper != null ? upper : nz(second));
		}
		return new ClosetLook(group, position, title, outfit.reasonKo(), withThis, palette, outfitItems, null);
	}

	private static String nz(String s) {
		return s == null ? "" : s;
	}

}
