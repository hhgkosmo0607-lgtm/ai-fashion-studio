package com.aifashion.styling.domain.engine;

import java.time.LocalDate;

/**
 * A garment's wear and rating record (P1–P4).
 *
 * @param lastWorn null when never worn or not known
 */
public record History(LocalDate lastWorn, int wearCount, int likes, int dislikes) {

	public static final History NONE = new History(null, 0, 0, 0);

}
