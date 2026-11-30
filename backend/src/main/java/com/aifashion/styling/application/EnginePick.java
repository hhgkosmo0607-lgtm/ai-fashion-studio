package com.aifashion.styling.application;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.analysis.api.Analyses;
import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.styling.application.port.WeatherForecast;
import com.aifashion.styling.domain.PaletteColor;
import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.SuggestedItem;
import com.aifashion.styling.domain.WardrobeSnapshot;
import com.aifashion.styling.domain.engine.Candidate;
import com.aifashion.styling.domain.engine.Context;
import com.aifashion.styling.domain.engine.ScoredOutfit;
import com.aifashion.styling.domain.engine.Wardrobe;
import com.aifashion.styling.domain.engine.buy.BuyAdvisor;
import com.aifashion.styling.domain.engine.buy.BuyCandidate;
import com.aifashion.styling.domain.engine.buy.BuyTemplate;
import com.aifashion.styling.domain.traits.GarmentTraits;

import org.springframework.stereotype.Component;

/**
 * The midday "살 만한 것" by the rule engine (SR-6): the user's analysed wishlist garments and the template garments
 * they have nothing similar to, valued by the good outfits each adds ({@link BuyAdvisor}). Weather, history and
 * ratings come from {@link EngineWardrobe}, as for the morning look.
 */
@Component
class EnginePick {

	/**
	 * What the closet look needs beyond the engine's outfits.
	 *
	 * @param colors palette colour of every garment, the candidate's included
	 * @param names the candidate's name (the wardrobe does not know a template)
	 * @param suggested a template candidate as the described item the look shows; empty for a wishlist garment
	 */
	record Choice(BuyAdvisor.Pick pick, Map<UUID, PaletteColor> colors, Map<UUID, String> names,
			Map<UUID, SuggestedItem> suggested) {
	}

	/** No three "이걸 사면" looks of one slot: three new bottoms read as one idea, not three. */
	static final int MAX_PER_SLOT = 2;

	/**
	 * One "이걸 사면" look of "코디 짜기" (SR-7).
	 *
	 * @param look the candidate's best good outfit, holding the chosen garment when there is one
	 */
	record Offer(BuyCandidate candidate, double gain, ScoredOutfit look) {
	}

	/** The offers and, as in {@link Choice}, the colours, names and described items of their candidates. */
	record Offers(List<Offer> offers, Map<UUID, PaletteColor> colors, Map<UUID, String> names,
			Map<UUID, SuggestedItem> suggested) {
	}

	private final Analyses analyses;
	private final StyleTables tables;
	private final EngineWardrobe engineWardrobe;
	private final BuyAdvisor advisor;
	private final List<BuyCandidate> templates = new ArrayList<>();
	private final Map<UUID, BuyTemplate> templateById = new HashMap<>();

	EnginePick(Analyses analyses, StyleTables tables, EngineWardrobe engineWardrobe) {
		this.analyses = analyses;
		this.tables = tables;
		this.engineWardrobe = engineWardrobe;
		this.advisor = new BuyAdvisor(engineWardrobe.engine(), tables.engineTables());
		for (BuyTemplate t : tables.buyTemplates()) {
			BuyCandidate c = t.candidate(tables.traitTables());
			templates.add(c);
			templateById.put(c.garment().id(), t);
		}
	}

	/** @param forecast null when there is no forecast: the weather rules are then skipped */
	Optional<Choice> choose(LocalDate day, WardrobeSnapshot snapshot, WeatherForecast.DayWeather forecast) {
		EngineWardrobe.Input input = engineWardrobe.input(day, snapshot, forecast);
		Map<UUID, PaletteColor> colors = new HashMap<>(input.colors());
		List<BuyCandidate> candidates = new ArrayList<>(wishlist(snapshot, colors));
		candidates.addAll(advisor.notOwned(templates, input.wardrobe()));
		return advisor.pick(candidates, input.wardrobe(), input.context()).map(pick -> {
			UUID id = pick.candidate().garment().id();
			Map<UUID, String> names = new HashMap<>();
			Map<UUID, SuggestedItem> suggested = new HashMap<>();
			BuyTemplate t = templateById.get(id);
			if (t != null) {
				names.put(id, t.nameKo());
				suggested.put(id, new SuggestedItem(t.nameKo(), t.subtype(), t.colorKo(), t.hex(), null));
				colors.put(id, new PaletteColor(t.colorKo(), null, t.hex()));
			}
			return new Choice(pick, Map.copyOf(colors), Map.copyOf(names), Map.copyOf(suggested));
		});
	}

