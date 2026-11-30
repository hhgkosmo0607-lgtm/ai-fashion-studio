package com.aifashion.styling.domain.engine;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.analysis.api.GarmentShape;
import com.aifashion.analysis.api.GarmentShape.Fit;
import com.aifashion.analysis.api.GarmentShape.Heel;
import com.aifashion.analysis.api.GarmentShape.LegShape;
import com.aifashion.analysis.api.GarmentShape.Metal;
import com.aifashion.analysis.api.GarmentShape.PatternScale;
import com.aifashion.analysis.api.GarmentShape.Rise;
import com.aifashion.analysis.api.GarmentShape.Shaft;
import com.aifashion.analysis.api.GarmentShape.Sheen;
import com.aifashion.analysis.api.GarmentShape.ShoeBulk;
import com.aifashion.analysis.api.GarmentShape.SkirtShape;
import com.aifashion.analysis.api.GarmentShape.Texture;
import com.aifashion.analysis.api.GarmentShape.Warmth;
import com.aifashion.analysis.api.GarmentShape.Waterproof;
import com.aifashion.styling.application.StyleTables;
import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.traits.GarmentTraits;
import com.aifashion.styling.domain.traits.TraitTables;
import com.aifashion.wardrobe.api.GarmentCategory;

/** The real tables (plain classpath reading, no Spring) and a garment builder for engine tests. */
final class EngineFixtures {

	static final StyleTables STYLE = new StyleTables();
	static final TraitTables TRAITS = STYLE.traitTables();
	static final EngineTables TABLES = STYLE.engineTables();
	static final StyleEngine ENGINE = new StyleEngine(TABLES);
	static final LocalDate DAY = LocalDate.of(2026, 12, 1);

	private static final AtomicInteger SEQ = new AtomicInteger();

	private EngineFixtures() {
	}

	// colours (hex, English name: the name decides achromatic, camel and khaki)
	static final String[] WHITE = { "#F5F5F5", "white" };
	static final String[] BLACK = { "#111111", "black" };
	static final String[] GREY = { "#808080", "grey" };
	static final String[] NAVY = { "#1F2A44", "navy" };
	static final String[] CAMEL = { "#C19A6B", "camel" };
	static final String[] BEIGE = { "#D8C3A5", "beige" };
	static final String[] DENIM = { "#3B5B85", "denim blue" };
	static final String[] RED = { "#D0021B", "red" };
	static final String[] BLUE = { "#1F4FD1", "royal blue" };
	static final String[] GREEN = { "#1E9E3E", "green" };
	static final String[] ORANGE = { "#F28C28", "orange" };
	static final String[] YELLOW = { "#F2D500", "yellow" };
	static final String[] PINK = { "#F4A6C1", "light pink" };
	static final String[] SKY = { "#A6C8F4", "light blue" };

	static G g(GarmentCategory category, String subtype) {
		return new G(category, subtype);
	}

	static G top(String subtype) {
		return g(GarmentCategory.TOP, subtype);
	}

	static G bottom(String subtype) {
		return g(GarmentCategory.BOTTOM, subtype);
	}

	static G shoes(String subtype) {
		return g(GarmentCategory.SHOES, subtype);
	}

	static G outer(String subtype) {
		return g(GarmentCategory.OUTER, subtype);
	}

	static G dress(String subtype) {
		return g(GarmentCategory.DRESS, subtype);
	}

	// a plain base outfit that no rule rejects
	static Candidate tee() {
		return top("t-shirt").color(WHITE).material("cotton").build();
	}

	static Candidate jeans() {
		return bottom("straight jeans").color(DENIM).material("denim").leg(LegShape.STRAIGHT).len(12).build();
	}

	static Candidate sneakers() {
		return shoes("white leather sneakers").color(WHITE).material("leather").build();
	}

	static Context ctx() {
		return new Context(DAY, 1L, null, Occasion.DAILY, List.of(), 0);
	}

	static Context ctx(Weather w) {
		return new Context(DAY, 1L, w, Occasion.DAILY, List.of(), 0);
	}

	/** Design temperature, day max, swing, rain chance. */
	static Weather weather(double design, double max, double swing, int rain) {
		return new Weather(design, max, swing, rain, 0);
	}

	static Optional<ScoredOutfit> score(Context c, Candidate... items) {
		return ENGINE.score(Arrays.asList(items), c);
	}

	static Optional<String> ban(Context c, Candidate... items) {
		return ENGINE.banOf(Arrays.asList(items), c);
	}

	static List<String> hits(Context c, Candidate... items) {
		ScoredOutfit s = score(c, items)
			.orElseThrow(() -> new AssertionError("banned: " + ban(c, items).orElse("?")));
		return s.hits().stream().map(RuleHit::ruleId).toList();
	}

