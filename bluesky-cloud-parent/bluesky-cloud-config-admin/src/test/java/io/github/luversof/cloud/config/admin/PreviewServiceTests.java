package io.github.luversof.cloud.config.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.json.JsonMapper;

/** 합치는 순서는 실제 DB 로, Runner 는 진짜 HTTP 서버로 본다. */
class PreviewServiceTests {

  private static final ConfigTarget APP_K8S = new ConfigTarget("my-app", "k8sdev", null);

  private EmbeddedDatabase database;

  private JdbcClient jdbc;

  private ConfigEditService editService;

  private HttpServer runner;

  private final List<String> requests = new CopyOnWriteArrayList<>();

  private final AtomicInteger metadataReads = new AtomicInteger();

  private PreviewService service;

  @BeforeEach
  void setUp() throws Exception {
    database =
        new EmbeddedDatabaseBuilder()
            .generateUniqueName(true)
            .setType(EmbeddedDatabaseType.H2)
            .addScripts("properties-schema.sql", "schema.sql")
            .build();
    jdbc = JdbcClient.create(database);
    editService = new ConfigEditService(jdbc);
    var bundleService = new BundleService(jdbc);
    bundleService.define("bundle-a");
    bundleService.define("bundle-b");
    bundleService.save("my-app", "bundle-a\nbundle-b", null);
    for (var application : List.of("application", "bundle-a", "bundle-b", "my-app")) {
      live(application, null, "who", application);
      live(application, "k8sdev", "who.k8s", application);
    }
    live("bundle-a", null, "only.a", "a");

    runner = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    runner.createContext(
        "/preview",
        exchange -> {
          var request =
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
          requests.add(request);
          // the draft run differs from the live run only when the draft value is in the request
          var greeting = request.contains("\"draft-value\"") ? "draft" : "live";
          var body =
              ("{\"blueskyBootVersion\":\"9.9.9\",\"error\":null,\"environment\":{\"who\":\"x\"},"
                      + "\"blueskyProperties\":{\"same\":{\"a\":1},\"core\":{\"greeting\":\""
                      + greeting
                      + "\"}}}")
                  .getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(200, body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
    runner.createContext(
        "/metadata",
        exchange -> {
          metadataReads.incrementAndGet();
          var body =
              "[{\"name\":\"bluesky-boot.core.module-names\",\"type\":\"x\",\"description\":null,\"values\":[]}]"
                  .getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(200, body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
    // the version the runner was built with (preview.bluesky-boot-version)
    runner.createContext(
        "/actuator/env/preview.bluesky-boot-version",
        exchange -> {
          var body = "{\"property\":{\"value\":\"9.9.9\"}}".getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(200, body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
    runner.start();
    service =
        new PreviewService(
            editService,
            bundleService,
            () ->
                List.of(
                    RefreshServiceTests.pod(
                        "bluesky-boot-preview-9-9-9",
                        "runner-1",
                        "127.0.0.1",
                        runner.getAddress().getPort(),
                        true),
                    RefreshServiceTests.pod("other-app", "other-1", "127.0.0.1", 1, true)),
            JsonMapper.builder().build(),
            "bluesky-boot-preview",
            "");
  }

  @AfterEach
  void tearDown() {
    runner.stop(0);
    database.shutdown();
  }

  @Test
  void runnersRankByVersionNumberAndPutUnreadableLast() throws Exception {
    var newer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    var candidate = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    var versionPath = "/actuator/env/preview.bluesky-boot-version";
    json(newer, versionPath, "{\"property\":{\"value\":\"9.10.0\"}}");
    json(candidate, versionPath, "{\"property\":{\"value\":\"9.10.0-RC1\"}}");
    // a pod that is Running but whose app is not up yet: the version cannot be read
    var starting = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    newer.start();
    candidate.start();
    starting.start();
    try {
      var runners =
          new PreviewService(
                  editService,
                  new BundleService(jdbc),
                  () ->
                      List.of(
                          RefreshServiceTests.pod(
                              "bluesky-boot-preview-a",
                              "starting",
                              "127.0.0.1",
                              starting.getAddress().getPort(),
                              true),
                          RefreshServiceTests.pod(
                              "bluesky-boot-preview-b",
                              "old",
                              "127.0.0.1",
                              runner.getAddress().getPort(),
                              true),
                          RefreshServiceTests.pod(
                              "bluesky-boot-preview-d",
                              "candidate",
                              "127.0.0.1",
                              candidate.getAddress().getPort(),
                              true),
                          RefreshServiceTests.pod(
                              "bluesky-boot-preview-c",
                              "new",
                              "127.0.0.1",
                              newer.getAddress().getPort(),
                              true)),
                  JsonMapper.builder().build(),
                  "bluesky-boot-preview",
                  "")
              .runners();

      assertThat(runners)
          .as("9.10.0 > 9.10.0-RC1 > 9.9.9, 버전을 못 읽은 Runner 는 맨 뒤라 기본으로 고르지 않는다")
          .extracting(PreviewService.Runner::instanceId)
          .containsExactly("new", "candidate", "old", "starting");
    } finally {
      newer.stop(0);
      candidate.stop(0);
      starting.stop(0);
    }
  }

  @Test
  void modulePreviewLoadsOnlyTheSettingsBlueskyBootKnows() {
    live("bundle-a", null, "bluesky-boot.core.module-names", "board");
    live("my-app", "k8sdev", "bluesky-boot.core.module-names[0]", "blog");
    live("my-app", null, "bluesky-boot.connection-info.url", "other library");
    var controller = new ModuleController(service, null, editService);

    var loaded = controller.properties(APP_K8S, null);

    assertThat(loaded.error()).isNull();
    assertThat(loaded.text())
        .isEqualTo(
            "bluesky-boot.core.module-names=board\nbluesky-boot.core.module-names[0]=blog\n");
    assertThat(loaded.profiles()).isEqualTo("k8sdev");
  }

  /** 화면이 열리며 서비스마다 부르므로, 요청 하나가 Runner 를 여러 번 읽으면 서비스 수만큼 불어난다. */
  @Test
  void moduleServiceReadsRunnerMetadataOnce() {
    json(
        runner,
        "/actuator/env",
        """
        {"propertySources": [{"name": "app", "properties": {
          "bluesky-boot.core.module-names": {"value": "board"},
          "bluesky-boot.connection-info.url": {"value": "other library"}
        }}]}
        """);
    var pod =
        RefreshServiceTests.pod(
            "my-service", "my-1", "127.0.0.1", runner.getAddress().getPort(), true);
    var refreshService = new RefreshService(() -> List.of(pod), "", "http://127.0.0.1:1");

    var loaded =
        new ModuleController(service, refreshService, editService)
            .service("my-service", null, null);

    assertThat(loaded.error()).isNull();
    assertThat(loaded.text()).isEqualTo("bluesky-boot.core.module-names=board\n");
    assertThat(loaded.original()).isEqualTo(loaded.text());
    assertThat(metadataReads).hasValue(1);
  }

  /** Runner 가 모르는 갈래(connection-info)는 편집기에 없다. 담을 때 Runner 가 죽어 있어도 지운 줄로 보면 안 된다. */
  @Test
  void moduleStageRefusesWhenTheRunnerWentAwayAfterLoading() {
    live("my-app", "k8sdev", "bluesky-boot.core.module-names", "board");
    live("my-app", "k8sdev", "bluesky-boot.connection-info.url", "db");
    json(
        runner,
        "/actuator/env",
        """
        {"activeProfiles": ["k8sdev"], "propertySources": [
          {"name": "configserver:my-app-k8sdev", "properties": {
            "bluesky-boot.core.module-names": {"value": "board"},
            "bluesky-boot.connection-info.url": {"value": "db"}
          }},
          {"name": "app", "properties": {"spring.application.name": {"value": "my-app"}}}
        ]}
        """);
    var pod =
        RefreshServiceTests.pod(
            "my-service", "my-1", "127.0.0.1", runner.getAddress().getPort(), true);
    var refreshService = new RefreshService(() -> List.of(pod), "", "http://127.0.0.1:1");
    var controller = new ModuleController(service, refreshService, editService);
    var loaded = controller.service("my-service", null, null);
    assertThat(loaded.text()).isEqualTo("bluesky-boot.core.module-names=board\n");
    var text = "bluesky-boot.core.module-names=board,blog\n";

    var noRunner =
        new PreviewService(
            editService,
            new BundleService(jdbc),
            List::of,
            JsonMapper.builder().build(),
            "bluesky-boot-preview",
            "");
    var model = new org.springframework.ui.ExtendedModelMap();
    var response = new org.springframework.mock.web.MockHttpServletResponse();
    var view =
        new ModuleController(noRunner, refreshService, editService)
            .stage("my-service", text, loaded.opened(), null, null, model, response);
    assertThat(response.getStatus()).isEqualTo(400);
    assertThat(view).isEqualTo("modules");
    assertThat(model)
        .containsEntry("text", text)
        .containsEntry("opened", loaded.opened())
        .hasEntrySatisfying(
            "error", error -> assertThat(error).asString().contains("화면을 연 뒤 불러온 값이 바뀌어"));
    assertThat(editService.changes(APP_K8S)).isEmpty();

    assertThat(controller.stage("my-service", text, loaded.opened(), null, null, model, response))
        .isEqualTo("redirect:/modules/drafts?service=my-service");
    assertThat(editService.changes(APP_K8S))
        .extracting(PropertyEntry::key)
        .containsExactly("bluesky-boot.core.module-names");
  }

  @Test
  void mergesInConfigServerOrderWithTheDraftInTheTargetsPlace() {
    var merged = service.merged(APP_K8S, Map.of("who.k8s", "draft"));

    assertThat(merged)
        .containsEntry("who.k8s", "draft")
        .containsEntry("who", "my-app")
        .containsEntry("only.a", "a");
    assertThat(service.merged(new ConfigTarget("bundle-b-user", null, null), Map.of()))
        .as("Bundle 이 없는 앱은 application 만 받는다")
        .containsEntry("who", "application");
  }

  @Test
  void layersListOtherSourcesLowestFirstWithoutTheTarget() {
    assertThat(service.layers(APP_K8S))
        .extracting(layer -> layer.source().application() + "/" + layer.source().profileKey())
        .containsExactly(
            "application/",
            "bundle-a/",
            "bundle-b/",
            "my-app/",
            "application/k8sdev",
            "bundle-a/k8sdev",
            "bundle-b/k8sdev");
    assertThat(service.layers(new ConfigTarget("application", null, null))).isEmpty();
  }

  @Test
  void laterBundleWinsOverEarlier() {
    jdbc.sql("DELETE FROM config_property WHERE application = 'my-app'").update();

    assertThat(service.merged(APP_K8S, Map.of()))
        .containsEntry("who", "bundle-b")
        .containsEntry("who.k8s", "bundle-b");
  }

  @Test
  void comparesDraftWithLive() {
    editService.stageText(APP_K8S, "who.k8s=draft-value\n");

    var result =
        service.preview(
            APP_K8S, null, Map.of("bluesky-boot.from-jar", "jar", "who.k8s", "pod-stale"));

    assertThat(requests).hasSize(2);
    assertThat(requests)
        .as("앱 안 값은 두 계산 모두 바닥에 깔고, config server 가 주는 키는 Pod 값으로 깔지 않는다")
        .allMatch(request -> request.contains("\"bluesky-boot.from-jar\":\"jar\""))
        .noneMatch(request -> request.contains("pod-stale"));
    assertThat(service.runners())
        .as("라벨 app 이 bluesky-boot-preview 로 시작하는 Pod 만, 버전은 Runner 의 env 에서")
        .containsExactly(
            new PreviewService.Runner(
                "runner-1", "http://127.0.0.1:" + runner.getAddress().getPort(), "9.9.9"));
    assertThat(result.runner().version()).isEqualTo("9.9.9");
    assertThat(result.error()).isNull();
    assertThat(result.beans())
        .extracting(PreviewService.Bean::name, PreviewService.Bean::changed)
        .containsExactlyInAnyOrder(
            org.assertj.core.groups.Tuple.tuple("same", false),
            org.assertj.core.groups.Tuple.tuple("core", true));
    assertThat(result.beans())
        .filteredOn(PreviewService.Bean::changed)
        .singleElement()
        .extracting(bean ->
            bean.lines().stream()
                .filter(line -> !line.kind().equals(" "))
                .map(line -> line.kind() + line.text().strip())
                .toList())
        .isEqualTo(List.of("-\"greeting\" : \"live\"", "+\"greeting\" : \"draft\""));
  }

  @Test
  void linesMarkAddedAndRemoved() {
    assertThat(PreviewService.lines("a\nb\nc", "a\nx\nc\nd"))
        .extracting(line -> line.kind() + line.text())
        .containsExactly(" a", "-b", "+x", " c", "+d");
    assertThat(PreviewService.lines("{\n  \"a\" : 1\n}", "{\n  \"a\" : 1,\n  \"b\" : 2\n}"))
        .as("뒤에 항목이 붙어 끝 쉼표만 생긴 줄은 바뀐 줄이 아니다")
        .extracting(line -> line.kind() + line.text().strip())
        .containsExactly(" {", " \"a\" : 1,", "+\"b\" : 2", " }");
    assertThat(PreviewService.lines(null, "a"))
        .as("운영 값에 없던 빈은 모든 줄이 새 줄")
        .extracting(PreviewService.Line::kind)
        .containsExactly("+");
  }

  @Test
  void noRunnerMeansNoResult() {
    var none =
        new PreviewService(
            editService,
            new BundleService(jdbc),
            List::of,
            JsonMapper.builder().build(),
            "bluesky-boot-preview",
            "");

    assertThat(none.preview(APP_K8S, null, Map.of())).isNull();
  }

  private static void json(HttpServer server, String path, String json) {
    server.createContext(
        path,
        exchange -> {
          var body = json.getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(200, body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
  }

  private void live(String application, String profile, String key, String value) {
    jdbc.sql(
            "INSERT INTO config_property (application, profile, label, property_key, property_value)"
                + " VALUES (?, ?, 'master', ?, ?)")
        .params(application, profile, key, value)
        .update();
  }
}
