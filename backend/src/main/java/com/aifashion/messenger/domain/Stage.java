package com.aifashion.messenger.domain;

/** Gives chat users a stable progress label independent of module details. */
public enum Stage {
	ANALYZING, STYLING, MODEL, GENERATING, REVIEW, RENDERING, DELIVERED, FAILED, CANCELLED
}
