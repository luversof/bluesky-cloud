package io.github.luversof.cloud.config.server;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.config.environment.PropertySource;
import org.springframework.cloud.config.server.environment.JdbcEnvironmentProperties;
import org.springframework.cloud.config.server.environment.JdbcEnvironmentRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

/** 실제 JDBC 저장소와 schema.sql 로 우선순위 표(설계 문서 2절)가 그대로 나오는지 본다. */
class BundleEnvironmentRepositoryTests {

  private EmbeddedDatabase db;

  private JdbcTemplate jdbc;

  private BundleEnvironmentRepository repository;

  @BeforeEach
  void setUp() {
    db =
        new EmbeddedDatabaseBuilder()
            .setType(EmbeddedDatabaseType.H2)
            .generateUniqueName(true)
            .addScript("classpath:schema.sql")
            .build();
    jdbc = new JdbcTemplate(db);
    // same SQL as the jdbc profile in application.properties
    var properties = new JdbcEnvironmentProperties();
    properties.setSql(
        "SELECT property_key, property_value FROM config_property WHERE application=? AND profile=? AND label=?");
    properties.setSqlWithoutProfile(
        "SELECT property_key, property_value FROM config_property WHERE application=? AND profile IS NULL AND label=?");
    repository =
        new BundleEnvironmentRepository(
            new JdbcEnvironmentRepository(
                jdbc, properties, new JdbcEnvironmentRepository.PropertiesResultSetExtractor()),
            jdbc);

    for (var app : new String[] {"application", "bundle-a", "bundle-b", "my-app"}) {
      put(app, null, "from." + app);
      put(app, "k8sdev", "from." + app + ".k8sdev");
    }
    put("bundle-a", null, "shared");
    put("bundle-b", null, "shared");
  }

  @AfterEach
  void tearDown() {
    db.shutdown();
  }

  @Test
  void bundlesSitBetweenAppAndCommonConfigurationLaterBundleWinning() {
    bundle("my-app", "bundle-a", 1);
    bundle("my-app", "bundle-b", 2);

    var environment = repository.findOne("my-app", "k8sdev", "master");

    assertThat(environment.getName()).isEqualTo("my-app");
    assertThat(environment.getPropertySources())
        .extracting(PropertySource::getName)
        .containsExactly(
            "my-app-k8sdev",
            "bundle-b-k8sdev",
            "bundle-a-k8sdev",
            "application-k8sdev",
            "my-app",
            "bundle-b",
            "bundle-a",
            "application");
    assertThat(environment.getPropertySources().get(5).getSource().get("shared"))
        .isEqualTo("bundle-b");
  }

  @Test
  void appWithoutBundlesIsUnchanged() {
    var environment = repository.findOne("my-app", "k8sdev", "master");

    assertThat(environment.getPropertySources())
        .extracting(PropertySource::getName)
        .containsExactly("my-app-k8sdev", "application-k8sdev", "my-app", "application");
  }

  @Test
  void sourcesWithoutValuesComeBackEmptySoTheAppDropsOldValuesOnRefresh() {
    // my-app 의 profile 대상을 비운다: 앱이 받아 둔 my-app-k8sdev 를 빈 출처로 바꿔 쓰도록 이름은 그대로 와야 한다
    jdbc.update("DELETE FROM config_property WHERE application = 'my-app' AND profile = 'k8sdev'");
    jdbc.update(
        "DELETE FROM config_property WHERE application = 'application' AND profile IS NULL");

    var environment = repository.findOne("my-app", "k8sdev", "master");

    assertThat(environment.getPropertySources())
        .extracting(PropertySource::getName)
        .containsExactly("my-app-k8sdev", "application-k8sdev", "my-app", "application");
    assertThat(environment.getPropertySources().get(0).getSource()).isEmpty();
    assertThat(environment.getPropertySources().get(3).getSource()).isEmpty();
    assertThat(environment.getPropertySources().get(1).getSource()).isNotEmpty();
  }

  @Test
  void eachProfileGetsItsOwnSourcesLaterProfileFirst() {
    var environment = repository.findOne("my-app,other", "k8sdev,extra", "master");

    assertThat(environment.getPropertySources())
        .extracting(PropertySource::getName)
        .containsExactly(
            "other-extra",
            "my-app-extra",
            "application-extra",
            "other-k8sdev",
            "my-app-k8sdev",
            "application-k8sdev",
            "other",
            "my-app",
            "application");
  }

  private void put(String application, String profile, String key) {
    jdbc.update(
        "INSERT INTO config_property (application, profile, label, property_key, property_value) VALUES (?, ?, 'master', ?, ?)",
        application,
        profile,
        key,
        application);
  }

  private void bundle(String application, String bundle, int position) {
    jdbc.update(
        "INSERT INTO config_bundle (application, bundle, position) VALUES (?, ?, ?)",
        application,
        bundle,
        position);
  }
}
