package com.aifashion.styling.domain.traits.color;

import java.util.List;

/** English colour names (xkcd colour survey, CC0) by nearest ΔE00, for explanations and logs. */
public record ColorNames(List<Named> names) {

	public record Named(String name, Lab lab) {
	}

	public ColorNames {
		names = List.copyOf(names);
	}

	public String nearest(Lab lab) {
		String best = null;
		double bestDistance = Double.MAX_VALUE;
		for (Named n : names) {
			double d = Ciede2000.deltaE(lab, n.lab());
			if (d < bestDistance) {
				bestDistance = d;
				best = n.name();
			}
		}
		return best;
	}

}
