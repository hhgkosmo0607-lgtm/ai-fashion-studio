package com.aifashion.styling.domain.engine;

/**
 * The day's weather as the rules read it (W1).
 *
 * @param designTempC lowest apparent temperature in the hours outside (7–9, 18–20), before the cold offset
 * @param maxApparentC highest apparent temperature of the day
 * @param swingC daily range (일교차)
 * @param rainChance precipitation probability, %
 * @param rainMm expected precipitation in the hours outside
 */
public record Weather(double designTempC, double maxApparentC, double swingC, int rainChance, double rainMm) {
}
