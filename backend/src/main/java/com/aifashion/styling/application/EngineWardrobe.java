package com.aifashion.styling.application;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.aifashion.analysis.api.Analyses;
import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.styling.application.port.ClosetRepository;
import com.aifashion.styling.application.port.StylePrefs;
import com.aifashion.styling.application.port.WeatherForecast;
import com.aifashion.styling.domain.ClosetLook;
import com.aifashion.styling.domain.ClosetSet;
import com.aifashion.styling.domain.PaletteColor;
import com.aifashion.styling.domain.WardrobeSnapshot;
import com.aifashion.styling.domain.engine.Candidate;
import com.aifashion.styling.domain.engine.Context;
import com.aifashion.styling.domain.engine.History;
import com.aifashion.styling.domain.engine.Occasion;
import com.aifashion.styling.domain.engine.PairStats;
import com.aifashion.styling.domain.engine.PastOutfit;
import com.aifashion.styling.domain.engine.StyleEngine;
import com.aifashion.styling.domain.engine.Wardrobe;
import com.aifashion.styling.domain.engine.Weather;
import com.aifashion.styling.domain.traits.GarmentTraits;

import org.springframework.stereotype.Component;

/**
 * Gathers what the rule engine needs for the morning look (SR-4): the user's own analysed clothes, their wear and
 * rating history, the recent outfits and the day's weather. Holds the one {@link StyleEngine}, built from the tables
 * read at start-up.
 */
@Component
class EngineWardrobe {

	/** Outfits worn or recommended this far back count as recent (P3, P5, H11 read up to 14 days). */
	static final int RECENT_DAYS = 14;

	/** Wear counts (P4) are taken over the last year, so a garment worn often long ago is not "overworn" today. */
	static final int HISTORY_DAYS = 365;

	/** Rated looks are read from this many latest sets of each kind; older ratings are left out. */
	static final int RATED_SETS = 100;

	/** Thermal underwear counts on days whose apparent minimum is this or lower (한겨울). */
	static final double WINTER_MAX_C = 4.0;

	/** "내복을 입으면 체감 +2.4 °C" (국립환경과학원, STYLE-RULES §9). */
	static final double THERMAL_UNDERWEAR_C = 2.4;

	/**
	 * @param colors each garment's first analysed color, for the look's palette
	 */
	record Input(Wardrobe wardrobe, Context context, Map<UUID, PaletteColor> colors) {
	}

	private final Analyses analyses;
	private final ClosetRepository sets;
	private final StyleTables tables;
	private final StylePrefs prefs;
	private final StyleEngine engine;

	EngineWardrobe(Analyses analyses, ClosetRepository sets, StyleTables tables, StylePrefs prefs) {
		this.analyses = analyses;
		this.sets = sets;
		this.tables = tables;
		this.prefs = prefs;
		this.engine = new StyleEngine(tables.engineTables());
	}

	StyleEngine engine() {
		return engine;
	}

	/** @param forecast null when there is no forecast: the engine then skips its weather rules */
	Input input(LocalDate day, WardrobeSnapshot snapshot, WeatherForecast.DayWeather forecast) {
		return input(day, snapshot, forecast, Occasion.DAILY, true);
	}

