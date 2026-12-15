package io.github.luversof.cloud.config.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * 공통 화면 부품의 원본은 bluesky-project 의 bluesky-web-ui(jte/_components · js/ui.js)이고, 이 앱의 것은 복사본이다. 원본은
 * dynamiccrud2 모양(문구는 Msg.t 키)이라, 이 앱에는 ui-messages.properties 의 한국어 글자로 바꾸고 Crumb 를 이 앱의 것으로 가져온다.
 * 복사본이 원본과 다르면 실패한다. 원본을 고친 뒤 {@code mvn test -Dtest=SharedUiCopyTest -Dui.sync=true} 로 다시 만든다.
 *
 * <p>bluesky-project 가 옆 폴더에 없으면(Jenkins 등) 건너뛴다 - 빌드가 다른 저장소에 묶이지 않게.
 */
class SharedUiCopyTest {

  private static final Path UI =
      Path.of("../../../bluesky-project/bluesky-parent/bluesky-web/bluesky-web-ui");
  private static final Path APP = Path.of("src/main");
  private static final boolean SYNC = Boolean.getBoolean("ui.sync");
  private static final String HOW =
      "여기서 고치지 말고 원본을 고친 뒤 mvn test -Dtest=SharedUiCopyTest -Dui.sync=true";

  /** {@code t("키", 인자…)} 또는 {@code net.luversof…Msg.t("키")} - 인자는 변수 이름. */
  private static final Pattern CALL =
      Pattern.compile(
          "(?:net\\.luversof\\.web\\.dynamiccrud2\\.config\\.Msg\\.)?\\bt\\(\"([\\w.]+)\"((?:,\\s*[\\w.]+)*)\\)");

  private static final Pattern ARG = Pattern.compile("\\{(\\d)}");

  @Test
  void componentsAndScriptAreCopiesOfBlueskyWebUi() throws IOException {
    assumeTrue(Files.isDirectory(UI), "bluesky-project 가 옆 폴더에 없다");
    var ko = load(UI.resolve("jte/ui-messages.properties"));
    try (Stream<Path> files = Files.list(UI.resolve("jte/_components"))) {
      for (var original : files.toList()) {
        var name = original.getFileName().toString();
        check(
            APP.resolve("jte/_components").resolve(name),
            "<%-- bluesky-web-ui/jte/_components/"
                + name
                + " 복사본(문구는 한국어 글자로). "
                + HOW
                + " --%>\n"
                + korean(read(original), ko));
      }
    }
    for (var script : new String[] {"ui.js", "reorder.js"}) {
      check(
          APP.resolve("resources/static/js").resolve(script),
          "// bluesky-web-ui/js/"
              + script
              + " 복사본. "
              + HOW
              + "\n"
              + read(UI.resolve("js").resolve(script)));
    }
  }

  /** 원본의 Msg.t 호출을 한국어 글자(인자가 있으면 이어 붙이는 식)로, dynamiccrud2 의 Crumb 를 이 앱의 것으로. */
  static String korean(String text, Properties ko) {
    text =
        text.replace("@import static net.luversof.web.dynamiccrud2.config.Msg.t\n", "")
            .replace(
                "net.luversof.web.dynamiccrud2.admin.controller.Crumb",
                "io.github.luversof.cloud.config.admin.Crumb");
    var matcher = CALL.matcher(text);
    var out = new StringBuilder();
    while (matcher.find()) {
      var pattern = ko.getProperty(matcher.group(1));
      assertThat(pattern).as("ui-messages.properties 의 " + matcher.group(1)).isNotNull();
      var args =
          matcher.group(2).isEmpty()
              ? new String[0]
              : matcher.group(2).substring(1).trim().split("\\s*,\\s*");
      matcher.appendReplacement(out, Matcher.quoteReplacement(expression(pattern, args)));
    }
    // 글자만 있는 식 ${"현재 위치"} 은 맨 글자로
    return LITERAL.matcher(matcher.appendTail(out)).replaceAll("$1");
  }

  private static final Pattern LITERAL = Pattern.compile("\\$\\{\"([^\"\\\\]*)\"}");

  /** "{0} 도움말" + (title) -> title + " 도움말". 인자가 있는 문구는 MessageFormat 이라 '' 는 ' 하나. */
  private static String expression(String pattern, String[] args) {
    if (args.length == 0) {
      return quote(pattern);
    }
    var parts = new ArrayList<String>();
    var matcher = ARG.matcher(pattern.replace("''", "'"));
    var literal = new StringBuilder();
    var from = 0;
    var unescaped = pattern.replace("''", "'");
    while (matcher.find()) {
      literal.append(unescaped, from, matcher.start());
      if (!literal.isEmpty()) {
        parts.add(quote(literal.toString()));
        literal.setLength(0);
      }
      parts.add(args[Integer.parseInt(matcher.group(1))]);
      from = matcher.end();
    }
    if (from < unescaped.length()) {
      parts.add(quote(unescaped.substring(from)));
    }
    return String.join(" + ", parts);
  }

