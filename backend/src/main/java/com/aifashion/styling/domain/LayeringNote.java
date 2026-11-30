package com.aifashion.styling.domain;

import java.util.List;
import java.util.UUID;

/** One inner/outer pair of an outfit and whether it layers: OK, TIGHT or NO, with Korean reasons. */
public record LayeringNote(UUID innerGarmentId, UUID outerGarmentId, Verdict verdict, List<String> reasons,
		List<String> notes) {
	public LayeringNote {
		reasons = List.copyOf(reasons);
		notes = List.copyOf(notes);
	}

	public enum Verdict {
		OK, TIGHT, NO
	}
}
