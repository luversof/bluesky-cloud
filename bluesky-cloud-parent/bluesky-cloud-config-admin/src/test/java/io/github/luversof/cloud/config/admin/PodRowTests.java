package io.github.luversof.cloud.config.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import io.fabric8.kubernetes.api.model.ContainerStateBuilder;
import io.fabric8.kubernetes.api.model.Pod;
import io.fabric8.kubernetes.api.model.PodBuilder;

class PodRowTests {

  private static final Instant NOW = Instant.parse("2026-01-02T03:00:00Z");

  static Pod pod(String name, boolean ready, ContainerStateBuilder state) {
    return new PodBuilder(RefreshServiceTests.pod(name, name + "-1", "127.0.0.1", 1, ready))
        .editSpec()
        .editFirstContainer()
        .withImage(name + ":latest")
        .endContainer()
        .endSpec()
        .editStatus()
        .addNewContainerStatus()
        .withState(state.build())
        .endContainerStatus()
        .endStatus()
        .build();
  }

  @Test
  void runningPodShowsHowLongItHasBeenUp() {
    var state =
        new ContainerStateBuilder()
            .withNewRunning()
            .withStartedAt("2026-01-02T01:55:00Z")
            .endRunning();

    assertThat(PodRow.of(pod("redis", true, state), NOW))
        .isEqualTo(new PodRow("redis", "redis-1", true, "Ready", "redis:latest", "1시간 5분"));
  }

  @Test
  void nameFallsBackToOtherLabelsThenThePodName() {
    var pod = pod("traefik", true, new ContainerStateBuilder());
    pod.getMetadata().setLabels(java.util.Map.of("k8s-app", "kube-dns"));
    assertThat(PodRow.of(pod, NOW).name()).isEqualTo("kube-dns");
    pod.getMetadata().setLabels(null);
    assertThat(PodRow.of(pod, NOW).name()).isEqualTo("traefik-1");
  }

  @Test
  void brokenPodShowsWhyInsteadOfRunning() {
    var state =
        new ContainerStateBuilder().withNewWaiting().withReason("CrashLoopBackOff").endWaiting();

    var row = PodRow.of(pod("mongo", false, state), NOW);

    assertThat(row.ready()).isFalse();
    assertThat(row.state()).isEqualTo("CrashLoopBackOff");
    assertThat(row.uptime()).isNull();
  }
}
