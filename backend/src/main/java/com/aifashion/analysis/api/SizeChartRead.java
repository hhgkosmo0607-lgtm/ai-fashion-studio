package com.aifashion.analysis.api;

import java.util.UUID;

/** Published when the AI finished (or gave up on) a size chart, so whoever asked can tell the user. */
public record SizeChartRead(UUID sizeChartId, UUID garmentId, String status) {
}
