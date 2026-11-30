package com.aifashion.styling.domain.traits;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.aifashion.wardrobe.api.GarmentCategory;

/**
 * A keyword table split by slot, as in formality.csv and clo-by-kind.csv. The research tables have more slots than
 * the wardrobe has categories (MID, SCARF, EYEWEAR), so a garment searches its own slots first, then every slot: a
 * cardigan filed as OUTER still finds the MID row. Keyword "*" is the slot's fallback.
 */
public final class SlotKeywords<V> {

	public static final String FALLBACK = "*";

	public record Row<V>(String slot, String keyword, V value) {
	}

	private final Map<GarmentCategory, Keywords<V>> own = new HashMap<>();
	private final Keywords<V> everySlot;
	private final Map<GarmentCategory, V> fallbacks = new HashMap<>();

	public SlotKeywords(List<Row<V>> rows) {
		List<Keywords.Entry<V>> all = new ArrayList<>();
		for (GarmentCategory c : GarmentCategory.values()) {
			List<String> slots = slotsOf(c);
			List<Keywords.Entry<V>> mine = new ArrayList<>();
			for (Row<V> r : rows) {
				if (!slots.contains(r.slot())) {
					continue;
				}
				if (FALLBACK.equals(r.keyword())) {
					// The category's own slot comes first in slotsOf, so its fallback wins over MID's.
					if (r.slot().equals(slots.getFirst()) || !fallbacks.containsKey(c)) {
						fallbacks.put(c, r.value());
					}
				}
				else {
					mine.add(new Keywords.Entry<>(r.keyword(), r.value()));
				}
			}
			own.put(c, new Keywords<>(mine));
		}
		for (Row<V> r : rows) {
			if (!FALLBACK.equals(r.keyword())) {
				all.add(new Keywords.Entry<>(r.keyword(), r.value()));
			}
		}
		this.everySlot = new Keywords<>(all);
	}

	/** The research-table slots a wardrobe category looks in, its own first. */
	public static List<String> slotsOf(GarmentCategory c) {
		return switch (c) {
			case TOP -> List.of("TOP", "MID");
			case OUTER -> List.of("OUTER", "MID");
			case ACCESSORY -> List.of("ACCESSORY", "SCARF", "EYEWEAR");
			default -> List.of(c.name());
		};
	}

	public Optional<Keywords.Entry<V>> find(GarmentCategory category, String text) {
		Optional<Keywords.Entry<V>> mine = own.get(category).longest(text);
		return mine.isPresent() ? mine : everySlot.longest(text);
	}

	public Optional<V> fallback(GarmentCategory category) {
		return Optional.ofNullable(fallbacks.get(category));
	}

}
