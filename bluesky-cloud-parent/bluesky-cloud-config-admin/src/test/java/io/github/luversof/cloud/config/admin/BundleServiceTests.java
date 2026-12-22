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
    service.save("bluesky-project", "# shared\nbluesky-db\n\n  bluesky-cache  \n", null);
    assertThat(service.bundles("bluesky-project")).containsExactly("bluesky-db", "bluesky-cache");

    service.save("bluesky-project", "bluesky-cache\nbluesky-db", null);
    assertThat(service.assignments())
        .isEqualTo(Map.of("bluesky-project", List.of("bluesky-cache", "bluesky-db")));
    assertThat(service.definitions()).containsExactly("bluesky-cache", "bluesky-db");

    service.save("bluesky-project", "", null);
    assertThat(service.bundles("bluesky-project")).isEmpty();
  }

  @Test
  void rejectsSelfCommonDuplicateAndComma() {
    assertThatThrownBy(() -> service.save("app", "app", null)).hasMessageContaining("1번째 줄");
    assertThatThrownBy(() -> service.save("app", "application", null))
        .hasMessageContaining("넣을 수 없습니다");
    assertThatThrownBy(() -> service.save("app", "a\na", null))
        .hasMessageContaining("2번째 줄: a 가 두 번");
    assertThatThrownBy(() -> service.save("app", "a,b", null)).hasMessageContaining("쉼표");
  }

  @Test
  void onlyDefinedBundlesAndNoBundleInsideABundle() {
    assertThatThrownBy(() -> service.save("app", "shared", null))
        .hasMessageContaining("shared 는 Bundle 이 아닙니다");

    service.define("shared");
    service.save("app", "shared", null);
    assertThatThrownBy(() -> service.save("shared", "shared-2", null))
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

  /** 값이 있는 이름을 Bundle 로 정하면 {@link BundleService#remove} 가 거절해 되돌릴 수 없다. */
  @Test
  void defineRejectsANameThatHasValues() {
    var jdbc = JdbcClient.create(database);
    for (var table : List.of("config_property", "config_property_draft")) {
      jdbc.sql(
              "INSERT INTO "
                  + table
                  + " (application, label, property_key, property_value)"
                  + " VALUES ('app', 'master', 'k', 'v')")
          .update();
      assertThatThrownBy(() -> service.define("app"))
          .as(table)
          .hasMessageContaining("app 는 값(초안 포함)이 있는 application");
      jdbc.sql("DELETE FROM " + table).update();
    }
    service.define("app");
    assertThat(service.definitions()).containsExactly("app");
  }

  @Test
  void historyKeepsEachRealChangeNewestFirst() {
    service.define("a");
    service.define("b");
    service.save("app", "a", "alice");
    service.save("app", "a", "alice");
    service.save("app", "b\na", "bob");

    assertThat(service.history("app"))
        .as("같은 목록으로 저장하면 이력을 남기지 않는다")
        .extracting(change -> change.before() + ">" + change.after() + " " + change.changedBy())
        .containsExactly("[a]>[b, a] bob", "[]>[a] alice");
  }

  @Test
  void removeOnlyAnUnusedBundleWithoutValues() {
    service.define("shared");
    service.save("app", "shared", null);
    assertThatThrownBy(() -> service.remove("shared")).hasMessageContaining("쓰는 앱이 있습니다(app)");

    service.save("app", "", null);
    var jdbc = JdbcClient.create(database);
    jdbc.sql(
            "INSERT INTO config_property (application, label, property_key, property_value)"
                + " VALUES ('shared', 'master', 'k', 'v')")
        .update();
    assertThatThrownBy(() -> service.remove("shared")).hasMessageContaining("값(초안 포함)이 남아");

    jdbc.sql("DELETE FROM config_property").update();
    service.remove("shared");
    assertThat(service.definitions()).isEmpty();
    assertThatThrownBy(() -> service.remove("shared")).hasMessageContaining("Bundle 이 아닙니다");
  }
}
