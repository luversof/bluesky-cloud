package io.github.luversof.cloud.config.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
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
          var body =
              "[{\"name\":\"bluesky-boot.core.module-names\",\"type\":\"x\",\"description\":null,\"values\":[]}]"
                  .getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(200, body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
    runner.start();
    var uri = URI.create("http://127.0.0.1:" + runner.getAddress().getPort());
    var instance =
        new DefaultServiceInstance(
            "runner-1",
            "bluesky-boot-preview-service",
            uri.getHost(),
            uri.getPort(),
            false,
            Map.of("bluesky-boot-version", "9.9.9"));
    service =
        new PreviewService(
            editService,
            bundleService,
            discovery(List.of(instance)),
            JsonMapper.builder().build(),
            "bluesky-boot-preview-service");
  }

  @AfterEach
  void tearDown() {
    runner.stop(0);
    database.shutdown();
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

    var result = service.preview(APP_K8S, null);

    assertThat(requests).hasSize(2);
    assertThat(result.runner().version()).isEqualTo("9.9.9");
    assertThat(result.error()).isNull();
    assertThat(result.beans())
        .extracting(PreviewService.Bean::name, PreviewService.Bean::changed)
        .containsExactlyInAnyOrder(
            org.assertj.core.groups.Tuple.tuple("same", false),
            org.assertj.core.groups.Tuple.tuple("core", true));
  }

  @Test
  void noRunnerMeansNoResult() {
    var none =
        new PreviewService(
            editService,
            new BundleService(jdbc),
            discovery(List.of()),
            JsonMapper.builder().build(),
            "bluesky-boot-preview-service");

    assertThat(none.preview(APP_K8S, null)).isNull();
  }

  private void live(String application, String profile, String key, String value) {
    jdbc.sql(
            "INSERT INTO config_property (application, profile, label, property_key, property_value)"
                + " VALUES (?, ?, 'master', ?, ?)")
        .params(application, profile, key, value)
        .update();
  }

  private static DiscoveryClient discovery(List<ServiceInstance> instances) {
    return new DiscoveryClient() {
      @Override
      public String description() {
        return "test";
      }

      @Override
      public List<ServiceInstance> getInstances(String serviceId) {
        return instances;
      }

      @Override
      public List<String> getServices() {
        return List.of("bluesky-boot-preview-service");
      }
    };
  }
}
