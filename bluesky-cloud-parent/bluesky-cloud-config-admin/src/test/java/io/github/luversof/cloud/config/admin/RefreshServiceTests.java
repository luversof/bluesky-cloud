package io.github.luversof.cloud.config.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;

import com.sun.net.httpserver.HttpServer;

import io.github.luversof.cloud.config.admin.RefreshService.Mode;

/** 진짜 HTTP 서버 하나를 앱 인스턴스로 띄워 보낸 요청과 결과를 본다. */
class RefreshServiceTests {

  private HttpServer app;

  private final List<String> received = new CopyOnWriteArrayList<>();

  private RefreshService service;

  @BeforeEach
  void setUp() throws Exception {
    app = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    app.createContext(
        "/actuator",
        exchange -> {
          received.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath());
          // env: the first source wins; values change once a refresh has been posted
          var refreshed = received.stream().anyMatch(line -> line.startsWith("POST"));
          var path = exchange.getRequestURI().getPath();
          var json =
              path.equals("/actuator")
                  ? "{\"_links\":{\"self\":{},\"env\":{},\"refresh\":{}}}"
                  : path.endsWith("/env")
                      ? "{\"propertySources\":[{\"name\":\"top\",\"properties\":{\"a.key\":{\"value\":\""
                          + (refreshed ? "new" : "old")
                          + "\"},\"db.password\":{\"value\":\""
                          + (refreshed ? "p2" : "p1")
                          + "\"}}},{\"name\":\"configserver:board\",\"properties\":{\"a.key\":{\"value\":\"cfg-a\"},\"c.key\":{\"value\":\"old-c\"},\"d.key\":{\"value\":\"same\"}}}"
                          + ",{\"name\":\"low\",\"properties\":{\"a.key\":{\"value\":\"lost\"},\"b.key\":{\"value\":1},\"spring.application.name\":{\"value\":\"board\"}}}]}"
                      : path.endsWith("/health")
                          ? "{\"status\":\"UP\"}"
                          : path.endsWith("/info")
                              ? "{\"build\":{\"version\":\"1.0\",\"buildNumber\":\"7\",\"time\":\"2026-01-01T00:00:00Z\"},\"kubernetes\":{\"podName\":\"board-abc\",\"nodeName\":\"node-1\"}}"
                              : path.endsWith("/metrics/process.uptime")
                                  ? "{\"measurements\":[{\"statistic\":\"VALUE\",\"value\":93784.5}]}"
                                  : "[\"b.key\",\"a.key\",\"db.password\"]";
          var body = json.getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(200, body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
    // config server: what a refresh would read now
    app.createContext(
        "/board/default",
        exchange -> {
          received.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath());
          var body =
              "{\"propertySources\":[{\"name\":\"board\",\"source\":{\"a.key\":\"cfg-a2\",\"c.key\":\"new-c\",\"d.key\":\"same\",\"e.key\":\"added\"}}]}"
                  .getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(200, body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
    app.start();
    var up = "http://127.0.0.1:" + app.getAddress().getPort();
    service =
        new RefreshService(
            discovery(
                Map.of(
                    "board-service",
                    List.of(instance("board-service", "board-1", up)),
                    "gate-service",
                    List.of(
                        instance("gate-service", "gate-1", up + "/"),
                        // nothing listens on port 1
                        instance("gate-service", "gate-2", "http://127.0.0.1:1")))),
            "",
            up);
  }

  @AfterEach
  void tearDown() {
    app.stop(0);
  }

  @Test
  void listsInstancesSortedWithoutTrailingSlash() {
    assertThat(service.instances())
        .extracting(RefreshService.Instance::key)
        .containsExactly("board-service/board-1", "gate-service/gate-1", "gate-service/gate-2");
    assertThat(service.instances().get(1).uri()).doesNotEndWith("/");
  }

  @Test
  void rawIsTheOriginalResponseWithSecretsMasked() {
    assertThat(
            service.raw("board-service/board-1", RefreshService.Raw.ENV).orElseThrow().toString())
        .contains("cfg-a", "lost", "db.password=******")
        .doesNotContain("p1");
    assertThat(
            service
                .raw("board-service/board-1", RefreshService.Raw.CONFIG_SERVER)
                .orElseThrow()
                .toString())
        .contains("cfg-a2", "added");
    assertThat(service.raw("board-service/gone", RefreshService.Raw.ENV)).isEmpty();
  }

  @Test
  void instanceHostReplacesTheDiscoveredHostAndKeepsThePort() {
    var local =
        new RefreshService(
            discovery(
                Map.of("board", List.of(instance("board", "board-1", "http://10.42.0.9:30133")))),
            "localhost",
            "http://127.0.0.1:1");
    assertThat(local.instances().get(0).uri()).isEqualTo("http://localhost:30133");
  }

  @Test
  void actuatorFollowsManagementPortAndPathMetadata() {
    var local =
        new RefreshService(
            discovery(
                Map.of(
                    "board",
                    List.of(
                        instance("board", "board-1", "http://10.42.0.9:30133"),
                        instance(
                            "board",
                            "board-2",
                            "http://10.42.0.9:30133",
                            Map.of(
                                "management.port", "9001", "management.context-path", "/manage/")),
                        instance(
                            "board",
                            "board-3",
                            "http://10.42.0.9:30133",
                            Map.of("management.port", "30133"))))),
            "localhost",
            "http://127.0.0.1:1");
    assertThat(local.instances())
        .extracting(RefreshService.Instance::actuator)
        .containsExactly(
            "http://localhost:30133/actuator",
            "http://localhost:9001/manage",
            "http://localhost:30133/actuator");
  }

  @Test
  void readsEnvFromTheManagementPortWhenTheAppPortHasNoActuator() {
    var appPort = "http://127.0.0.1:1"; // nothing listens on port 1
    var split =
        new RefreshService(
            discovery(
                Map.of(
                    "board",
                    List.of(
                        instance(
                            "board",
                            "board-1",
                            appPort,
                            Map.of(
                                "management.port", String.valueOf(app.getAddress().getPort())))))),
            "",
            "http://127.0.0.1:" + app.getAddress().getPort());
    var snapshots = split.read(Set.of("board/board-1"));
    assertThat(snapshots.get(0).ok()).as(snapshots.get(0).error()).isTrue();
    assertThat(received).contains("GET /actuator/env");
  }

  @Test
  void findsEurekaInstancesByVipWhenAppnameHasServiceSuffix() {
    // Eureka: getServices() gives the appname, getInstances() only answers to the VIP
    var eureka =
        discovery(
            Map.of("board", List.of(instance("board-service", "board-1", "http://127.0.0.1:1"))));
    var listed =
        new DiscoveryClient() {
          @Override
          public String description() {
            return "eureka-like";
          }

          @Override
          public List<ServiceInstance> getInstances(String serviceId) {
            return eureka.getInstances(serviceId);
          }

          @Override
          public List<String> getServices() {
            return List.of("board-service");
          }
        };
    assertThat(new RefreshService(listed, "", "http://127.0.0.1:1").instances())
        .extracting(RefreshService.Instance::key)
        .containsExactly("board-service/board-1");
  }

  @Test
  void sendsToChosenInstancesAndReportsEachResult() {
    var results =
        service.send(
            Set.of("board-service/board-1", "gate-service/gate-2", "evil/http://attacker"),
            Mode.BLUESKY);

    assertThat(received)
        .containsExactly("GET /actuator/env", "POST /actuator/blueskyRefresh", "GET /actuator/env");
    assertThat(results).hasSize(2);
    assertThat(results.get(0).ok()).isTrue();
    assertThat(results.get(0).changedKeys()).containsExactly("a.key", "b.key", "db.password");
    assertThat(results.get(0).changes())
        .containsExactly(
            new RefreshService.Change("a.key", "old", "new", false, true),
            new RefreshService.Change("b.key", "1", "1", false, false),
            new RefreshService.Change("db.password", null, null, true, true));

    assertThat(results.get(1).ok()).as("연결이 안 되는 인스턴스는 실패로 남고 나머지를 막지 않는다").isFalse();
  }

  @Test
  void statusesReadHealthBuildUptimeAndPod() {
    var statuses = service.statuses(Set.of("board-service/board-1", "gate-service/gate-2"));

    var board = statuses.get("board-service/board-1");
    assertThat(board.health()).isEqualTo("UP");
    assertThat(board.build()).isEqualTo("1.0 #7");
    assertThat(board.uptime()).as("93784초 = 1일 2시간 3분").isEqualTo("1일 2시간");
    assertThat(board.podName()).isEqualTo("board-abc");
    assertThat(board.node()).isEqualTo("node-1");
    assertThat(board.error()).isNull();
    assertThat(statuses.get("gate-service/gate-2").error())
        .as("연결이 안 되는 인스턴스는 셋 다 못 읽어 error 로 남고 나머지를 막지 않는다")
        .isNotNull();
    assertThat(received).as("refresh 를 보내지 않는다").noneMatch(line -> line.startsWith("POST"));
  }

  @Test
  void summariesGroupInstancesByServiceWithStatusBuildAndPending() {
    var summaries = service.summaries();

    assertThat(summaries)
        .extracting(RefreshService.ServiceSummary::serviceId)
        .containsExactly("board-service", "gate-service");
    var board = summaries.get(0);
    assertThat(board.keys()).containsExactly("board-service/board-1");
    assertThat(board.notUp()).isZero();
    assertThat(board.builds()).containsExactly("1.0 #7");
    assertThat(board.youngest()).isEqualTo("1일 2시간");
    assertThat(board.pending()).as("config server 와 다른 값이 있다").isEqualTo(1);
    var gate = summaries.get(1);
    assertThat(gate.keys()).hasSize(2);
    assertThat(gate.notUp()).as("연결이 안 되는 gate-2 는 UP 이 아니다").isEqualTo(1);
    assertThat(gate.unknown()).as("gate-2 는 설정도 읽지 못했다").isEqualTo(1);
    assertThat(received).noneMatch(line -> line.startsWith("POST"));
  }

  @Test
  void uptimeIsShownInTheLargestTwoUnits() {
    assertThat(status(45.9).uptime()).isEqualTo("45초");
    assertThat(status(125.0).uptime()).isEqualTo("2분");
    assertThat(status(7500.0).uptime()).isEqualTo("2시간 5분");
    assertThat(status(null).uptime()).isNull();
  }

  private static RefreshService.Status status(Double uptime) {
    return new RefreshService.Status("k", null, null, null, null, uptime, null, null, null);
  }

  @Test
  void readOnlyReadsEnvAndShowsWinningValueWithItsSource() {
    var snapshots = service.read(Set.of("board-service/board-1", "gate-service/gate-2"));

    assertThat(received)
        .as("refresh 를 보내지 않고 config server 만 읽는다")
        .containsExactly("GET /actuator/env", "GET /board/default");
    assertThat(snapshots.get(0).properties())
        .as("출처는 앱에서 앞서는 순, 같은 출처 안에서는 키 이름 순")
        .containsExactly(
            new RefreshService.Property("a.key", "old", "top", false),
            new RefreshService.Property("db.password", null, "top", true),
            new RefreshService.Property("c.key", "old-c", "configserver:board", false),
            new RefreshService.Property("d.key", "same", "configserver:board", false),
            new RefreshService.Property("b.key", "1", "low", false),
            new RefreshService.Property("spring.application.name", "board", "low", false));
    assertThat(snapshots.get(0).bySource().keySet())
        .containsExactly("top", "configserver:board", "low");
    assertThat(snapshots.get(0).sources())
        .as("출처마다 가려진 키와 대신 쓰는 출처")
        .extracting(RefreshService.SourceGroup::name, group -> group.shadowed())
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("top", List.of()),
            org.assertj.core.groups.Tuple.tuple(
                "configserver:board",
                List.of(
                    new RefreshService.Shadowed(
                        "a.key", "cfg-a", "configserver:board", "top", false))),
            org.assertj.core.groups.Tuple.tuple(
                "low", List.of(new RefreshService.Shadowed("a.key", "lost", "low", "top", false))));
    assertThat(snapshots.get(0).pending())
        .as("앱이 받아 둔 config server 값과 지금 config server 값의 차이, 앞선 출처가 이기는 키는 그 출처")
        .containsExactly(
            new RefreshService.Pending("a.key", "cfg-a", "cfg-a2", false, "top"),
            new RefreshService.Pending("c.key", "old-c", "new-c", false, null),
            new RefreshService.Pending("e.key", null, "added", false, null));
    assertThat(snapshots.get(1).ok()).isFalse();
  }

  @Test
  void appsWithoutConfigServerHaveNothingPending() {
    // both carry spring.cloud.config.uri; only the second one imports the config server
    env("/plain/actuator/env", "https://example.com/common.yml");
    env("/imports/actuator/env", "optional:configserver:");
    var up = "http://127.0.0.1:" + app.getAddress().getPort();
    var snapshots =
        new RefreshService(
                discovery(
                    Map.of(
                        "board-service",
                        List.of(
                            instance(
                                "board-service",
                                "1",
                                up,
                                Map.of("management.context-path", "/plain/actuator")),
                            instance(
                                "board-service",
                                "2",
                                up,
                                Map.of("management.context-path", "/imports/actuator"))))),
                "",
                up)
            .read(Set.of("board-service/1", "board-service/2"));

    assertThat(snapshots.get(0).configServer()).isNull();
    assertThat(snapshots.get(0).pending()).isEmpty();
    assertThat(snapshots.get(0).pendingError()).isNull();
    assertThat(snapshots.get(1).configServer()).endsWith("/board/default");
    assertThat(snapshots.get(1).request().application()).isEqualTo("board");
    assertThat(snapshots.get(1).request().profile()).isEqualTo("default");
    assertThat(snapshots.get(1).request().label()).isNull();
    assertThat(snapshots.get(1).pending()).as("앱이 아직 config server 값을 못 받았어도 비교한다").hasSize(4);
  }

  private void env(String path, String configImport) {
    app.createContext(
        path,
        exchange -> {
          var body =
              ("{\"propertySources\":[{\"name\":\"app\",\"properties\":{\"spring.application.name\":{\"value\":\"board\"},\"spring.config.import\":{\"value\":\""
                      + configImport
                      + "\"},\"spring.cloud.config.uri\":{\"value\":\"http://127.0.0.1:"
                      + app.getAddress().getPort()
                      + "\"}}}]}")
                  .getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(200, body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
  }

  @Test
  void endpointsComeFromTheActuatorIndexLinks() {
    var found = service.endpoints(Set.of("board-service/board-1", "gate-service/gate-2"));

    assertThat(received).containsExactly("GET /actuator");
    assertThat(found.get(0).names()).containsExactly("env", "refresh", "self");
    assertThat(found.get(1).error()).as("닿지 않는 인스턴스").isNotNull();
  }

  @Test
  void refreshModeCallsRefreshEndpoint() {
    service.send(Set.of("gate-service/gate-1"), Mode.REFRESH);

    assertThat(received).contains("POST /actuator/refresh");
  }

  private static ServiceInstance instance(String serviceId, String instanceId, String uri) {
    return instance(serviceId, instanceId, uri, Map.of());
  }

  private static ServiceInstance instance(
      String serviceId, String instanceId, String uri, Map<String, String> metadata) {
    var parsed = URI.create(uri);
    var instance =
        new DefaultServiceInstance(
            instanceId, serviceId, parsed.getHost(), parsed.getPort(), false, metadata);
    instance.setUri(parsed);
    return instance;
  }

  private static DiscoveryClient discovery(Map<String, List<ServiceInstance>> services) {
    return new DiscoveryClient() {
      @Override
      public String description() {
        return "test";
      }

      @Override
      public List<ServiceInstance> getInstances(String serviceId) {
        return services.getOrDefault(serviceId, List.of());
      }

      @Override
      public List<String> getServices() {
        return List.copyOf(services.keySet());
      }
    };
  }
}
