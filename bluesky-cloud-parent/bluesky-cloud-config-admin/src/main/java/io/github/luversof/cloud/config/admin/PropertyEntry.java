package io.github.luversof.cloud.config.admin;

/**
 * 키 하나의 운영 값과 초안 값.
 *
 * @param liveValue 지금 config server 가 내려주는 값, 없으면 null
 * @param newValue 반영하면 남을 값, 삭제면 null
 */
public record PropertyEntry(String key, String liveValue, String newValue, Change change) {

  /** 초안이 이 키에 하는 일. */
  public enum Change {
    UNCHANGED("그대로"),
    ADDED("추가"),
    CHANGED("변경"),
    DELETED("삭제");

    private final String label;

    Change(String label) {
      this.label = label;
    }

    public String label() {
      return label;
    }
  }
}
