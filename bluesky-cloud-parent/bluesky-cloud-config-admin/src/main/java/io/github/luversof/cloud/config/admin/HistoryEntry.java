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

  /** 같은 반영(같은 대상을 같은 때 같은 사람이 반영)에서 남은 줄인지. 이력 화면이 한 반영의 줄을 묶어 보인다. */
  public boolean samePublish(HistoryEntry other) {
    return other != null
        && target.equals(other.target)
        && publishedAt.isEqual(other.publishedAt)
        && java.util.Objects.equals(publishedBy, other.publishedBy);
  }

  /** 서버 시간대로 보인다. */
  public String publishedAtText() {
    return publishedAt.atZoneSameInstant(ZoneId.systemDefault()).format(FORMAT);
  }
}