	/**
	 * Up to k different candidates with ΔN ≥ 3 for "코디 짜기" (SR-7), in {@link BuyAdvisor#ranked} order (wishlist
	 * first), at most {@link #MAX_PER_SLOT} of one slot, each with its best good outfit.
	 *
	 * @param input the request's wardrobe and context, as the owned looks were made from
	 * @param anchor null, or the chosen garment: every offered outfit holds it. A wishlist anchor is the first offer
	 *     (when it makes any good outfit), and the others are valued as if it were owned, since every buy look holds
	 *     it (ClosetPolicy)
	 */
	Offers offers(EngineWardrobe.Input input, WardrobeSnapshot snapshot, UUID anchor, int k) {
		Map<UUID, PaletteColor> colors = new HashMap<>(input.colors());
		Wardrobe owned = input.wardrobe();
		Context context = input.context();
		List<BuyCandidate> candidates = new ArrayList<>(wishlist(snapshot, colors));
		candidates.addAll(advisor.notOwned(templates, owned));
		List<Offer> out = new ArrayList<>();
		Wardrobe base = owned;
		BuyCandidate wishAnchor = candidates.stream()
			.filter(c -> c.wishlist() && c.garment().id().equals(anchor))
			.findFirst()
			.orElse(null);
		if (wishAnchor != null) {
			candidates.remove(wishAnchor);
			BuyAdvisor.Value v = advisor.values(List.of(wishAnchor), owned, context).getFirst();
			if (!v.good().isEmpty()) {
				out.add(new Offer(wishAnchor, v.gain(), v.good().getFirst()));
			}
			List<Candidate> items = new ArrayList<>(owned.items());
			items.add(wishAnchor.garment());
			base = new Wardrobe(items, owned.pairs(), owned.vetoed());
		}
		Map<Slot, Integer> perSlot = new EnumMap<>(Slot.class);
		out.forEach(o -> perSlot.merge(o.candidate().garment().traits().slot(), 1, Integer::sum));
		for (BuyAdvisor.Value v : advisor.ranked(advisor.values(candidates, base, context), context)) {
			if (out.size() >= k) {
				break;
			}
			Slot slot = v.candidate().garment().traits().slot();
			if (perSlot.getOrDefault(slot, 0) >= MAX_PER_SLOT) {
				continue;
			}
			Optional<ScoredOutfit> look = v.good().stream()
				.filter(o -> anchor == null || o.items().stream().anyMatch(c -> c.id().equals(anchor)))
				.findFirst();
			if (look.isPresent()) {
				out.add(new Offer(v.candidate(), v.gain(), look.get()));
				perSlot.merge(slot, 1, Integer::sum);
			}
		}
		Map<UUID, String> names = new HashMap<>();
		Map<UUID, SuggestedItem> suggested = new HashMap<>();
		for (Offer o : out) {
			UUID id = o.candidate().garment().id();
			BuyTemplate t = templateById.get(id);
			if (t != null) {
				names.put(id, t.nameKo());
				suggested.put(id, new SuggestedItem(t.nameKo(), t.subtype(), t.colorKo(), t.hex(), null));
				colors.put(id, new PaletteColor(t.colorKo(), null, t.hex()));
			}
		}
		return new Offers(List.copyOf(out), Map.copyOf(colors), Map.copyOf(names), Map.copyOf(suggested));
	}

	/** Wishlist garments with a confirmed analysis, as engine garments (the same way EngineWardrobe reads owned ones). */
	private List<BuyCandidate> wishlist(WardrobeSnapshot snapshot, Map<UUID, PaletteColor> colors) {
		List<BuyCandidate> out = new ArrayList<>();
		for (WardrobeSnapshot.Entry e : snapshot.entries()) {
			if (e.owned() || e.archived()) {
				continue;
			}
			analyses.confirmed(e.id()).ifPresent(a -> {
				var at = a.attributes();
				GarmentTraits traits = GarmentTraits.of(at.category(), at, tables.traitTables());
				String name = String.join(" ", nz(e.nameKo()), nz(at.subtype()), nz(at.material()),
						String.join(" ", at.details())).strip();
				out.add(new BuyCandidate(new Candidate(e.id(), traits, name, null), BuyCandidate.kindWord(at.subtype()),
						true, 0));
				if (!at.colors().isEmpty()) {
					ColorSpec c = at.colors().getFirst();
					colors.put(e.id(), new PaletteColor(c.nameKo(), c.nameEn(), c.hex()));
				}
			});
		}
		return out;
	}

	private static String nz(String s) {
		return s == null ? "" : s;
	}

}
