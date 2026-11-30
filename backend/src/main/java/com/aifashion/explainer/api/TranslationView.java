package com.aifashion.explainer.api;

/**
 * The Chinese edition of a piece as other modules and the web app see it.
 * @param status NONE (never requested), PENDING, READY, FAILED, or STALE (the Korean text changed since)
 * @param manuscript the translated manuscript when READY, otherwise null
 */
public record TranslationView(String status, ManuscriptView manuscript, String failure) {
}
