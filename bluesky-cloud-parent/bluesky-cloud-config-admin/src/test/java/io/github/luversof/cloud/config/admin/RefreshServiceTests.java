package io.github.luversof.cloud.config.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

import io.fabric8.kubernetes.api.model.Pod;
import io.fabric8.kubernetes.api.model.PodBuilder;
import io.github.luversof.cloud.config.admin.RefreshService.Mode;

/** 진짜 HTTP 서버 하나를 앱 인스턴스로 띄워 보낸 요청과 결과를 본다. */
class RefreshServiceTests {

  private HttpServer app;

  /** 테스트가 따로 띄운 앱(끝나면 내린다). */
  private final List<HttpServer> others = new ArrayList<>();

  private final List<String> received = new CopyOnWriteArrayList<>();

  private RefreshService service;

  /** 켜면 앱이 암호문을 푼 출처를 맨 앞에 내준다. */
  private volatile boolean decrypts;

  private String decrypted(boolean refreshed) {
    return decrypts
        ? "{\"name\":\"blueskyDecrypted\",\"properties\":{\"db.url\":{\"value\":\"plain-"
            + (refreshed ? "new" : "old")
            + "\"}}},"
        : "";
  }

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
                      ? "{\"propertySources\":["
                          + decrypted(refreshed)
                          + "{\"name\":\"top\",\"properties\":{\"a.key\":{\"value\":\""
                          + (refreshed ? "new" : "old")
                          + "\"},\"db.password\":{\"value\":\""
                          + (refreshed ? "p2" : "p1")
                          + "\"}}},{\"name\":\"configserver:board\",\"properties\":{\"a.key\":{\"value\":\"cfg-a\"},\"c.key\":{\"value\":\"old-c\"},\"d.key\":{\"value\":\"same\"}}}"
                          + ",{\"name\":\"low\",\"properties\":{\"a.key\":{\"value\":\"lost\"},\"b.key\":{\"value\":1},\"spring.application.name\":{\"value\":\"board\"}}}]}"
                      : path.endsWith("/health")
                          ? "{\"status\":\"UP\"}"
                          : path.endsWith("/info")
                              ? "{\"build\":{\"version\":\"1.0\",\"buildNumber\":\"7\",\"time\":\"2026-01-01T00:00:00Z\"}}"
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
    var port = app.getAddress().getPort();
    service =
        new RefreshService(
            () ->
                List.of(
                    pod(
                        "gate-service",
                        "gate-2",
                        "127.0.0.1",
                        1,
                        false), // nothing listens on port 1
                    pod("board-service", "board-1", "127.0.0.1", port, true),
                    pod("gate-service", "gate-1", "127.0.0.1", port, true)),
            "",
            up);
  }

  /** k8s API 가 돌려주는 앱 Pod(라벨 app, 이름이 http 인 포트, Ready condition). */
  static Pod pod(String app, String name, String ip, int port, boolean ready) {
    return new PodBuilder()
        .withNewMetadata()
        .withName(name)
        .addToLabels("app", app)
        .endMetadata()
        .withNewSpec()
        .withNodeName("node-1")
        .addNewContainer()
        .addNewPort()
        .withName("http")
        .withContainerPort(port)
        .endPort()
        .endContainer()
        .endSpec()
        .withNewStatus()
        .withPhase("Running")
        .withPodIP(ip)
        .addNewCondition()
        .withType("Ready")
        .withStatus(ready ? "True" : "False")
        .endCondition()
        .endStatus()
        .build();
  }

  @AfterEach
  void tearDown() {
    app.stop(0);
    others.forEach(server -> server.stop(0));
  }

  @Test
  void suggestsBlueskyRefreshOnlyWhenEveryChangingKeyIsABlueskyBootKey() {
    assertThat(Mode.suggest(null)).as("조회 전").isEqualTo(Mode.BLUESKY);
    assertThat(Mode.suggest(List.of(changes()))).as("바뀔 값 없음").isEqualTo(Mode.BLUESKY);
    assertThat(
            Mode.suggest(
                List.of(
                    changes(pending("bluesky-boot.core.module-names", null)),
                    changes(pending("bluesky-boot.web.cookie.name", null)))))
        .isEqualTo(Mode.BLUESKY);
    assertThat(
            Mode.suggest(
                List.of(
                    changes(pending("bluesky-boot.core.module-names", null)),
                    changes(pending("spring.datasource.url", null)))))
        .as("인스턴스 하나라도 모듈 밖 키가 바뀌면")
        .isEqualTo(Mode.REFRESH);
    assertThat(
            Mode.suggest(
                List.of(
                    changes(
                        pending("bluesky-boot.core.module-names", null),
                        pending("server.port", "systemEnvironment")))))
        .as("앞선 출처가 이기는 키는 refresh 해도 안 바뀌어 셈하지 않는다")
        .isEqualTo(Mode.BLUESKY);
  }

  private static RefreshService.Pending pending(String key, String overriddenBy) {
    return new RefreshService.Pending(key, "before", "after", false, overriddenBy);
  }

  private static RefreshService.Snapshot changes(RefreshService.Pending... pending) {
    return new RefreshService.Snapshot(
        null, List.of(), List.of(), List.of(), null, List.of(pending), null, null);
  }

  @Test
  void listsPodsByAppLabelWithIpAndHttpPort() {
    var instances = service.instances();
    assertThat(instances)
        .extracting(RefreshService.Instance::key)
        .containsExactly("board-service/board-1", "gate-service/gate-1", "gate-service/gate-2");
    var board = instances.get(0);
    assertThat(board.uri()).isEqualTo("http://127.0.0.1:" + app.getAddress().getPort());
    assertThat(board.actuator()).isEqualTo(board.uri() + "/actuator");
    assertThat(board.ready()).isTrue();
    assertThat(board.node()).isEqualTo("node-1");
    assertThat(instances.get(2).ready()).isFalse();
  }

  /** 암호문을 푼 값은 키 이름이 평범해도 설정 조회 · 원본 · refresh 전후 어디에도 나오지 않는다. */
  @Test
  void decryptedValuesAreHiddenEverywhere() {
    decrypts = true;
    var key = java.util.Set.of("board-service/board-1");
    assertThat(service.read(key).toString()).contains("db.url").doesNotContain("plain-");
    assertThat(
            service.raw("board-service/board-1", RefreshService.Raw.ENV).orElseThrow().toString())
        .contains("db.url=******", "cfg-a")
        .doesNotContain("plain-");
    assertThat(service.send(key, RefreshService.Mode.REFRESH).get(0).changes())
        .contains(new RefreshService.Change("db.url", null, null, true, true));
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
  void instanceHostReplacesThePodIpAndKeepsThePort() {
    var local =
        new RefreshService(
            () -> List.of(pod("board", "board-1", "10.42.0.9", 30133, true)),
            "localhost",
            "http://127.0.0.1:1");
    assertThat(local.instances().get(0).uri()).isEqualTo("http://localhost:30133");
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
  void statusesReadHealthBuildAndUptime() {
    var statuses = service.statuses(Set.of("board-service/board-1", "gate-service/gate-2"));

    var board = statuses.get("board-service/board-1");
    assertThat(board.health()).isEqualTo("UP");
    assertThat(board.build()).isEqualTo("1.0 #7");
    assertThat(board.uptime()).as("93784초 = 1일 2시간 3분").isEqualTo("1일 2시간");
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
    return new RefreshService.Status("k", null, null, null, null, uptime, null);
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
  void appsWithoutConfigServerHaveNothingPending() throws IOException {
    // both carry spring.cloud.config.uri; only the second one imports the config server
    var plain = appWithEnv("https://example.com/common.yml");
    var imports = appWithEnv("optional:configserver:");
    var up = "http://127.0.0.1:" + app.getAddress().getPort();
    var snapshots =
        new RefreshService(
                () ->
                    List.of(
                        pod("board-service", "1", "127.0.0.1", plain.getAddress().getPort(), true),
                        pod(
                            "board-service",
                            "2",
                            "127.0.0.1",
                            imports.getAddress().getPort(),
                            true)),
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

  @Test
  void podPropertiesSavesToAnApplicationTheServiceReads() throws IOException {
    var board = appWithEnv("board", "bluesky-project,board", "\"k8sdev\"");
    var gate = appWithEnv("gate", "bluesky-project", "\"k8sdev\"");
    var user = appWithEnv("user", "bluesky-project,user", "\"k8sdev\",\"extra\"");
    var services =
        new RefreshService(
            () ->
                List.of(
                    pod("board-service", "1", "127.0.0.1", board.getAddress().getPort(), true),
                    pod("gate-service", "1", "127.0.0.1", gate.getAddress().getPort(), true),
                    pod("user-service", "1", "127.0.0.1", user.getAddress().getPort(), true)),
            "",
            "http://127.0.0.1:" + app.getAddress().getPort());

    var boardEnv = services.environment("board-service");
    assertThat(boardEnv.own())
        .as("앱 이름 / 켠 profile 하나 / 기본 label")
        .isEqualTo(new ConfigTarget("board", "k8sdev", "master"));
    assertThat(boardEnv.readsOwn()).isTrue();
    assertThat(boardEnv.request().appUrl())
        .as("앱 설정에 spring.cloud.config.uri 가 없으면 앱이 묻는 주소는 모른다")
        .isNull();
    var request =
        new RefreshService.ConfigRequest(
            "http://localhost:30101", "http://config-server:8080", "a,b", "k8sdev", null);
    assertThat(request.appUrl())
        .as("Pod 모듈 편집은 앱이 묻는 주소(앱의 uri)를 보인다")
        .isEqualTo("http://config-server:8080/a,b/k8sdev");
    assertThat(request.url())
        .as("Config Admin 이 대신 묻는 주소(localdev 는 host 를 바꾼다)")
        .isEqualTo("http://localhost:30101/a,b/k8sdev");
    assertThat(boardEnv.request().url())
        .as("Config Admin 이 대신 묻는 주소")
        .isEqualTo(
            "http://127.0.0.1:" + app.getAddress().getPort() + "/bluesky-project,board/k8sdev");
    assertThat(boardEnv.configSources())
        .as("config server 에서 받아 둔 출처(configserver: 뒤)")
        .containsExactly("bluesky-project");
    assertThat(ModuleController.Request.of(boardEnv).raw())
        .as("k8s 안 주소 대신 Config Admin 이 대신 읽는 원본 응답 주소")
        .isEqualTo(
            "/refresh/raw?instance="
                + boardEnv.instance().replace("/", "%2F")
                + "&source=CONFIG_SERVER");
    assertThat(ModuleController.all(boardEnv))
        .as("Pod 모듈 편집 전체 설정: 이긴 출처마다 # 줄 아래 키 이름 순, 출처는 우선순위 순")
        .isEqualTo(
            "# configserver:bluesky-project\na=1\n\n# app\nspring.application.name=board\n"
                + "spring.cloud.config.name=bluesky-project,board\n");
    assertThat(
            ModuleController.all(
                new RefreshService.ServiceEnvironment(
                    java.util.Map.of(),
                    List.of(),
                    null,
                    false,
                    null,
                    List.of("blueskyDecrypted-systemEnvironment", "blueskyDecrypted", "app"),
                    List.of(
                        new RefreshService.Property(
                                "APP_URL",
                                "plain-after-decrypt",
                                "blueskyDecrypted-systemEnvironment",
                                false)
                            .shown(),
                        new RefreshService.Property(
                                "db.url", "plain-after-decrypt", "blueskyDecrypted", false)
                            .shown(),
                        new RefreshService.Property("db.password", "secret", "app", false).shown(),
                        new RefreshService.Property("name", "board", "app", false)),
                    "board-service/1")))
        .as("풀어 둔 암호문 출처와 비밀 키 이름은 값을 가린다")
        .isEqualTo(
            "# blueskyDecrypted-systemEnvironment\nAPP_URL=(값 숨김)\n\n"
                + "# blueskyDecrypted\ndb.url=(값 숨김)\n\n# app\ndb.password=(값 숨김)\nname=board\n");
    assertThat(ModuleController.saveTargets(boardEnv))
        .as("저장할 수 있는 곳: 서비스가 묻는 application 마다, 우선순위 높은 것(뒤에 묻는 것)부터")
        .containsExactly(
            new ConfigTarget("board", "k8sdev", null),
            new ConfigTarget("bluesky-project", "k8sdev", null));
    assertThat(ModuleController.saveTarget(boardEnv, null))
        .as("고르지 않으면 전용 대상")
        .isEqualTo(boardEnv.own());
    assertThat(ModuleController.saveTarget(boardEnv, "bluesky-project"))
        .isEqualTo(new ConfigTarget("bluesky-project", "k8sdev", null));
    assertThatThrownBy(() -> ModuleController.saveTarget(boardEnv, "other-app"))
        .as("서비스가 묻지 않는 곳에는 저장하지 않는다")
        .hasMessageContaining("묻지 않는 application");
    // 아래(bluesky-project)에 저장하는 줄이 위(board)에도 있으면 가려 바뀌지 않으니 막는다. 지금 값과 같은 줄은 저장하지 않으니 살피지 않는다
    var project = new ConfigTarget("bluesky-project", "k8sdev", null);
    var targets = ModuleController.saveTargets(boardEnv);
    java.util.function.Function<ConfigTarget, Map<String, String>> drafts =
        target -> target.equals(boardEnv.own()) ? Map.of("x", "board") : Map.of();
    assertThatThrownBy(
            () -> ModuleController.checkNotShadowed(targets, project, "x=new\n", Map.of(), drafts))
        .hasMessageContaining("x 는 우선순위가 더 높은 board / k8sdev / master 에도 있어");
    ModuleController.checkNotShadowed(
        targets, project, "x=same\ny=1\n", Map.of("x", "same"), drafts);
    ModuleController.checkNotShadowed(targets, boardEnv.own(), "x=new\n", Map.of(), drafts);
    var gateEnv = services.environment("gate-service");
    assertThat(gateEnv.readsOwn())
        .as("spring.cloud.config.name 에 앱 이름이 없으면 저장해도 앱이 읽지 않는다")
        .isFalse();
    assertThat(ModuleController.saveTarget(gateEnv, null))
        .as("전용 대상을 읽지 않으면 묻는 곳 가운데 우선순위가 가장 높은 곳")
        .isEqualTo(new ConfigTarget("bluesky-project", "k8sdev", null));
    assertThat(services.environment("user-service").own().profile())
        .as("profile 이 여럿이면 profile 없는 대상")
        .isNull();
    assertThatThrownBy(() -> services.environment("missing-service"))
        .hasMessageContaining("떠 있지 않습니다");
  }

  /** 재시작 중에는 아직 안 뜬 새 Pod 가 목록 앞에 올 수 있다. */
  @Test
  void environmentReadsAReadyPodFirst() throws IOException {
    var board = appWithEnv("board", "bluesky-project,board", "\"k8sdev\"");
    var services =
        new RefreshService(
            () ->
                List.of(
                    pod("board-service", "a-starting", "127.0.0.1", 1, false),
                    pod(
                        "board-service",
                        "b-ready",
                        "127.0.0.1",
                        board.getAddress().getPort(),
                        true)),
            "",
            "http://127.0.0.1:1");

    assertThat(services.environment("board-service").instance()).isEqualTo("board-service/b-ready");
  }

  /** config server 를 쓰는 앱 하나의 /actuator/env: 앱 이름 · config 이름 · 켠 profile(JSON 배열 안쪽). */
  private HttpServer appWithEnv(String application, String configName, String profiles)
      throws IOException {
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    others.add(server);
    server.createContext(
        "/actuator/env",
        exchange -> {
          var body =
              ("{\"activeProfiles\":["
                      + profiles
                      + "],\"propertySources\":[{\"name\":\"configserver:bluesky-project\",\"properties\":{\"a\":{\"value\":\"1\"}}},"
                      + "{\"name\":\"app\",\"properties\":{\"spring.application.name\":{\"value\":\""
                      + application
                      + "\"},\"spring.cloud.config.name\":{\"value\":\""
                      + configName
                      + "\"}}}]}")
                  .getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(200, body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
    server.start();
    return server;
  }

  /** /actuator/env 만 답하는 앱 하나. config server 는 app 의 /board/default. */
  private HttpServer appWithEnv(String configImport) throws IOException {
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    others.add(server);
    server.createContext(
        "/actuator/env",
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
    server.start();
    return server;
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
}
