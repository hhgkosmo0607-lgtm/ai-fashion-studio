package com.aifashion.explainer.domain;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Identifies the exact manuscript evaluated by an independent verifier. */
public record VerificationReport(String manuscriptHash, List<Finding> findings, List<Finding> diagramFindings,
		String model, String promptVersion) {
	public VerificationReport {
		findings = List.copyOf(findings);
		diagramFindings = List.copyOf(diagramFindings);
	}

	/**
	 * Every finding by the item it belongs to. Diagram findings name a page, not an item, so they were never matched
	 * and a wrong table or weave could not hold up approval (review of 2026-11-27): each now joins its page's diagram
	 * item ({@link Manuscript#diagramItem}), and where that item has its own finding the worse verdict counts.
	 */
	public Map<String, Finding> byItem(Manuscript manuscript) {
		var result = new LinkedHashMap<String, Finding>();
		findings.forEach(f -> result.put(f.itemId(), f));
		for (Finding diagram : diagramFindings) {
			String item = manuscript == null ? null : manuscript.diagramItem(diagram.itemId());
			if (item == null) {
				continue;
			}
			Finding own = result.get(item);
			if (own == null || diagram.verdict().ordinal() > own.verdict().ordinal()) {
				// the item's own suggestion would not fix the diagram, so none is carried over
				result.put(item, new Finding(item, diagram.verdict(), "도식: " + diagram.reason(), null));
			}
		}
		return result;
	}
}
