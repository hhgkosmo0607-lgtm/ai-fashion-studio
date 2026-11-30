package com.aifashion.styling.domain.engine;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** The rule hits of one outfit and the point sum per dimension. */
final class Hits {

	private final EngineTables tables;
	private final List<RuleHit> list = new ArrayList<>();
	private final Map<Dimension, Double> sums = new EnumMap<>(Dimension.class);

	Hits(EngineTables tables) {
		this.tables = tables;
	}

	/** The rule at its table points. */
	void add(String ruleId) {
		add(ruleId, tables.points(ruleId));
	}

	/** The rule at points computed from its table points (scaled, interpolated). */
	void add(String ruleId, double points) {
		if (points == 0) {
			return;
		}
		EngineTables.Rule r = tables.rule(ruleId);
		list.add(new RuleHit(ruleId, r.dimension(), points, r.noteKo()));
		sums.merge(r.dimension(), points, Double::sum);
	}

	void addAll(Hits other) {
		other.list.forEach(h -> add(h.ruleId(), h.points()));
	}

	double sum(Dimension d) {
		return sums.getOrDefault(d, 0.0);
	}

	List<RuleHit> list() {
		return list;
	}

	Hits fresh() {
		return new Hits(tables);
	}

}
