package io.github.luversof.cloud.config.admin;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.stream.Stream;

import io.fabric8.kubernetes.api.model.Pod;

/**
 * 서비스 현황에서 우리 앱이 아닌 namespace 의 Pod 한 줄. Spring 앱이 아니라 actuator 대신 k8s 가 아는 것만 보인다.
 *
 * @param state 준비됐으면 Ready, 아니면 까닭(CrashLoopBackOff 따위)이나 Pod phase
 * @param uptime 컨테이너가 떠 있는 시간, 떠 있지 않으면 null
 */
public record PodRow(
    String name, String pod, boolean ready, String state, String image, String uptime) {

  static PodRow of(Pod pod, Instant now) {
    var ready = PodLookup.ready(pod);
    var containers = pod.getStatus().getContainerStatuses();
    var waiting =
        containers.stream()
            .map(container -> container.getState())
            .filter(Objects::nonNull)
            .filter(state -> state.getWaiting() != null && state.getWaiting().getReason() != null)
            .map(state -> state.getWaiting().getReason())
            .findFirst();
    var started =
        containers.stream()
            .filter(container ->
                container.getState() != null && container.getState().getRunning() != null)
            .map(container -> Instant.parse(container.getState().getRunning().getStartedAt()))
            .findFirst();
    return new PodRow(
        name(pod),
        pod.getMetadata().getName(),
        ready,
        ready ? "Ready" : waiting.orElse(pod.getStatus().getPhase()),
        pod.getSpec().getContainers().getFirst().getImage(),
        started
            .map(at -> RefreshService.uptimeText(Duration.between(at, now).toSeconds()))
            .orElse(null));
  }

  /** 차트마다 이름을 다는 라벨이 다르다. 없으면 Pod 이름. */
  private static String name(Pod pod) {
    var labels = pod.getMetadata().getLabels();
    return Stream.of(PodLookup.APP_LABEL, "app.kubernetes.io/name", "k8s-app")
        .map(label -> labels == null ? null : labels.get(label))
        .filter(Objects::nonNull)
        .findFirst()
        .orElse(pod.getMetadata().getName());
  }
}
