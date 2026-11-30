package com.aifashion.styling.domain.engine;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.aifashion.analysis.api.GarmentShape.Heel;
import com.aifashion.analysis.api.GarmentShape.LegShape;
import com.aifashion.analysis.api.GarmentShape.Metal;
import com.aifashion.analysis.api.GarmentShape.Shaft;
import com.aifashion.analysis.api.GarmentShape.Sheen;
import com.aifashion.analysis.api.GarmentShape.SkirtShape;
import com.aifashion.analysis.api.GarmentShape.Texture;
import com.aifashion.wardrobe.api.GarmentCategory;

import static com.aifashion.styling.domain.engine.EngineFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

/** STYLE-RULES §3 L1–L9 (SR-10): rules on the SR-9 attributes, belts and socks. */
class DetailRulesTest {

	private static final String[] BROWN = { "#6B4423", "brown" };
	private static final String[] GOLD = { "#DBB40C", "gold" };

	private static Context office() {
		return new Context(DAY, 1L, null, Occasion.OFFICE_BUSINESS, List.of(), 0);
	}

	// a suit: formality well over 3.5
	private static Candidate jacket() {
		return outer("suit jacket").color(NAVY).material("wool").build();
	}

	private static Candidate shirt() {
		return top("dress shirt").color(WHITE).material("cotton").build();
	}

	private static Candidate suitTrousers() {
		return bottom("suit trousers").color(NAVY).material("wool").leg(LegShape.SLIM).len(11).build();
	}

	private static Candidate oxford(String[] colour) {
		return shoes("oxford").color(colour).material("leather").build();
	}

	private static Candidate accessory(String subtype, String[] colour) {
		return g(GarmentCategory.ACCESSORY, subtype).color(colour).build();
	}

	@Test
	void l1BeltAndShoeLeatherOfDifferentColours() {
		Candidate blackBelt = accessory("leather belt", BLACK);
		assertThat(hits(office(), jacket(), shirt(), suitTrousers(), oxford(BROWN), blackBelt))
			.contains("L1.blackBrown").doesNotContain("L1.formal", "L1.casual");
		assertThat(hits(office(), jacket(), shirt(), suitTrousers(), oxford(BLACK), blackBelt))
			.doesNotContain("L1.blackBrown", "L1.formal", "L1.casual");
		// casual outfit: the small penalty
		assertThat(hits(tee(), jeans(), shoes("derby").color(BROWN).build(), blackBelt)).contains("L1.casual");
		// canvas belts and sneakers are left out
		assertThat(hits(office(), jacket(), shirt(), suitTrousers(), oxford(BROWN), accessory("canvas belt", BLACK)))
			.doesNotContain("L1.blackBrown");
		assertThat(hits(tee(), jeans(), sneakers(), accessory("leather belt", BROWN))).doesNotContain("L1.casual");
	}

	@Test
	void l2MetalFamilies() {
		Candidate silverWatch = g(GarmentCategory.ACCESSORY, "watch").color(GREY).metal(Metal.SILVER).build();
		Candidate goldBag = g(GarmentCategory.BAG, "briefcase").color(BLACK).metal(Metal.GOLD).build();
		Candidate roseRing = g(GarmentCategory.ACCESSORY, "ring").color(GREY).metal(Metal.ROSE_GOLD).build();
		Candidate mixedBelt = g(GarmentCategory.ACCESSORY, "leather belt").color(BLACK).metal(Metal.MIXED).build();
		assertThat(hits(office(), jacket(), shirt(), suitTrousers(), oxford(BLACK), silverWatch, goldBag))
			.contains("L2.two");
		// a two-tone piece allows two
		assertThat(hits(office(), jacket(), shirt(), suitTrousers(), oxford(BLACK), silverWatch, goldBag, mixedBelt))
			.doesNotContain("L2.two");
		assertThat(hits(office(), jacket(), shirt(), suitTrousers(), oxford(BLACK), silverWatch, goldBag, roseRing))
			.contains("L2.three");
		// casual: two are fine, three cost a little
		assertThat(hits(tee(), jeans(), sneakers(), silverWatch, goldBag)).doesNotContain("L2.two", "L2.casual");
		assertThat(hits(tee(), jeans(), sneakers(), silverWatch, goldBag, roseRing)).contains("L2.casual");
		// unknown metal counts for nothing
		assertThat(hits(office(), jacket(), shirt(), suitTrousers(), oxford(BLACK),
				g(GarmentCategory.ACCESSORY, "watch").color(GREY).build(), goldBag)).doesNotContain("L2.two");
	}

	@Test
	void l3Socks() {
		Candidate whiteSocks = accessory("white crew socks", WHITE);
		Candidate shorts = bottom("chino shorts").color(BEIGE).len(7).build();
		assertThat(hits(top("polo shirt").color(NAVY).build(), shorts, shoes("leather sandals").color(BLACK).build(),
				whiteSocks)).contains("L3.sandal");
		assertThat(hits(office(), jacket(), shirt(), suitTrousers(), oxford(BLACK), accessory("athletic socks", WHITE)))
			.contains("L3.athletic");
		assertThat(hits(office(), jacket(), shirt(), suitTrousers(), oxford(BLACK), accessory("dress socks", NAVY)))
			.doesNotContain("L3.athletic");
		Candidate cropped = bottom("cropped trousers").color(BLACK).leg(LegShape.STRAIGHT).len(11).build();
		assertThat(hits(top("knit").color(BLACK).build(), cropped, shoes("ankle boots").color(BLACK).build(),
				accessory("socks", WHITE))).contains("L3.ankle");
		assertThat(hits(tee(), jeans(), sneakers(), whiteSocks)).doesNotContain("L3.sandal", "L3.athletic", "L3.ankle");
	}