  private static String quote(String text) {
    return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
  }

  /**
   * 안내 상자는 _components/alert 하나로 그린다. 화면 · 스크립트가 class="alert …" 를 손으로 만들면 모양 · 아이콘 · role 이 갈라진다.
   */
  @Test
  void screensUseTheSharedAlert() throws IOException {
    var raw = Pattern.compile("class(Name)?\\s*=\\s*\"alert\\b");
    try (Stream<Path> files = Files.walk(APP)) {
      var offenders =
          files
              .filter(path -> path.toString().matches(".*\\.(jte|js)$"))
              .filter(path -> !path.endsWith("alert.jte") && !path.endsWith("ui.js"))
              .filter(path -> {
                try {
                  return raw.matcher(read(path)).find();
                } catch (IOException e) {
                  throw new UncheckedIOException(e);
                }
              })
              .toList();
      assertThat(offenders).as("@template._components.alert 를 쓴다").isEmpty();
    }
  }

  /**
   * 구역 카드는 _components/card 로 그린다. div · section 에 class="card" 를 손으로 달면 제목 줄 · 여백이
   * 갈라진다(2026-12-12). 폼 · 대화상자 · 접는 목록처럼 요소 자체가 카드인 곳(form · dialog · details)은 부품이 그 요소가 될 수 없어
   * .card 클래스를 그대로 쓴다.
   */
  @Test
  void screensUseTheSharedCard() throws IOException {
    var raw = Pattern.compile("<(div|section)\\b[^>]*\\sclass=\"(?:[^\"]*\\s)?card[\\s\"]");
    try (Stream<Path> files = Files.walk(APP)) {
      var offenders =
          files
              .filter(path -> path.toString().endsWith(".jte"))
              .filter(path -> !path.endsWith("card.jte"))
              .filter(path -> {
                try {
                  return raw.matcher(read(path)).find();
                } catch (IOException e) {
                  throw new UncheckedIOException(e);
                }
              })
              .toList();
      assertThat(offenders).as("@template._components.card 를 쓴다").isEmpty();
    }
  }

  /** 화면 제목(h1)은 _components/pageHeader 로 그린다(2026-12-12). 화면 낭독기에만 두는 제목(sr-only)은 뺀다. */
  @Test
  void screensUseTheSharedPageHeader() throws IOException {
    try (Stream<Path> files = Files.walk(APP)) {
      var offenders =
          files
              .filter(path -> path.toString().endsWith(".jte"))
              .filter(path -> !path.endsWith("pageHeader.jte"))
              .filter(path -> {
                try {
                  return read(path)
                      .lines()
                      .anyMatch(line -> line.contains("<h1") && !line.contains("sr-only"));
                } catch (IOException e) {
                  throw new UncheckedIOException(e);
                }
              })
              .toList();
      assertThat(offenders).as("@template._components.pageHeader 를 쓴다").isEmpty();
    }
  }

  /**
   * 공용 부품(themeToggle · allToggle · help)의 모양은 bluesky-web-ui/components/icon-help.css 한곳에
   * 둔다(2026-12-13). 앱 main.css 는 자리 맞춤만 덧붙이고 기본 규칙을 다시 쓰지 않는다.
   */
  @Test
  void sharedIconAndHelpStylesAreNotCopiedHere() throws IOException {
    var base = Pattern.compile("(?m)^\\s*\\.(icon-btn|help|help-btn|help-tip)\\s*[{,]");
    assertThat(base.matcher(read(Path.of("src/main/frontend/main.css"))).find())
        .as("공용 icon-help.css 를 쓴다")
        .isFalse();
  }

  private static void check(Path copy, String expected) throws IOException {
    if (SYNC) {
      Files.writeString(copy, expected, StandardCharsets.UTF_8);
      return;
    }
    assertThat(Files.exists(copy) ? read(copy) : null).as(copy.toString()).isEqualTo(expected);
  }

  private static String read(Path path) throws IOException {
    return Files.readString(path, StandardCharsets.UTF_8).replace("\r\n", "\n");
  }

  private static Properties load(Path path) throws IOException {
    var properties = new Properties();
    try (Reader reader = Files.newBufferedReader(path, StandardCharsets.ISO_8859_1)) {
      properties.load(reader);
    }
    return properties;
  }
}
