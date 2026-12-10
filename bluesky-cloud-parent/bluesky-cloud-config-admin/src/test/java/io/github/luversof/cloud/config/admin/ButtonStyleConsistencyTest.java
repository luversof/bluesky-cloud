package io.github.luversof.cloud.config.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * 단추 모양은 dynamiccrud2 와 같이: 테두리 없는 btn-ghost 는 취소 · 닫기 · 로그아웃 단추에만 쓰고, 이동 링크 · 동작 단추는 테두리 있는 btn,
 * 작은 아이콘 단추는 icon-btn, 모두 펼치기 · 접기는 _components/allToggle 을 쓴다.
 */
class ButtonStyleConsistencyTest {

  private static final Pattern GHOST_LINK = Pattern.compile("<a class=\"btn[^\"]*btn-ghost");
  private static final Pattern XS_GHOST = Pattern.compile("btn-xs btn-ghost");
  private static final Pattern HAND_FOLD = Pattern.compile("data-fold=|모두 펼치기</button>");

  @Test
  void screensUseTheDynamiccrud2ButtonStyles() throws IOException {
    try (Stream<Path> files = Files.walk(Path.of("src/main/jte"))) {
      var offenders =
          files
              .filter(path -> path.toString().endsWith(".jte"))
              .filter(path -> {
                var text = read(path);
                return GHOST_LINK.matcher(text).find()
                    || XS_GHOST.matcher(text).find()
                    || (!path.endsWith("allToggle.jte") && HAND_FOLD.matcher(text).find());
              })
              .toList();
      assertThat(offenders).isEmpty();
    }
  }

  private static String read(Path path) {
    try {
      return Files.readString(path, StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }
}
