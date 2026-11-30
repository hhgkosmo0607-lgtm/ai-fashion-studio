package com.aifashion.styling.domain.engine;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.aifashion.styling.domain.Slot;

import static com.aifashion.styling.domain.engine.EngineFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

/** SR-7: the chosen garment of "코디 짜기" is in every outfit the engine returns. */
class MustIncludeTest {

	static Context day(UUID mustInclude) {
		return new Context(DAY, 7, weather(13, 19, 6, 20), Occasion.DAILY, List.of(), 0, mustInclude);
	}

	static Candidate first(Wardrobe w, Slot slot) {
		return w.items().stream().filter(c -> c.traits().slot() == slot).findFirst().orElseThrow();
	}

	@Test
	void everyOutfitHoldsTheChosenGarmentWhateverItsSlot() {
		Wardrobe w = StyleEngineTest.wardrobe();
		for (Slot slot : List.of(Slot.TOP, Slot.BOTTOM, Slot.SHOES, Slot.OUTER, Slot.DRESS)) {
			Candidate anchor = first(w, slot);
			List<ScoredOutfit> best = ENGINE.best(w, day(anchor.id()), 3);
			assertThat(best).as(slot.name()).isNotEmpty();
			assertThat(best).as(slot.name()).allSatisfy(o -> assertThat(o.items()).contains(anchor));
		}
	}

	@Test
	void aChosenTopMayStillMakeThreeOutfits() {
		// the caps (a top once per list) leave the chosen garment out
		Wardrobe w = StyleEngineTest.wardrobe();
		Candidate top = first(w, Slot.TOP);
		assertThat(ENGINE.best(w, day(top.id()), 3)).hasSize(3);
	}

	@Test
	void aGarmentNotInTheWardrobeMakesNothing() {
		assertThat(ENGINE.best(StyleEngineTest.wardrobe(), day(UUID.randomUUID()), 3)).isEmpty();
	}

	@Test
	void noAnchorIsAsBefore() {
		Wardrobe w = StyleEngineTest.wardrobe();
		Context before = new Context(DAY, 7, weather(13, 19, 6, 20), Occasion.DAILY, List.of(), 0);
		assertThat(StyleEngineTest.ids(ENGINE.best(w, day(null), 3)))
			.isEqualTo(StyleEngineTest.ids(ENGINE.best(w, before, 3)));
	}

	@Test
	void anAnchorIsNoSlowerThanNone() {
		Wardrobe w = StyleEngineTest.wardrobe();
		Candidate top = first(w, Slot.TOP);
		for (int i = 0; i < 3; i++) {
			ENGINE.best(w, day(null), 3);
			ENGINE.best(w, day(top.id()), 3);
		}
		long without = Long.MAX_VALUE;
		long with = Long.MAX_VALUE;
		for (int i = 0; i < 5; i++) {
			long t0 = System.nanoTime();
			ENGINE.best(w, day(null), 3);
			long t1 = System.nanoTime();
			ENGINE.best(w, day(top.id()), 3);
			long t2 = System.nanoTime();
			without = Math.min(without, t1 - t0);
			with = Math.min(with, t2 - t1);
		}
		// fixing one slot enumerates a fraction of the outfits; the margin is only for timer noise
		assertThat(with).isLessThanOrEqualTo(without + 5_000_000);
	}

}
