package io.github.luversof.cloud.config.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

import io.github.luversof.cloud.config.admin.PropertyEntry.Change;

class ConfigEditServiceTests {

  private static final ConfigTarget PROJECT = new ConfigTarget("bluesky-project", null, null);

  private static final ConfigTarget PROJECT_K8S =
      new ConfigTarget("bluesky-project", "k8sdev", "master");

  private EmbeddedDatabase database;

  private JdbcClient jdbc;

  private ConfigEditService service;

  @BeforeEach
  void setUp() {
    database =
        new EmbeddedDatabaseBuilder()
            .generateUniqueName(true)
            .setType(EmbeddedDatabaseType.H2)
            .addScripts("properties-schema.sql", "schema.sql")
            .build();
    jdbc = JdbcClient.create(database);
    service = new ConfigEditService(jdbc);
    live(PROJECT, "a", "1");
    live(PROJECT, "b", "2");
    live(PROJECT_K8S, "a", "k8s");
  }

  @AfterEach
  void tearDown() {
    database.shutdown();
  }

  @Test
  void stageModulesReplacesOnlyModuleKeys() {
    service.stageText(
        PROJECT, "a=1\nbluesky-boot.core.module-names=x\nbluesky-boot.connection-info.url=u\n");

    service.stageModules(
        PROJECT,
        "bluesky-boot.core.module-names=x,y\n",
        key -> key.startsWith("bluesky-boot.core."));

    assertThat(service.text(PROJECT))
        .isEqualTo("a=1\nbluesky-boot.connection-info.url=u\nbluesky-boot.core.module-names=x,y\n");
    assertThatThrownBy(() ->
            service.stageModules(
                PROJECT,
                "bluesky-boot.connection-info.url=v\n",
                key -> key.startsWith("bluesky-boot.core.")))
        .hasMessageContaining("모듈 설정만");
  }

  @Test
  void textShowsLiveValuesAsLines() {
    assertThat(service.text(PROJECT)).isEqualTo("a=1\nb=2\n");
  }

  @Test
  void draftShowsAddChangeDeleteWithoutTouchingLive() {
    service.stageText(PROJECT, "a=10\nc=3\n");

    assertThat(service.text(PROJECT)).isEqualTo("a=10\nc=3\n");
    assertThat(service.entries(PROJECT))
        .extracting(
            PropertyEntry::key,
            PropertyEntry::liveValue,
            PropertyEntry::newValue,
            PropertyEntry::change)
        .containsExactly(
            tuple("a", "1", "10", Change.CHANGED),
            tuple("b", "2", null, Change.DELETED),
            tuple("c", null, "3", Change.ADDED));
    assertThat(liveValue(PROJECT, "a")).isEqualTo("1");
    assertThat(service.changes(PROJECT_K8S)).as("profile 이 다른 대상은 따로 논다").isEmpty();
  }

  @Test
  void stagingTheLiveValuesAgainDropsTheDraft() {
    service.stageText(PROJECT, "a=10\nc=3\n");
    service.stageText(PROJECT, "# comment\n\n b = 2\na=1\n");

    assertThat(service.changes(PROJECT)).isEmpty();
  }

  @Test
  void valueKeepsCipherAndBackslashesAndTrailingText() {
    service.stageText(PROJECT, "a={cipher}AQ+/==\nb=C:\\dir\\x = y\n");

    assertThat(service.changes(PROJECT))
        .extracting(PropertyEntry::key, PropertyEntry::newValue)
        .containsExactly(tuple("a", "{cipher}AQ+/=="), tuple("b", "C:\\dir\\x = y"));
  }

  @Test
  void unreadableTextKeepsTheDraft() {
    service.stageText(PROJECT, "a=10\nb=2\n");

    assertThatThrownBy(() -> service.stageText(PROJECT, "a=1\nno separator\n"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("2번째 줄");
    assertThatThrownBy(() -> service.stageText(PROJECT, "a=1\na=2\n")).hasMessageContaining("두 번");
    assertThatThrownBy(() -> service.stageText(PROJECT, "=1\n")).hasMessageContaining("키가 없습니다");
    assertThatThrownBy(() -> service.stageText(PROJECT, "a=" + "x".repeat(1025)))
        .hasMessageContaining("1024");
    assertThat(service.text(PROJECT)).isEqualTo("a=10\nb=2\n");
  }

  @Test
  void publishAppliesDraftAndRecordsHistory() {
    service.stageText(PROJECT, "a=10\nc=3\n");

    assertThat(service.publish(PROJECT, "tester")).isEqualTo(3);

    assertThat(liveValue(PROJECT, "a")).isEqualTo("10");
    assertThat(liveValue(PROJECT, "b")).isNull();
    assertThat(liveValue(PROJECT, "c")).isEqualTo("3");
    assertThat(liveValue(PROJECT_K8S, "a")).isEqualTo("k8s");
    assertThat(service.changes(PROJECT)).isEmpty();
    assertThat(service.history(PROJECT))
        .extracting(
            HistoryEntry::key,
            HistoryEntry::beforeValue,
            HistoryEntry::afterValue,
            HistoryEntry::publishedBy)
        .containsExactlyInAnyOrder(
            tuple("a", "1", "10", "tester"),
            tuple("b", "2", null, "tester"),
            tuple("c", null, "3", "tester"));
    assertThat(service.history(PROJECT_K8S)).isEmpty();
  }

  @Test
  void targetsCountLiveKeysAndDraftChanges() {
    service.stageText(new ConfigTarget("new-app", "dev", null), "x=1");
    service.stageText(PROJECT, "a=1\nb=2\nc=3");

    assertThat(service.targets())
        .extracting(
            summary -> summary.target().displayName(),
            TargetSummary::liveCount,
            TargetSummary::draftCount)
        .containsExactly(
            tuple("bluesky-project / (profile 없음) / master", 2, 1),
            tuple("bluesky-project / k8sdev / master", 1, 0),
            tuple("new-app / dev / master", 0, 1));
  }

  @Test
  void rejectsBlankApplication() {
    assertThatThrownBy(() -> new ConfigTarget(" ", null, null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private void live(ConfigTarget target, String key, String value) {
    jdbc.sql(
            "INSERT INTO config_property (application, profile, label, property_key, property_value)"
                + " VALUES (?, ?, ?, ?, ?)")
        .params(target.application(), target.profile(), target.label(), key, value)
        .update();
  }

  private String liveValue(ConfigTarget target, String key) {
    return jdbc.sql(
            "SELECT property_value FROM config_property WHERE application = ?"
                + " AND COALESCE(profile, '') = ? AND label = ? AND property_key = ?")
        .params(target.application(), target.profileKey(), target.label(), key)
        .query(String.class)
        .optional()
        .orElse(null);
  }
}
