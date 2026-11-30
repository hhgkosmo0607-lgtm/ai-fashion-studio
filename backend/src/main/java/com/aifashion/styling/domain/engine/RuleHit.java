package com.aifashion.styling.domain.engine;

/**
 * One rule that moved an outfit's score.
 *
 * @param points rule points within the dimension (STYLE-RULES §3); for P3–P5 the amount added to S
 */
public record RuleHit(String ruleId, Dimension dimension, double points, String noteKo) {
}
