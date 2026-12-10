package io.github.luversof.cloud.config.admin;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * 반영 이력의 한 줄. beforeValue 가 null 이면 추가, afterValue 가 null 이면 삭제.
 *
 * @param target 반영한 대상
 * @param publishedBy 반영한 GitHub login, 인증을 붙이기 전 이력이면 null
 */
public record HistoryEntry(
    ConfigTarget target,
    String key,
    String beforeValue,
    String afterValue,
    OffsetDateTime publishedAt,
    String publishedBy) {

  private static final DateTimeFormatter FORMAT =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  /** 서버 시간대로 보인다. */
  public String publishedAtText() {
    return publishedAt.atZoneSameInstant(ZoneId.systemDefault()).format(FORMAT);
  }
}
