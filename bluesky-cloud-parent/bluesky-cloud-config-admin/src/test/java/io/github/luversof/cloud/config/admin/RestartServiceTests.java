package io.github.luversof.cloud.config.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

import io.fabric8.kubernetes.api.model.Pod;
import io.fabric8.kubernetes.api.model.PodBuilder;
import io.fabric8.kubernetes.client.ConfigBuilder;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClientBuilder;

/** Deployment 하나만 아는 가짜 k8s API 로 요청과 진행 판단을 본다. */
class RestartServiceTests {

  private static final String PATH =
      "/apis/apps/v1/namespaces/default/deployments/board-deployment";

  private final List<String> patches = new CopyOnWriteArrayList<>();

  private volatile String status = "{}";

  private HttpServer api;

  private KubernetesClient client;

  private RestartService service;

  @BeforeEach
  void setUp() throws IOException {
    api = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    api.createContext(
        "/",
        exchange -> {
          var request =
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
          var found = exchange.getRequestURI().getPath().equals(PATH);
          if (found && "PATCH".equals(exchange.getRequestMethod())) {
            patches.add(request);
          }
          var body =
              (found
                      ? """
                      {"apiVersion":"apps/v1","kind":"Deployment","metadata":{"name":"board-deployment",
                      "namespace":"default","generation":2},"spec":{"replicas":1},"status":%s}\
                      """
                          .formatted(status)
                      : "{}")
                  .getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(found ? 200 : 404, body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
    api.start();
    client =
        new KubernetesClientBuilder()
            .withConfig(
                new ConfigBuilder()
                    .withMasterUrl("http://127.0.0.1:" + api.getAddress().getPort())
                    .withRequestRetryBackoffLimit(0)
                    .build())
            .build();
    service =
        new RestartService(
            () ->
                List.of(
                    owned("board", "board-deployment-abc12", "abc12"),
                    owned("twins", "twin-1-abc12", "abc12"),
                    owned("twins", "twin-2-abc12", "abc12"),
                    RefreshServiceTests.pod("bare", "bare-1", "127.0.0.1", 1, true)),
            client);
  }

  @AfterEach
  void tearDown() {
    client.close();
    api.stop(0);
  }

  private static Pod owned(String app, String replicaSet, String hash) {
    return new PodBuilder(RefreshServiceTests.pod(app, replicaSet + "-x", "127.0.0.1", 1, true))
        .editMetadata()
        .withNamespace("default")
        .addToLabels("pod-template-hash", hash)
        .addNewOwnerReference()
        .withKind("ReplicaSet")
        .withName(replicaSet)
        .endOwnerReference()
        .endMetadata()
        .build();
  }

  @Test
  void restartPatchesTheDeploymentThatOwnsThePod() {
    var progress = service.restart("board");

    assertThat(progress.error()).isNull();
    assertThat(progress.deployment()).isEqualTo("board-deployment");
    assertThat(patches).hasSize(1);
    assertThat(patches.getFirst()).contains("kubectl.kubernetes.io/restartedAt");
  }

  @Test
  void neverGuessesADeployment() {
    for (var name : List.of("missing", "bare", "twins")) {
      var progress = service.restart(name);
      assertThat(progress.error()).as(name).isNotNull();
      assertThat(progress.deployment()).as(name).isNull();
    }
    assertThat(patches).isEmpty();
  }

  @Test
  void progressIsDoneOnlyWhenNewPodsReplacedTheOldOnes() {
    status =
        """
        {"observedGeneration":1,"replicas":1,"updatedReplicas":1,"availableReplicas":1}\
        """;
    assertThat(service.progress("board").done()).as("재시작 전의 상태").isFalse();

    status =
        """
        {"observedGeneration":2,"replicas":2,"updatedReplicas":1,"availableReplicas":1}\
        """;
    assertThat(service.progress("board").done()).as("옛 Pod 가 남음").isFalse();

    status =
        """
        {"observedGeneration":2,"replicas":1,"updatedReplicas":1}\
        """;
    assertThat(service.progress("board").done()).as("새 Pod 가 아직 준비 안 됨").isFalse();

    status =
        """
        {"observedGeneration":2,"replicas":1,"updatedReplicas":1,"availableReplicas":1}\
        """;
    assertThat(service.progress("board").done()).isTrue();

    status =
        """
        {"observedGeneration":2,"replicas":2,"updatedReplicas":1,"availableReplicas":1,
        "conditions":[{"type":"Progressing","status":"False","reason":"ProgressDeadlineExceeded"}]}\
        """;
    assertThat(service.progress("board").error()).contains("제한 시간");
  }
}
