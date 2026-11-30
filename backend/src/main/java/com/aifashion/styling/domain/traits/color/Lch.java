package com.aifashion.styling.domain.traits.color;

/** CIELAB in polar form: lightness L*, chroma C*, hue angle h in degrees 0–360. */
public record Lch(double l, double c, double hDegrees) {
}
