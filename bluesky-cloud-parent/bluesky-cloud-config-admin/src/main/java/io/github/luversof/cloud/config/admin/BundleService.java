package io.github.luversof.cloud.config.admin;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bundle 정의({@code config_bundle_definition})와 앱이 포함하는 Bundle 목록({@code config_bundle}). config
 * server 가 앱 이름 앞에 순서대로 끼워 읽는다 - 뒤에 적은 Bundle 이 이긴다. Bundle 의 값은 application 이 Bundle 이름인 {@code
 * config_property} 행이라 편집 화면을 그대로 쓴다.
 *
 * <p>앱에는 정의한 Bundle 만 넣는다. Bundle 은 Bundle 을 포함하지 못한다. 저장하면 곧바로 운영에 쓰인다(초안 없음).
 */
@Service
public class BundleService {

  private static final int MAX_LENGTH = 50;

  private static final DateTimeFormatter FORMAT =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  /** 앱의 Bundle 목록을 바꾼 한 번. before · after 는 적용 순서. */
  public record Change(
      List<String> before, List<String> after, OffsetDateTime changedAt, String changedBy) {

    /** 서버 시간대로 보인다. */
    public String changedAtText() {
      return changedAt.atZoneSameInstant(ZoneId.systemDefault()).format(FORMAT);
    }
  }

  private final JdbcClient jdbc;

