package io.github.luversof.cloud.config.admin;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * refresh 요청(인스턴스 하나) 또는 재시작 요청(서비스 하나) 이력의 한 줄.
 *
 * @param endpoint 보낸 actuator 엔드포인트(refresh · blueskyRefresh), 재시작이면 {@link #RESTART}
 * @param changedKeys 바뀐 키(앱이 돌려준 키와 값이 달라진 키)
 * @param error 실패한 까닭, 성공이면 null
 */
public record RefreshHistoryEntry(
    OffsetDateTime requestedAt,
    String requestedBy,
    String endpoint,
    String serviceId,
    String instanceUri,
    boolean ok,
    List<String> changedKeys,
    String error) {

  public static final String RESTART = "restart";

  private static final DateTimeFormatter FORMAT =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  public boolean restart() {
    return RESTART.equals(endpoint);
  }

  /** 서버 시간대로 보인다. */
  public String requestedAtText() {
    return requestedAt.atZoneSameInstant(ZoneId.systemDefault()).format(FORMAT);
  }
}
