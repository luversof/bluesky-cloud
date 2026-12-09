package io.github.luversof.cloud.config.admin;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 앱이 포함하는 Bundle 목록({@code config_bundle}). config server 가 앱 이름 앞에 순서대로 끼워 읽는다 - 뒤에 적은 Bundle 이
 * 이긴다. Bundle 의 값은 application 이 Bundle 이름인 {@code config_property} 행이라 편집 화면을 그대로 쓴다.
 *
 * <p>저장하면 곧바로 운영에 쓰인다(초안 없음).
 */
@Service
public class BundleService {

  private static final int MAX_LENGTH = 50;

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

  /** 어느 앱엔가 포함된 이름 전부. */
  public Set<String> bundleNames() {
    return Set.copyOf(
        jdbc.sql("SELECT DISTINCT bundle FROM config_bundle").query(String.class).list());
  }

  /**
   * 한 줄에 Bundle 이름 하나. 빈 줄과 {@code #} 줄은 건너뛴다.
   *
   * @throws IllegalArgumentException 읽을 수 없거나 Bundle 이 Bundle 을 포함하게 되면. 저장하지 않는다
   */
  @Transactional
  public void save(String application, String text) {
    var bundles = parse(application, text);
    for (var bundle : bundles) {
      if (!bundles(bundle).isEmpty()) {
        throw new IllegalArgumentException(bundle + " 는 Bundle 을 포함하고 있어 Bundle 로 쓸 수 없습니다.");
      }
    }
    if (!bundles.isEmpty()) {
      var users =
          jdbc.sql(
                  "SELECT application FROM config_bundle WHERE bundle = :application ORDER BY application")
              .param("application", application)
              .query(String.class)
              .list();
      if (!users.isEmpty()) {
        throw new IllegalArgumentException(
            application + " 는 " + String.join(", ", users) + " 의 Bundle 이라 Bundle 을 포함할 수 없습니다.");
      }
    }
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

  static List<String> parse(String application, String text) {
    var bundles = new LinkedHashSet<String>();
    var lines = text.split("\\r?\\n");
    for (var i = 0; i < lines.length; i++) {
      var name = lines[i].strip();
      if (name.isEmpty() || name.startsWith("#")) {
        continue;
      }
      var line = (i + 1) + "번째 줄";
      if (name.length() > MAX_LENGTH || name.contains(",")) {
        throw new IllegalArgumentException(line + ": " + MAX_LENGTH + "자 이하, 쉼표 없는 이름이어야 합니다.");
      }
      if (name.equals(application) || name.equals("application")) {
        throw new IllegalArgumentException(line + ": " + name + " 는 Bundle 로 넣을 수 없습니다.");
      }
      if (!bundles.add(name)) {
        throw new IllegalArgumentException(line + ": " + name + " 가 두 번 나옵니다.");
      }
    }
    return new ArrayList<>(bundles);
  }
}
