package com.aifashion.platform.codex;

/** @param threadId Codex's id for the run; it also names the folder where Codex keeps the run's generated images */
public record CodexResult(String lastMessage, Integer inputTokens, Integer outputTokens, long latencyMs, String threadId) {
}