	static List<String> hits(Candidate... items) {
		return hits(ctx(), items);
	}

	/** Garment builder: free text as the analysis writes it, shape values as READ. */
	static final class G {

		private final GarmentCategory category;
		private final String subtype;
		private String name;
		private String material;
		private String pattern;
		private final List<ColorSpec> colors = new ArrayList<>();
		private final List<String> style = new ArrayList<>();
		private Fit fit;
		private Integer len;
		private LegShape leg;
		private SkirtShape skirt;
		private Rise rise;
		private Warmth warmth;
		private Boolean open;
		private Waterproof waterproof;
		private PatternScale scale;
		private ShoeBulk bulk;
		private Boolean untuckable;
		private Boolean bigLogo;
		private Metal metal;
		private Heel heel;
		private Shaft shaft;
		private Boolean deepNeck;
		private Sheen sheen;
		private Texture texture;
		private History history = History.NONE;
		private UUID id;
		private Slot slot;

		G(GarmentCategory category, String subtype) {
			this.category = category;
			this.subtype = subtype;
		}

		G name(String v) {
			name = v;
			return this;
		}

		G color(String[] c) {
			return color(c, colors.isEmpty() ? "PRIMARY" : "SECONDARY");
		}

		G color(String[] c, String role) {
			colors.add(new ColorSpec(c[1], c[1], c[0], role));
			return this;
		}

		G material(String v) {
			material = v;
			return this;
		}

		G pattern(String v) {
			pattern = v;
			return this;
		}

		G style(String... v) {
			style.addAll(List.of(v));
			return this;
		}

		G fit(Fit v) {
			fit = v;
			return this;
		}

		G len(int v) {
			len = v;
			return this;
		}

		G leg(LegShape v) {
			leg = v;
			return this;
		}

		G skirt(SkirtShape v) {
			skirt = v;
			return this;
		}

		G rise(Rise v) {
			rise = v;
			return this;
		}

		G warmth(Warmth v) {
			warmth = v;
			return this;
		}

		G open(boolean v) {
			open = v;
			return this;
		}

		G waterproof(Waterproof v) {
			waterproof = v;
			return this;
		}

		G scale(PatternScale v) {
			scale = v;
			return this;
		}

		G bulk(ShoeBulk v) {
			bulk = v;
			return this;
		}

		G untuckable() {
			untuckable = true;
			return this;
		}

		G bigLogo() {
			bigLogo = true;
			return this;
		}

		G metal(Metal v) {
			metal = v;
			return this;
		}

		G heel(Heel v) {
			heel = v;
			return this;
		}

		G shaft(Shaft v) {
			shaft = v;
			return this;
		}

		G deepNeck() {
			deepNeck = true;
			return this;
		}

		G sheen(Sheen v) {
			sheen = v;
			return this;
		}

		G texture(Texture v) {
			texture = v;
			return this;
		}

		G history(History v) {
			history = v;
			return this;
		}

		G id(UUID v) {
			id = v;
			return this;
		}

		/** A slot the wardrobe has no category for (MID_LAYER). */
		G slot(Slot v) {
			slot = v;
			return this;
		}

		GarmentAttributes attributes() {
			GarmentShape shape = new GarmentShape(fit, len, leg, skirt, rise, warmth, null, open, waterproof, scale,
					bulk, null, bigLogo, metal, heel, shaft, deepNeck, sheen, texture);
			return new GarmentAttributes(category, subtype, colors, material, pattern, null, null, List.of(),
					List.of(), style, shape);
		}

		Candidate build() {
			GarmentTraits t = GarmentTraits.of(category, attributes(), TRAITS);
			if (Boolean.TRUE.equals(untuckable) || slot != null) {
				t = new GarmentTraits(slot != null ? slot : t.slot(), t.formality(), t.evening(), t.fit(),
						t.lengthLevel(), t.legShape(), t.skirtShape(), t.rise(), t.neckline(), t.openFront(),
						t.waterproof(), t.shoeBulk(), t.warmth(), t.clo(), t.material(), t.pattern(), t.styleFamilies(),
						t.colors(), !Boolean.TRUE.equals(untuckable) && t.tuckable(), t.distressed(), t.bigLogo(),
						t.denimWash(), t.metal(), t.heel(), t.shaft(), t.deepNeck());
			}
			String n = name != null ? name : subtype;
			UUID uuid = id != null ? id
					: UUID.nameUUIDFromBytes((n + "#" + SEQ.incrementAndGet()).getBytes(StandardCharsets.UTF_8));
			return new Candidate(uuid, t, n, history);
		}

	}

}
