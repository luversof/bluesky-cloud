package io.github.luversof.boot.preview;

import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.annotation.ImportCandidates;

/**
 * 빈 bluesky-boot 앱. 미리보기 계산만 한다(docs/adr/0002).
 *
 * <p>이 앱 자신은 bluesky-boot 자동 설정을 쓰지 않는다: bluesky-boot 는 context 를 static 으로 들고 있어, 계산하고 닫은 미리보기
 * context 를 이 앱의 interceptor · 예외 처리기가 보면 모든 요청이 실패한다.
 */
@SpringBootApplication
public class Application {

  public static void main(String[] args) {
    var blueskyAutoConfigurations =
        ImportCandidates.load(AutoConfiguration.class, Application.class.getClassLoader())
            .getCandidates()
            .stream()
            .filter(name -> name.startsWith("io.github.luversof."))
            .collect(Collectors.joining(","));
    var application = new SpringApplication(Application.class);
    application.setDefaultProperties(
        Map.of("spring.autoconfigure.exclude", blueskyAutoConfigurations));
    application.run(args);
  }
}