  public BundleService(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** 앱의 Bundle, 적용 순서(뒤가 이김). */
  public List<String> bundles(String application) {
    return jdbc.sql(
            "SELECT bundle FROM config_bundle WHERE application = :application ORDER BY position, bundle")
        .param("application", application)
        .query(String.class)
        .list();
  }

  /** Bundle 을 가진 앱마다 그 Bundle, 적용 순서. 앱 이름 순. */
  public Map<String, List<String>> assignments() {
    var assignments = new LinkedHashMap<String, List<String>>();
    jdbc.sql("SELECT application, bundle FROM config_bundle ORDER BY application, position, bundle")
        .query(rs -> {
          assignments
              .computeIfAbsent(rs.getString("application"), application -> new ArrayList<>())
              .add(rs.getString("bundle"));
        });
    return assignments;
  }

  /** 정의한 Bundle 이름, 이름 순. */
  public List<String> definitions() {
    return jdbc.sql("SELECT bundle FROM config_bundle_definition ORDER BY bundle")
        .query(String.class)
        .list();
  }

  /**
   * Bundle 을 정의한다. 값은 그 이름을 application 으로 열어 넣는다.
   *
   * @throws IllegalArgumentException 이름이 맞지 않거나, 이미 있거나, Bundle 을 가진 앱 이름이면. 저장하지 않는다
   */
  @Transactional
  public void define(String name) {
    var bundle = name == null ? "" : name.strip();
    if (bundle.isEmpty()) {
      throw new IllegalArgumentException("Bundle 이름을 입력하세요.");
    }
    checkName(bundle, "Bundle 이름");
    if (bundle.equals("application")) {
      throw new IllegalArgumentException("application 은 모든 앱이 받는 공통 설정이라 Bundle 로 정할 수 없습니다.");
    }
    if (definitions().contains(bundle)) {
      throw new IllegalArgumentException(bundle + " 는 이미 있는 Bundle 입니다.");
    }
    if (!bundles(bundle).isEmpty()) {
      throw new IllegalArgumentException(bundle + " 는 Bundle 을 포함하고 있어 Bundle 로 정할 수 없습니다.");
    }
    if (hasValues(bundle)) {
      throw new IllegalArgumentException(
          bundle + " 는 값(초안 포함)이 있는 application 이라 Bundle 로 정할 수 없습니다. 다른 이름을 쓰세요.");
    }
    jdbc.sql("INSERT INTO config_bundle_definition (bundle) VALUES (:bundle)")
        .param("bundle", bundle)
        .update();
  }

  /**
   * Bundle 정의를 지운다. 되돌릴 수 없는 값 삭제를 피하려고, 쓰는 앱이 없고 값(운영 · 초안)도 없을 때만 지운다.
   *
   * @throws IllegalArgumentException Bundle 이 아니거나, 쓰는 앱이 있거나, 값이 남아 있으면. 지우지 않는다
   */
  @Transactional
  public void remove(String name) {
    if (!definitions().contains(name)) {
      throw new IllegalArgumentException(name + " 는 Bundle 이 아닙니다.");
    }
    var users =
        jdbc.sql(
                "SELECT application FROM config_bundle WHERE bundle = :bundle ORDER BY application")
            .param("bundle", name)
            .query(String.class)
            .list();
    if (!users.isEmpty()) {
      throw new IllegalArgumentException(
          name + " 를 쓰는 앱이 있습니다(" + String.join(", ", users) + "). 그 앱 편집 화면에서 먼저 빼세요.");
    }
    if (hasValues(name)) {
      throw new IllegalArgumentException(
          name + " 에 값(초안 포함)이 남아 있습니다. 편집 화면에서 값을 모두 지우고 반영한 뒤 지우세요.");
    }
    jdbc.sql("DELETE FROM config_bundle_definition WHERE bundle = :bundle")
        .param("bundle", name)
        .update();
  }

  /** 이 이름의 값이 운영이나 초안에 있는가. */
  private boolean hasValues(String application) {
    return jdbc.sql(
                "SELECT (SELECT COUNT(*) FROM config_property WHERE application = :application)"
                    + " + (SELECT COUNT(*) FROM config_property_draft"
                    + " WHERE application = :application)")
            .param("application", application)
            .query(Long.class)
            .single()
        > 0;
  }

  /** 앱의 Bundle 목록을 바꾼 이력, 최근 것부터. */
  public List<Change> history(String application) {
    return jdbc.sql(
            "SELECT before_bundles, after_bundles, changed_at, changed_by FROM config_bundle_history"
                + " WHERE application = :application ORDER BY id DESC")
        .param("application", application)
        .query((rs, rowNum) ->
            new Change(
                lines(rs.getString("before_bundles")),
                lines(rs.getString("after_bundles")),
                rs.getObject("changed_at", OffsetDateTime.class),
                rs.getString("changed_by")))
        .list();
  }

  /**
   * 한 줄에 Bundle 이름 하나. 빈 줄과 {@code #} 줄은 건너뛴다. 목록이 달라졌으면 이력을 남긴다.
   *
   * @param changedBy 바꾼 사람(GitHub login)
   * @throws IllegalArgumentException 읽을 수 없거나, 정의하지 않은 이름이거나, Bundle 이 Bundle 을 포함하게 되면. 저장하지 않는다
   */
  @Transactional
  public void save(String application, String text, String changedBy) {
    var bundles = parse(application, text);
    var defined = definitions();
    if (!bundles.isEmpty() && defined.contains(application)) {
      throw new IllegalArgumentException(application + " 는 Bundle 이라 Bundle 을 포함할 수 없습니다.");
    }
    for (var bundle : bundles) {
      if (!defined.contains(bundle)) {
        throw new IllegalArgumentException(bundle + " 는 Bundle 이 아닙니다. Bundle 화면에서 먼저 추가하세요.");
      }
    }
    var before = bundles(application);
    if (before.equals(bundles)) {
      return;
    }
    jdbc.sql(
            "INSERT INTO config_bundle_history (application, before_bundles, after_bundles, changed_at,"
                + " changed_by) VALUES (?, ?, ?, ?, ?)")
        .params(
            application,
            String.join("\n", before),
            String.join("\n", bundles),
            OffsetDateTime.now(),
            changedBy)
        .update();
    jdbc.sql("DELETE FROM config_bundle WHERE application = :application")
        .param("application", application)
        .update();
    var position = 0;
    for (var bundle : bundles) {
      jdbc.sql(
              "INSERT INTO config_bundle (application, bundle, position) VALUES (:application, :bundle, :position)")
          .param("application", application)
          .param("bundle", bundle)
          .param("position", ++position)
          .update();
    }
  }

  private static List<String> lines(String text) {
    return text.isEmpty() ? List.of() : List.of(text.split("\n"));
  }

  static List<String> parse(String application, String text) {
    var bundles = new LinkedHashSet<String>();
    var lines = text.split("\\r?\\n");
    for (var i = 0; i < lines.length; i++) {
      var name = lines[i].strip();
      if (name.isEmpty() || name.startsWith("#")) {
        continue;
      }
      var line = (i + 1) + "번째 줄";
      checkName(name, line);
      if (name.equals(application) || name.equals("application")) {
        throw new IllegalArgumentException(line + ": " + name + " 는 Bundle 로 넣을 수 없습니다.");
      }
      if (!bundles.add(name)) {
        throw new IllegalArgumentException(line + ": " + name + " 가 두 번 나옵니다.");
      }
    }
    return new ArrayList<>(bundles);
  }

  private static void checkName(String name, String where) {
    if (name.length() > MAX_LENGTH || name.contains(",")) {
      throw new IllegalArgumentException(where + ": " + MAX_LENGTH + "자 이하, 쉼표 없는 이름이어야 합니다.");
    }
  }
}