	@Test
	void l4FloorLengthOrFlaredTrousersWithFlats() {
		Candidate flats = shoes("ballet flats").color(BLACK).build();
		Candidate floor = bottom("trousers").color(GREY).leg(LegShape.STRAIGHT).len(12).build();
		Candidate flare = bottom("flare jeans").color(DENIM).material("denim").leg(LegShape.FLARE).len(11).build();
		Candidate ankle = bottom("trousers").color(GREY).leg(LegShape.STRAIGHT).len(11).build();
		assertThat(hits(tee(), floor, flats)).contains("L4.floor").doesNotContain("L4.flare");
		assertThat(hits(tee(), flare, flats)).contains("L4.flare");
		assertThat(hits(tee(), ankle, flats)).doesNotContain("L4.floor", "L4.flare");
		// a heel, or a heel nobody read, is left alone
		assertThat(hits(tee(), floor, shoes("pumps").color(BLACK).heel(Heel.HIGH).build()))
			.doesNotContain("L4.floor");
		assertThat(hits(tee(), floor, shoes("shoes").color(BLACK).build())).doesNotContain("L4.floor");
	}

	@Test
	void l5BootShaftAgainstTheHem() {
		Candidate mini = bottom("mini skirt").color(BLACK).skirt(SkirtShape.A_LINE).len(5).build();
		Candidate ankleBoots = shoes("boots").color(BLACK).shaft(Shaft.ANKLE).build();
		assertThat(hits(tee(), mini, ankleBoots)).contains("L5.gap");
		assertThat(hits(tee(), mini, ankleBoots, accessory("black tights", BLACK))).doesNotContain("L5.gap");

		Candidate wide = bottom("wide trousers").color(GREY).leg(LegShape.WIDE).len(12).build();
		assertThat(hits(tee(), wide, ankleBoots)).contains("L5.cover");
		Candidate skinny = bottom("skinny jeans").color(DENIM).material("denim").leg(LegShape.SKINNY).len(11).build();
		assertThat(hits(tee(), skinny, shoes("knee-high boots").color(BLACK).build())).contains("L5.tuck");
		Candidate cropped = bottom("cropped trousers").color(GREY).leg(LegShape.STRAIGHT).len(10).build();
		assertThat(hits(tee(), cropped, ankleBoots)).contains("L5.sliver");
		// shaft unknown: plain "boots"
		assertThat(hits(tee(), cropped, shoes("boots").color(BLACK).build()))
			.doesNotContain("L5.sliver", "L5.cover", "L5.tuck", "L5.gap");
	}

	@Test
	void l6DeepNeckUnderAJacketOrCardigan() {
		Candidate deep = top("deep v-neck tee").color(WHITE).build();
		Candidate blazer = outer("blazer").color(NAVY).build();
		assertThat(hits(blazer, deep, jeans(), sneakers())).contains("L6");
		assertThat(hits(blazer, top("t-shirt").color(WHITE).deepNeck().build(), jeans(), sneakers())).contains("L6");
		assertThat(hits(blazer, tee(), jeans(), sneakers())).doesNotContain("L6");
		assertThat(hits(deep, jeans(), sneakers())).doesNotContain("L6");
	}

	@Test
	void l7HighSheenCountsAsAShinyPiece() {
		Candidate satinTop = top("blouse").color(WHITE).sheen(Sheen.HIGH).build();
		Candidate shinySkirt = bottom("skirt").color(BLACK).skirt(SkirtShape.PENCIL).len(9).sheen(Sheen.HIGH).build();
		assertThat(satinTop.traits().material().sheen()).isEqualTo(3);
		assertThat(hits(satinTop, shinySkirt, sneakers())).contains("T8");
		assertThat(hits(satinTop, jeans(), sneakers())).doesNotContain("T8");
	}

	@Test
	void l8KnitIsATextureOfItsOwn() {
		Candidate knit = top("sweater").color(GREY).material("wool").texture(Texture.KNIT).build();
		Candidate woolTrousers = bottom("trousers").color(GREY).material("wool").leg(LegShape.STRAIGHT).len(12).build();
		Candidate smoothTop = top("sweater").color(GREY).material("wool").build();
		// grey on grey: a knit with smooth wool is texture contrast, two smooth wools are flat
		assertThat(hits(knit, woolTrousers, sneakers())).contains("T3.tone").doesNotContain("T3.flat");
		assertThat(hits(smoothTop, woolTrousers, sneakers())).contains("T3.flat");
	}

	@Test
	void l9ThreeEyeCatchingAccessories() {
		Candidate necklace = accessory("chain necklace", GOLD);
		Candidate bracelet = accessory("bracelet", GOLD);
		Candidate earrings = accessory("statement earrings", GOLD);
		assertThat(hits(tee(), jeans(), sneakers(), necklace, bracelet, earrings)).contains("L9");
		assertThat(hits(tee(), jeans(), sneakers(), necklace, bracelet)).doesNotContain("L9");
		// quiet pieces do not count
		assertThat(hits(tee(), jeans(), sneakers(), accessory("watch", BLACK), accessory("ring", GREY),
				accessory("necklace", GREY))).doesNotContain("L9");
	}

}
