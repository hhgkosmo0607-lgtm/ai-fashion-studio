package com.aifashion.explainer.domain;

/** Attaches a verifier's judgment to a stable manuscript item. */
public record Finding(String itemId, Verdict verdict, String reason, String suggestedCorrection) { }
