package io.github.luversof.cloud.config.admin;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.TreeSet;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** refresh 요청 결과를 인스턴스마다 한 줄씩 남기고 최근 것부터 보인다. */
@Service
public class RefreshHistoryService {

  /** 화면에 보이는 최근 이력 줄 수. */
  static final int LIMIT = 200;

  private final JdbcClient jdbc;

  public RefreshHistoryService(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public void record(List<RefreshService.Result> results, RefreshService.Mode mode, String by) {
    var now = OffsetDateTime.now();
    for (var result : results) {
      var keys = new TreeSet<>(result.changedKeys());
      result.changes().stream()
          .filter(RefreshService.Change::changed)
          .forEach(change -> keys.add(change.key()));
      jdbc.sql(
              "INSERT INTO config_refresh_history (requested_at, requested_by, endpoint, service_id,"
                  + " instance_uri, ok, changed_keys, error) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")
          .params(
              now,
              by,
              mode.endpoint(),
              result.instance().serviceId(),
              result.instance().uri(),
              result.ok(),
              cut(String.join("\n", keys), 8000),
              cut(result.error(), 1000))
          .update();
    }
  }

  public List<RefreshHistoryEntry> recent() {
    return jdbc.sql(
            "SELECT requested_at, requested_by, endpoint, service_id, instance_uri, ok, changed_keys,"
                + " error FROM config_refresh_history ORDER BY id DESC LIMIT "
                + LIMIT)
        .query((rs, row) -> {
          var keys = rs.getString("changed_keys");
          return new RefreshHistoryEntry(
              rs.getObject("requested_at", OffsetDateTime.class),
              rs.getString("requested_by"),
              rs.getString("endpoint"),
              rs.getString("service_id"),
              rs.getString("instance_uri"),
              rs.getBoolean("ok"),
              keys == null || keys.isEmpty() ? List.of() : List.of(keys.split("\n")),
              rs.getString("error"));
        })
        .list();
  }

  private static String cut(String value, int max) {
    return value == null || value.length() <= max ? value : value.substring(0, max);
  }
}
