package io.github.luversof.cloud.config.admin;

/** 대상 목록의 한 줄: 운영 키 수와 초안 변경 수. */
public record TargetSummary(ConfigTarget target, int liveCount, int draftCount) {}
