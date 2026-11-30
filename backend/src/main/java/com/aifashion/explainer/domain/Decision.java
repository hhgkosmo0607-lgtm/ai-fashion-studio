package com.aifashion.explainer.domain;

/** Binds a user choice to the text actually reviewed. */
public record Decision(String itemId, String textHash, Choice choice) { }
