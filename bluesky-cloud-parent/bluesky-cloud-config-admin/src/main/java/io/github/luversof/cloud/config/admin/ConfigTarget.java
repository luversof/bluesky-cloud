package io.github.luversof.cloud.config.admin;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 편집 대상: config server 가 한 번에 내려주는 application · profile · label 묶음.
 *
 * @param application 앱 이름(공통 설정은 {@code application})
 * @param profile 없으면 null(profile 없이 요청할 때 내려가는 값)
 * @param label 비우면 {@code master}
 */
public record ConfigTarget(String application, String profile, String label) {

  public static final String DEFAULT_LABEL = "master";

  private static final int MAX_LENGTH = 50;

  public ConfigTarget {
    application = trimToNull(application);
    profile = trimToNull(profile);
    label = trimToNull(label);
    if (application == null) {
      throw new IllegalArgumentException("application 을 입력하세요.");
    }
    if (label == null) {
      label = DEFAULT_LABEL;
    }
    for (var value : new String[] {application, profile, label}) {
      if (value != null && value.length() > MAX_LENGTH) {
        throw new IllegalArgumentException(MAX_LENGTH + "자를 넘을 수 없습니다: " + value);
      }
    }
  }

  /** SQL 비교용: profile 이 없으면 빈 문자열({@code COALESCE("PROFILE", '')} 과 맞춘다). */
  public String profileKey() {
    return profile == null ? "" : profile;
  }

  /** 화면에서 target 을 다시 여는 query string. */
  public String query() {
    return "application="
        + encode(application)
        + "&profile="
        + encode(profileKey())
        + "&label="
        + encode(label);
  }

  public String displayName() {
    return application + " / " + (profile == null ? "(profile 없음)" : profile) + " / " + label;
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  private static String trimToNull(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    return value.trim();
  }
}
