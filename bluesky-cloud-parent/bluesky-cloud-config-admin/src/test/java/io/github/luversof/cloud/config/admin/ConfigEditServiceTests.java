package io.github.luversof.cloud.config.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
  void stageOverridesKeepsOnlyLinesThatDifferFromWhatTheServiceUses() {
    // 대상에는 모듈 아닌 키 하나와 module-names 만, 나머지 모듈 값은 앱 jar 에서 온다(live)
    service.stageText(PROJECT, "other=1\nbluesky-boot.core.module-names=x\n");
    var live =
        java.util.Map.of(
            "bluesky-boot.core.module-names", "x",
            "bluesky-boot.web.domain.modules.x.web", "https://a.example.com",
            "bluesky-boot.locale.default-locale", "en");
    java.util.function.Predicate<String> isModule = key -> key.startsWith("bluesky-boot.");

    service.stageOverrides(
        PROJECT,
        "bluesky-boot.core.module-names=x,y\n"
            + "bluesky-boot.web.domain.modules.x.web=https://a.example.com\n"
            + "bluesky-boot.locale.default-locale=ko\n",
        live,
        isModule);

    // 바꾼 줄(locale) · 이미 대상에 있던 줄(module-names)만 들어가고, live 와 같은 줄(web)은 넣지 않는다
    assertThat(service.text(PROJECT))
        .isEqualTo(
            "bluesky-boot.core.module-names=x,y\nbluesky-boot.locale.default-locale=ko\nother=1\n");

    // 대상에 있던 줄을 지우면 대상에서 빠져 원래 출처의 값으로 돌아간다
    service.stageOverrides(
        PROJECT,
        "bluesky-boot.web.domain.modules.x.web=https://a.example.com\n"
            + "bluesky-boot.locale.default-locale=ko\n"
            + "bluesky-boot.core.module-names=x\n",
        // 다시 불러온 값에는 앞에서 담은 초안이 얹혀 있다
        java.util.Map.of(
            "bluesky-boot.core.module-names", "x,y",
            "bluesky-boot.web.domain.modules.x.web", "https://a.example.com",
            "bluesky-boot.locale.default-locale", "ko"),
        isModule);
    assertThat(service.text(PROJECT))
        .isEqualTo(
            "bluesky-boot.core.module-names=x\nbluesky-boot.locale.default-locale=ko\nother=1\n");

    // jar 에서만 오는 값은 지울 수 없다 · 모듈 아닌 키는 쓸 수 없다
    assertThatThrownBy(() ->
            service.stageOverrides(PROJECT, "bluesky-boot.core.module-names=x\n", live, isModule))
        .hasMessageContaining("지울 수 없습니다");
    assertThatThrownBy(() ->
            service.stageOverrides(
                PROJECT,
                "datasource.url=u\nbluesky-boot.web.domain.modules.x.web=https://a.example.com\n"
                    + "bluesky-boot.locale.default-locale=ko\n",
                live,
                isModule))
        .hasMessageContaining("모듈 설정만");
  }

  /** 서비스가 쓰는 값이 대상에 적힌 글과 다를 때: 앞선 출처가 이긴 값, 푼 암호값, 치환된 자리표시자. */
  @ParameterizedTest
  @CsvSource({"mine,from-env", "{text}0a1b,plain", "${HOST}/x,resolved/x"})
  void stageOverridesLeavesUntouchedLinesAsStored(String stored, String used) {
    service.stageText(PROJECT, "bluesky-boot.a.key=" + stored + "\n");
    service.publish(PROJECT, "tester");

    service.stageOverrides(
        PROJECT,
        "bluesky-boot.a.key=" + used + "\nbluesky-boot.b.key=2\n",
        java.util.Map.of("bluesky-boot.a.key", used, "bluesky-boot.b.key", "1"),
        key -> true);

    assertThat(service.changes(PROJECT))
        .extracting(PropertyEntry::key)
        .containsExactly("bluesky-boot.b.key");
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
    assertThat(service.history(PROJECT, 100))
        .extracting(
            HistoryEntry::key,
            HistoryEntry::beforeValue,
            HistoryEntry::afterValue,
            HistoryEntry::publishedBy)
        .containsExactlyInAnyOrder(
            tuple("a", "1", "10", "tester"),
            tuple("b", "2", null, "tester"),
            tuple("c", null, "3", "tester"));
    assertThat(service.history(PROJECT_K8S, 100)).isEmpty();
  }

  @Test
  void historyCountsPublishesNotKeyRows() {
    service.stageText(PROJECT, "a=10\nb=20\nc=30\n");
    service.publish(PROJECT, "first");
    service.stageText(PROJECT, "a=11\nb=20\nc=30\n");
    service.publish(PROJECT, "second");
    service.stageText(PROJECT, "a=12\nb=21\nc=30\n");
    service.publish(PROJECT, "third");

    // 반영 2번 = 줄 3개(셋째 2줄 + 둘째 1줄). 첫 반영의 3줄은 줄 수로 세면 들어왔을 자리지만 빠진다
    assertThat(service.history(PROJECT, 2))
        .extracting(HistoryEntry::key, HistoryEntry::publishedBy)
        .containsExactlyInAnyOrder(tuple("a", "third"), tuple("b", "third"), tuple("a", "second"));
    assertThat(service.recentHistory(1))
        .extracting(HistoryEntry::publishedBy)
        .containsOnly("third")
        .hasSize(2);
    var third = service.history(PROJECT, 1);
    assertThat(third.get(1).samePublish(third.get(0))).isTrue();
    assertThat(service.history(PROJECT, 2).get(2).samePublish(third.get(1))).isFalse();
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
