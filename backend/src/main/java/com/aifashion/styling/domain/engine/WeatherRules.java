package com.aifashion.styling.domain.engine;

import com.aifashion.analysis.api.GarmentShape.Fit;
import com.aifashion.analysis.api.GarmentShape.LegShape;
import com.aifashion.analysis.api.GarmentShape.Warmth;
import com.aifashion.analysis.api.GarmentShape.Waterproof;
import com.aifashion.styling.domain.traits.MaterialTraits;
import com.aifashion.styling.domain.traits.MaterialTraits.Season;
import com.aifashion.styling.domain.traits.MaterialTraits.Texture;
import com.aifashion.styling.domain.traits.Targets;
import com.aifashion.styling.domain.traits.color.ColorTraits;

import static com.aifashion.styling.domain.engine.Look.lv;

/**
 * STYLE-RULES §3 W2–W6, B6, K3 and FORMULAS §4 N9, N11. W1 (the design temperature) is the input; W7 (season tags) has
 * nothing to read: GarmentTraits carries no season tags.
 */
final class WeatherRules {

	private WeatherRules() {
	}

	static void apply(Look look, Context ctx, Hits hits, EngineTables t) {
		Weather w = ctx.weather();
		double temp = ctx.designTempC();

		// W2 clo against the target clo of the day: the biggest weather term
		double clo = t.w("W2.base");
		for (Candidate c : look.items) {
			clo += c.traits().clo();
		}
		double diff = clo - Targets.targetClo(temp);
		double excess = Math.max(0, Math.abs(diff) - t.w("W2.tolerance"));
		if (excess > 0) {
			double points = t.points("W2") * excess / t.w("W2.step");
			if (diff < 0 && temp < t.w("W2.split")) {
				points *= t.w("W2.coldFactor");
			}
			else if (diff > 0 && temp >= t.w("W2.split")) {
				points *= t.w("W2.hotFactor");
			}
			hits.add("W2", points);
		}

		// W3 a light outer or cardigan at 12–16 °C
		if (temp >= t.w("W3.min") && temp <= t.w("W3.max") && look.outer == null && look.mid == null) {
			hits.add("W3");
		}

		// W4 a layer to take off on a 7–9 °C swing; thin layers over one thick piece on cool swinging days
		if (w.swingC() >= t.w("W4.min") && w.swingC() < t.w("H6.swing") && look.removableLayer()) {
			hits.add("W4.swing");
		}
		int layers = (look.top != null ? 1 : 0) + (look.mid != null ? 1 : 0) + (look.outer != null ? 1 : 0);
		boolean noneThick = !Look.sureWarmth(look.top, Warmth.THICK) && !Look.sureWarmth(look.mid, Warmth.THICK)
				&& !Look.sureWarmth(look.outer, Warmth.THICK);
		if (temp >= t.w("W4.layerMin") && temp <= t.w("W4.layerMax") && w.swingC() >= t.w("W4.layerSwing")
				&& layers >= 3 && noneThick) {
			hits.add("W4.layers");
		}

		// W5 rain (likely: ≥ 60% or ≥ 1 mm; possible 30–59% at half)
		boolean likely = w.rainChance() >= t.w("W5.rain") || w.rainMm() >= t.w("W5.mm");
		double factor = likely ? 1.0 : w.rainChance() >= t.w("W5.possible") ? t.w("W5.half") : 0.0;
		if (factor > 0) {
			rain(look, temp, factor, hits, t);
		}

		// W6 scarf in the cold
		if (temp <= t.w("W6.cold") && look.scarf != null) {
			hits.add("W6");
		}

		// B6 open shoes on a cool day (colder is H13)
		if (temp <= t.w("B6.cool") && Kinds.is(look.shoes, Kinds.OPEN_SHOES)) {
			hits.add("B6");
		}

		// K3 deep cold: beanie, gloves and scarf one point each, boots with a grip sole one more
		if (temp <= t.w("K3.cold")) {
			int warm = look.scarf != null ? 1 : 0;
			for (Candidate c : look.extras) {
				if (Kinds.coldAccessory(c)) {
					warm++;
				}
			}
			hits.add("K3.warm", t.points("K3.warm") * warm);
			if (Kinds.is(look.shoes, Kinds.BOOTS) && Kinds.is(look.shoes, Kinds.GRIP)) {
				hits.add("K3.grip");
			}
		}

		// N9 boots and hem on a rainy day
		if (likely && look.shoes != null) {
			Candidate lower = look.bottom != null ? look.bottom : look.dress;
			Integer l = lv(lower);
			if (l != null && Kinds.is(look.shoes, Kinds.KNEE_BOOTS) && l <= t.w("H4.shortLength")) {
				hits.add("N9");
			}
			else if (l != null && look.bottom != null && Kinds.is(look.shoes, Kinds.ANKLE_BOOTS)
					&& look.bottom.traits().legShape().known() && l <= t.w("N9.ankle")) {
				hits.add("N9");
			}
		}

		// N11 heat: no denim below, loose fits help
		if (w.maxApparentC() >= t.w("N11.heat")) {
			if (look.bottom != null && (look.bottom.traits().denimWash() != null || Kinds.is(look.bottom, Kinds.JEANS))) {
				hits.add("N11.denim");
			}
			Candidate upper = look.top != null ? look.top : look.dress;
			Fit f = upper == null ? null : upper.traits().fit().value();
			if (f != null && f.ordinal() >= Fit.RELAXED.ordinal()) {
				hits.add("N11.loose");
			}
		}
	}

