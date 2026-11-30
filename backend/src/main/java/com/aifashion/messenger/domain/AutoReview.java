package com.aifashion.messenger.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * How the daily track settles a verified manuscript without asking (docs/TRACKS.md §2): flagged lines are fixed from
 * the verifier's own suggestion when it is short enough for the page, removed when they can be, and kept otherwise.
 * A line marked wrong stops the piece, except the "myth" line of a myth page, which is wrong on purpose.
 */
public final class AutoReview {

	/** A suggestion longer than this would not fit the page's large type. */
	static final int MAX_LINE = 40;

	private AutoReview() {
	}

	/**
	 * @param verdict OK, CHECK or WRONG; null when the item is pending for another reason (a care line, an edit)
	 * @param sentence true for a slide sentence (it can be edited or deleted), false for titles, cells, the caption
	 * @param mythLine true for the first line of a MYTH slide
	 * @param onlyLine true when it is the slide's only sentence (deleting it would leave an empty page)
	 */
	public record Item(String id, String verdict, String suggestion, boolean sentence, boolean mythLine, boolean onlyLine) {
	}

	public sealed interface Action {
		String itemId();
	}

	public record Keep(String itemId) implements Action {
	}

	public record Rewrite(String itemId, String text) implements Action {
	}

	public record Delete(String itemId) implements Action {
	}

	/** The piece needs a person: nothing is approved automatically. */
	public record Stop(String itemId, String reason) implements Action {
	}

	public static List<Action> decide(List<Item> pending) {
		List<Action> actions = new ArrayList<>();
		for (Item item : pending) {
			if ("WRONG".equals(item.verdict())) {
				actions.add(item.mythLine() ? new Keep(item.id()) : new Stop(item.id(), "틀림으로 표시된 내용"));
			}
			else if ("CHECK".equals(item.verdict()) && item.sentence()) {
				String suggestion = item.suggestion() == null ? "" : item.suggestion().strip();
				if (!suggestion.isEmpty() && suggestion.length() <= MAX_LINE) {
					actions.add(new Rewrite(item.id(), suggestion));
				}
				else {
					actions.add(item.onlyLine() ? new Keep(item.id()) : new Delete(item.id()));
				}
			}
			else {
				actions.add(new Keep(item.id()));
			}
		}
		return actions;
	}

	public static boolean stops(List<Action> actions) {
		return actions.stream().anyMatch(Stop.class::isInstance);
	}
}
