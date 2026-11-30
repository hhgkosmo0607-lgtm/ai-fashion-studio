package com.aifashion.styling.domain;

import com.aifashion.wardrobe.api.GarmentCategory;

public enum Slot {

	OUTER, TOP, MID_LAYER, BOTTOM, DRESS, SHOES, BAG, ACCESSORY, SCARF, EYEWEAR;

	/** P6: how many items of this slot one outfit may hold. */
	public int maxPerOutfit() {
		return this == ACCESSORY ? 2 : 1;
	}

	public static Slot of(GarmentCategory category) {
		return switch (category) {
			case OUTER -> OUTER;
			case TOP -> TOP;
			case BOTTOM -> BOTTOM;
			case DRESS -> DRESS;
			case SHOES -> SHOES;
			case BAG -> BAG;
			case ACCESSORY -> ACCESSORY;
		};
	}

}