	private static void rain(Look look, double temp, double factor, Hits hits, EngineTables t) {
		if (look.shoes != null) {
			MaterialTraits m = look.shoes.traits().material();
			ColorTraits shoe = Palette.main(look.shoes);
			if (m.texture() == Texture.NAPPED) {
				hits.add("W5.suede", t.points("W5.suede") * factor);
			}
			else if (Kinds.is(look.shoes, Kinds.CANVAS) || m.texture() == Texture.ROUGH) {
				hits.add("W5.canvas", t.points("W5.canvas") * factor);
			}
			else if (shoe != null && shoe.lab().l() > t.w("W5.lightL") && m.texture() != null
					&& m.texture() != Texture.SMOOTH) {
				hits.add("W5.light", t.points("W5.light") * factor);
			}
		}
		Candidate lower = look.bottom != null ? look.bottom : look.dress;
		if (lower != null) {
			LegShape leg = lower.traits().legShape().value();
			Integer l = lv(lower);
			boolean dragging = leg == LegShape.WIDE || leg == LegShape.BAGGY || leg == LegShape.FLARE
					|| (l != null && l >= t.w("W5.longLevel"));
			boolean cropped = leg == LegShape.TAPERED || (l != null && l >= t.w("W5.cropMin") && l <= t.w("W5.cropMax"));
			if (dragging) {
				hits.add("W5.long", t.points("W5.long") * factor);
			}
			else if (cropped) {
				hits.add("W5.crop", t.points("W5.crop") * factor);
			}
		}
		for (Candidate c : look.clothes()) {
			MaterialTraits m = c.traits().material();
			if ((m.season() == Season.SS || m.season() == Season.SS_ONLY) && m.weight() != null
					&& m.weight() <= t.w("W5.fabricWeight")) {
				hits.add("W5.fabric", t.points("W5.fabric") * factor);
				break;
			}
		}
		if (look.outer != null && temp <= t.w("W5.shellMax")) {
			Waterproof wp = look.outer.traits().waterproof().value();
			if (wp == Waterproof.WATERPROOF || wp == Waterproof.WATER_RESISTANT
					|| look.outer.traits().material().technical()) {
				hits.add("W5.shell", t.points("W5.shell") * factor);
			}
		}
	}

}
