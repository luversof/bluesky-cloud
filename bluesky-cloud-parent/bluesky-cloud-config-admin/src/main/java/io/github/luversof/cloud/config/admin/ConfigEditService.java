package io.github.luversof.cloud.config.admin;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.luversof.cloud.config.admin.PropertyEntry.Change;

/**
 * 편집한 전체 설정으로 초안을 만들고(stageText), 바뀐 점을 보여 주고(changes), 운영 값에 반영한다(publish).
 *
 * <p>운영 값은 config server 가 읽는 {@code config_property}, 초안은 {@code config_property_draft} 에 바뀌는 키만
 * 둔다.
 */
@Service
public class ConfigEditService {

  private static final String WHERE_TARGET =
      " WHERE application = :application AND COALESCE(profile, '') = :profile AND label = :label";

  private static final int MAX_KEY_LENGTH = 256;

  private static final int MAX_VALUE_LENGTH = 1024;

  private final JdbcClient jdbc;

  public ConfigEditService(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public List<TargetSummary> targets() {
    return jdbc.sql(
            """
            SELECT application, profile, label, SUM(live) AS live_count, SUM(draft) AS draft_count
            FROM (
              SELECT application, profile, label, 1 AS live, 0 AS draft FROM config_property
              UNION ALL
              SELECT application, profile, label, 0, 1 FROM config_property_draft
            ) t
            GROUP BY application, profile, label
            ORDER BY application, profile NULLS FIRST, label
            """)
        .query((rs, rowNum) ->
            new TargetSummary(
                new ConfigTarget(
                    rs.getString("application"), rs.getString("profile"), rs.getString("label")),
                rs.getInt("live_count"),
                rs.getInt("draft_count")))
        .list();
  }

  /** 운영 키와 초안 키를 합친 전체 목록(키 순). */
  public List<PropertyEntry> entries(ConfigTarget target) {
    var live = values("config_property", target);
    var draft = values("config_property_draft", target);
    var keys = new TreeSet<>(live.keySet());
    keys.addAll(draft.keySet());
    return keys.stream()
        .map(key -> {
          var liveValue = live.get(key);
          if (!draft.containsKey(key)) {
            return new PropertyEntry(key, liveValue, liveValue, Change.UNCHANGED);
          }
          var newValue = draft.get(key);
          Change change;
          if (newValue == null) {
            change = Change.DELETED;
          } else if (liveValue == null) {
            change = Change.ADDED;
          } else {
            change = Change.CHANGED;
          }
          return new PropertyEntry(key, liveValue, newValue, change);
        })
        .toList();
  }

  /** 반영하면 바뀌는 키만. */
  public List<PropertyEntry> changes(ConfigTarget target) {
    return entries(target).stream().filter(entry -> entry.change() != Change.UNCHANGED).toList();
  }

  /**
   * 초안까지 반영한 전체 설정을 {@code key=value} 한 줄씩(키 순). 편집 화면 textarea 의 처음 내용.
   *
   * <p>shortcut: 줄바꿈이 든 값은 한 줄로 못 담아 그대로 두면 다음 저장 때 잘린다. 그런 값이 생기면 이스케이프를 넣는다.
   */
  public String text(ConfigTarget target) {
    var text = new StringBuilder();
    for (var entry : entries(target)) {
      if (entry.change() != Change.DELETED) {
        text.append(entry.key()).append('=').append(entry.newValue()).append('\n');
      }
    }
    return text.toString();
  }

  /**
   * 편집한 전체 설정으로 초안을 바꾼다. 운영 값과 다른 키만 초안에 남고, 글에서 빠진 운영 키는 삭제로 남는다.
   *
   * @throws IllegalArgumentException 글을 읽을 수 없을 때(줄 번호를 알려 준다). 초안은 그대로다.
   */
  @Transactional
  public void stageText(ConfigTarget target, String text) {
    stage(target, parse(text));
  }

  /**
   * 모듈 편집: bluesky-boot 설정만 text 로 바꾸고, 그 밖의 키는 지금 초안 그대로 둔다.
   *
   * @throws IllegalArgumentException 글을 읽을 수 없거나 bluesky-boot 가 아닌 키가 있을 때. 초안은 그대로다.
   */
  @Transactional
  public void stageModules(ConfigTarget target, String text) {
    var modules = parse(text);
    modules.keySet().stream()
        .filter(key -> !key.startsWith(MODULE_PREFIX))
        .findFirst()
        .ifPresent(key -> {
          throw new IllegalArgumentException("bluesky-boot 설정만 쓸 수 있습니다: " + key);
        });
    var desired = new LinkedHashMap<String, String>();
    afterPublish(target)
        .forEach((key, value) -> {
          if (!key.startsWith(MODULE_PREFIX)) {
            desired.put(key, value);
          }
        });
    desired.putAll(modules);
    stage(target, desired);
  }

  /** 모듈 편집이 다루는 키(bluesky-boot 설정). */
  static final String MODULE_PREFIX = "bluesky-boot.";

  private void stage(ConfigTarget target, Map<String, String> desired) {
    var live = values("config_property", target);
    discard(target);
    desired.forEach((key, value) -> {
      if (!value.equals(live.get(key))) {
        insertDraft(target, key, value);
      }
    });
    live.keySet().stream()
        .filter(key -> !desired.containsKey(key))
        .forEach(key -> insertDraft(target, key, null));
  }

  /**
   * {@code key=value} 줄을 읽는다. 빈 줄과 {@code #} 주석은 건너뛴다. 키 앞뒤 · 값 앞 공백은 지우고, 값은 그 밖에 손대지 않는다({@code
   * {cipher}} · 역슬래시 그대로 - properties 이스케이프를 쓰지 않는다).
   */
  static Map<String, String> parse(String text) {
    var result = new LinkedHashMap<String, String>();
    var lines = text == null ? new String[0] : text.split("\r?\n", -1);
    for (int i = 0; i < lines.length; i++) {
      var line = lines[i];
      if (line.isBlank() || line.stripLeading().startsWith("#")) {
        continue;
      }
      var lineNo = i + 1;
      var separator = line.indexOf('=');
      if (separator < 0) {
        throw new IllegalArgumentException(lineNo + "번째 줄에 = 가 없습니다: " + line.strip());
      }
      var key = line.substring(0, separator).strip();
      var value = line.substring(separator + 1).stripLeading();
      if (key.isEmpty()) {
        throw new IllegalArgumentException(lineNo + "번째 줄에 키가 없습니다.");
      }
      if (key.length() > MAX_KEY_LENGTH) {
        throw new IllegalArgumentException(lineNo + "번째 줄: 키는 " + MAX_KEY_LENGTH + "자를 넘을 수 없습니다.");
      }
      if (value.length() > MAX_VALUE_LENGTH) {
        throw new IllegalArgumentException(
            lineNo + "번째 줄: 값은 " + MAX_VALUE_LENGTH + "자를 넘을 수 없습니다.");
      }
      if (result.put(key, value) != null) {
        throw new IllegalArgumentException(lineNo + "번째 줄: " + key + " 키가 두 번 나옵니다.");
      }
    }
    return result;
  }

  public void discard(ConfigTarget target) {
    params(jdbc.sql("DELETE FROM config_property_draft" + WHERE_TARGET), target).update();
  }

  /**
   * 초안을 운영 값에 반영하고 키마다 이력을 남긴다. 한 트랜잭션이라 config server 는 반쯤 바뀐 상태를 보지 않는다.
   *
   * @param publishedBy 반영한 사람(GitHub login)
   * @return 반영한 키 수
   */
  @Transactional
  public int publish(ConfigTarget target, String publishedBy) {
    var changes = changes(target);
    var now = OffsetDateTime.now();
    for (var change : changes) {
      params(
              jdbc.sql("DELETE FROM config_property" + WHERE_TARGET + " AND property_key = :key"),
              target)
          .param("key", change.key())
          .update();
      if (change.newValue() != null) {
        jdbc.sql(
                "INSERT INTO config_property (application, profile, label, property_key,"
                    + " property_value) VALUES (?, ?, ?, ?, ?)")
            .params(
                target.application(),
                target.profile(),
                target.label(),
                change.key(),
                change.newValue())
            .update();
      }
      jdbc.sql(
              "INSERT INTO config_property_history (application, profile, label, property_key,"
                  + " before_value, after_value, published_at, published_by)"
                  + " VALUES (?, ?, ?, ?, ?, ?, ?, ?)")
          .params(
              target.application(),
              target.profile(),
              target.label(),
              change.key(),
              change.liveValue(),
              change.newValue(),
              now,
              publishedBy)
          .update();
    }
    discard(target);
    return changes.size();
  }

  /** 반영 이력, 최근 것부터. */
  public List<HistoryEntry> history(ConfigTarget target) {
    return params(
            jdbc.sql(
                "SELECT application, profile, label, property_key, before_value, after_value,"
                    + " published_at, published_by FROM config_property_history"
                    + WHERE_TARGET
                    + " ORDER BY id DESC"),
            target)
        .query(HISTORY_ROW)
        .list();
  }

  /** 모든 대상의 반영 이력, 최근 것부터 limit 줄. */
  public List<HistoryEntry> recentHistory(int limit) {
    return jdbc.sql(
            "SELECT application, profile, label, property_key, before_value, after_value,"
                + " published_at, published_by FROM config_property_history ORDER BY id DESC"
                + " LIMIT :limit")
        .param("limit", limit)
        .query(HISTORY_ROW)
        .list();
  }

  private static final org.springframework.jdbc.core.RowMapper<HistoryEntry> HISTORY_ROW =
      (rs, rowNum) ->
          new HistoryEntry(
              new ConfigTarget(
                  rs.getString("application"), rs.getString("profile"), rs.getString("label")),
              rs.getString("property_key"),
              rs.getString("before_value"),
              rs.getString("after_value"),
              rs.getObject("published_at", OffsetDateTime.class),
              rs.getString("published_by"));

  /** 키 → 값. 초안 테이블에선 null 값(삭제)도 키로 남는다. */
  /** 지금 운영 값. */
  public Map<String, String> live(ConfigTarget target) {
    return values("config_property", target);
  }

  /** 초안을 반영하면 남을 값. */
  public Map<String, String> afterPublish(ConfigTarget target) {
    var result = new HashMap<String, String>();
    for (var entry : entries(target)) {
      if (entry.newValue() != null) {
        result.put(entry.key(), entry.newValue());
      }
    }
    return result;
  }

  private Map<String, String> values(String table, ConfigTarget target) {
    var result = new HashMap<String, String>();
    params(jdbc.sql("SELECT property_key, property_value FROM " + table + WHERE_TARGET), target)
        .query(rs -> {
          result.put(rs.getString("property_key"), rs.getString("property_value"));
        });
    return result;
  }

  private void insertDraft(ConfigTarget target, String key, String value) {
    jdbc.sql(
            "INSERT INTO config_property_draft (application, profile, label, property_key,"
                + " property_value) VALUES (?, ?, ?, ?, ?)")
        .params(target.application(), target.profile(), target.label(), key, value)
        .update();
  }

  private static JdbcClient.StatementSpec params(
      JdbcClient.StatementSpec spec, ConfigTarget target) {
    return spec.param("application", target.application())
        .param("profile", target.profileKey())
        .param("label", target.label());
  }
}