	/**
	 * @param withRecent false leaves the recent outfits out of the context (no H11, P5): "코디 짜기" (SR-7) is what the
	 *     user wants to see now, worn lately or not. Wear dates still go to each garment's history.
	 */
	Input input(LocalDate day, WardrobeSnapshot snapshot, WeatherForecast.DayWeather forecast, Occasion occasion,
			boolean withRecent) {
		List<ClosetRepository.WornDay> worn = sets.wornDays(day.minusDays(HISTORY_DAYS));
		Map<UUID, LocalDate> lastWorn = new HashMap<>();
		Map<UUID, Integer> wearCount = new HashMap<>();
		for (ClosetRepository.WornDay w : worn) {
			for (UUID id : w.garmentIds()) {
				lastWorn.merge(id, w.day(), (a, b) -> a.isAfter(b) ? a : b);
				wearCount.merge(id, 1, Integer::sum);
			}
		}

		List<Candidate> items = new ArrayList<>();
		Map<UUID, PaletteColor> colors = new HashMap<>();
		for (WardrobeSnapshot.Entry e : snapshot.entries()) {
			if (!e.owned() || e.archived()) {
				continue;
			}
			// No confirmed analysis, no traits: such a garment is left out rather than guessed.
			analyses.confirmed(e.id()).ifPresent(a -> {
				var at = a.attributes();
				GarmentTraits traits = GarmentTraits.of(at.category(), at, tables.traitTables());
				// The few kind rules (blazer, boots, scarf …) read words from the name, so the analysed sub-type,
				// material and details go with the user's name for the garment.
				String name = String.join(" ", nz(e.nameKo()), nz(at.subtype()), nz(at.material()),
						String.join(" ", at.details())).strip();
				// Ratings are per look, not per garment: garment likes and dislikes stay 0 (they go to PairStats).
				History history = new History(lastWorn.get(e.id()), wearCount.getOrDefault(e.id(), 0), 0, 0);
				items.add(new Candidate(e.id(), traits, name, history));
				if (!at.colors().isEmpty()) {
					ColorSpec c = at.colors().getFirst();
					colors.put(e.id(), new PaletteColor(c.nameKo(), c.nameEn(), c.hex()));
				}
			});
		}

		Wardrobe wardrobe = new Wardrobe(items, pairs(), Set.of());
		Weather weather = weather(forecast);
		Context context = new Context(day, day.toEpochDay(), weather, occasion,
				withRecent ? recent(day, worn) : List.of(), coldOffsetC(prefs.currentOrDefault(), weather));
		return new Input(wardrobe, context, colors);
	}

	/**
	 * The user's settings as a shift of the apparent temperature (SR-11): the cold sensitivity always, thermal
	 * underwear only on winter days. Underwear is counted here rather than as clo because the clo table has no
	 * underwear row; whether it is winter is read from the forecast itself, before the sensitivity.
	 */
	static double coldOffsetC(StylePrefs.Prefs p, Weather weather) {
		double offset = p.coldSensitivity().offsetC();
		if (p.thermalUnderwear() && weather != null && weather.designTempC() <= WINTER_MAX_C) {
			offset += THERMAL_UNDERWEAR_C;
		}
		return offset;
	}

	static Weather weather(WeatherForecast.DayWeather f) {
		return f == null ? null
				: new Weather(f.feelsMinC(), f.feelsMaxC(), f.maxC() - f.minC(), f.rainChance(), f.rainMm());
	}

	/** Outfits worn in the last 14 days and the main look recommended each morning before this one. */
	private List<PastOutfit> recent(LocalDate day, List<ClosetRepository.WornDay> worn) {
		LocalDate since = day.minusDays(RECENT_DAYS);
		List<PastOutfit> out = new ArrayList<>();
		for (ClosetRepository.WornDay w : worn) {
			if (!w.day().isBefore(since)) {
				out.add(new PastOutfit(w.day(), Set.copyOf(w.garmentIds())));
			}
		}
		for (ClosetSet earlier : sets.recent(ClosetSet.Kind.TODAY, RECENT_DAYS + 1)) {
			LocalDate d = earlier.forDate();
			if (d != null && d.isBefore(day) && !d.isBefore(since) && !earlier.looks().isEmpty()) {
				out.add(new PastOutfit(d, earlier.looks().getFirst().garmentIds()));
			}
		}
		return out;
	}

	/** A look's like or dislike goes to every pair of the user's garments in it (P1). */
	private PairStats pairs() {
		Map<Set<UUID>, int[]> stats = new HashMap<>();
		for (ClosetSet.Kind kind : ClosetSet.Kind.values()) {
			for (ClosetSet set : sets.recent(kind, RATED_SETS)) {
				for (ClosetLook look : set.looks()) {
					if (look.rating() == null) {
						continue;
					}
					List<UUID> ids = List.copyOf(look.garmentIds());
					int slot = look.rating() == ClosetLook.Rating.LIKE ? 0 : 1;
					for (int i = 0; i < ids.size(); i++) {
						for (int j = i + 1; j < ids.size(); j++) {
							stats.computeIfAbsent(Set.of(ids.get(i), ids.get(j)), k -> new int[2])[slot]++;
						}
					}
				}
			}
		}
		return new PairStats(stats);
	}

	private static String nz(String s) {
		return s == null ? "" : s;
	}

}
