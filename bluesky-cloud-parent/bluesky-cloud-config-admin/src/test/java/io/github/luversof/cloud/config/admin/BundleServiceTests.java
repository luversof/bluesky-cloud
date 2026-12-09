package io.github.luversof.cloud.config.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

class BundleServiceTests {

  private EmbeddedDatabase database;

  private BundleService service;

  @BeforeEach
  void setUp() {
    database =
        new EmbeddedDatabaseBuilder()
            .generateUniqueName(true)
            .setType(EmbeddedDatabaseType.H2)
            .addScripts("properties-schema.sql", "schema.sql")
            .build();
    service = new BundleService(JdbcClient.create(database));
  }

  @AfterEach
  void tearDown() {
    database.shutdown();
  }

  @Test
  void savesInWrittenOrderAndReplacesTheList() {
    service.define("bluesky-db");
    service.define(" bluesky-cache ");
    service.save("bluesky-project", "# shared\nbluesky-db\n\n  bluesky-cache  \n");
    assertThat(service.bundles("bluesky-project")).containsExactly("bluesky-db", "bluesky-cache");

    service.save("bluesky-project", "bluesky-cache\nbluesky-db");
    assertThat(service.assignments())
        .isEqualTo(Map.of("bluesky-project", List.of("bluesky-cache", "bluesky-db")));
    assertThat(service.definitions()).containsExactly("bluesky-cache", "bluesky-db");

    service.save("bluesky-project", "");
    assertThat(service.bundles("bluesky-project")).isEmpty();
  }

  @Test
  void rejectsSelfCommonDuplicateAndComma() {
    assertThatThrownBy(() -> service.save("app", "app")).hasMessageContaining("1번째 줄");
    assertThatThrownBy(() -> service.save("app", "application")).hasMessageContaining("넣을 수 없습니다");
    assertThatThrownBy(() -> service.save("app", "a\na")).hasMessageContaining("2번째 줄: a 가 두 번");
    assertThatThrownBy(() -> service.save("app", "a,b")).hasMessageContaining("쉼표");
  }

  @Test
  void onlyDefinedBundlesAndNoBundleInsideABundle() {
    assertThatThrownBy(() -> service.save("app", "shared"))
        .hasMessageContaining("shared 는 Bundle 이 아닙니다");

    service.define("shared");
    service.save("app", "shared");
    assertThatThrownBy(() -> service.save("shared", "shared-2"))
        .as("Bundle 은 Bundle 을 포함하지 못한다")
        .hasMessageContaining("shared 는 Bundle 이라");
    assertThatThrownBy(() -> service.define("app"))
        .as("Bundle 을 가진 앱은 Bundle 이 될 수 없다")
        .hasMessageContaining("app 는 Bundle 을 포함하고 있어");
    assertThat(service.bundles("app")).containsExactly("shared");
  }

  @Test
  void defineRejectsBlankCommonDuplicateAndComma() {
    assertThatThrownBy(() -> service.define("  ")).hasMessageContaining("입력하세요");
    assertThatThrownBy(() -> service.define("application")).hasMessageContaining("공통 설정");
    assertThatThrownBy(() -> service.define("a,b")).hasMessageContaining("쉼표");
    service.define("shared");
    assertThatThrownBy(() -> service.define("shared")).hasMessageContaining("이미 있는");
  }
}
