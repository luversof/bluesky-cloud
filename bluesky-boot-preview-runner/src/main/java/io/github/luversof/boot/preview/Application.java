package io.github.luversof.boot.preview;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 빈 bluesky-boot 앱. 미리보기 계산만 한다(docs/adr/0002). */
@SpringBootApplication
public class Application {

  public static void main(String[] args) {
    SpringApplication.run(Application.class, args);
  }
}
