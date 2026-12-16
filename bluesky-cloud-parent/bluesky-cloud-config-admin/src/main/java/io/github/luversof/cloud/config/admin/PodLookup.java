package io.github.luversof.cloud.config.admin;

import java.util.List;

import org.slf4j.LoggerFactory;

import io.fabric8.kubernetes.api.model.Pod;
import io.fabric8.kubernetes.api.model.PodList;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.dsl.AnyNamespaceOperation;
import io.fabric8.kubernetes.client.dsl.PodResource;

/**
 * k8s 에 떠 있는 앱 Pod 를 찾는다(docs/adr/0003). Eureka 대신 k8s API 를 직접 읽는다: 서비스는 라벨 {@code app}, 주소는 pod
 * IP 와 이름이 {@code http} 인 containerPort.
 */
@FunctionalInterface
public interface PodLookup {

  /** 라벨 {@code app} 의 이름. */
  String APP_LABEL = "app";

  /** DB · Jenkins 처럼 우리 앱이 아닌 것이 뜨는 namespace. */
  String OPENSOURCE = "opensource";

  /** 앱이 받는 containerPort 의 이름. */
  String HTTP_PORT = "http";

  /** 모든 namespace 의 앱 Pod. 읽지 못하면 빈 목록. */
  List<Pod> apps();

  /** opensource namespace 의 떠 있는 Pod(준비 안 된 것도). 라벨 {@code app} 이 없는 백업 Job 따위는 뺀다. */
  default List<Pod> opensource() {
    return List.of();
  }

  /**
   * Running 이고 pod IP · 라벨 {@code app} · {@code http} 포트가 있는 Pod. 끝난 Pod 는 IP 를 새 Pod 에 넘겨줄 수 있어
   * 뺀다. 내려가는 중인 Pod(재시작 · 배포로 바뀐 옛 Pod)도 뺀다.
   */
  static PodLookup of(KubernetesClient client) {
    return new PodLookup() {
      @Override
      public List<Pod> apps() {
        return read(client.pods().inAnyNamespace()).stream()
            .filter(pod ->
                "Running".equals(pod.getStatus().getPhase())
                    && pod.getStatus().getPodIP() != null
                    && httpPort(pod) != null)
            .toList();
      }

      @Override
      public List<Pod> opensource() {
        return read(client.pods().inNamespace(OPENSOURCE)).stream()
            .filter(pod -> !List.of("Succeeded", "Failed").contains(pod.getStatus().getPhase()))
            .toList();
      }
    };
  }

  private static List<Pod> read(AnyNamespaceOperation<Pod, PodList, PodResource> pods) {
    try {
      return pods.withLabel(APP_LABEL).list().getItems().stream()
          .filter(
              pod -> pod.getStatus() != null && pod.getMetadata().getDeletionTimestamp() == null)
          .toList();
    } catch (RuntimeException exception) {
      LoggerFactory.getLogger(PodLookup.class)
          .warn("k8s Pod 를 읽지 못했습니다: {}", exception.getMessage());
      return List.of();
    }
  }

  static String app(Pod pod) {
    return pod.getMetadata().getLabels().get(APP_LABEL);
  }

  /**
   * 이 Pod 를 만든 Deployment 이름, Deployment 의 Pod 가 아니면 null. ReplicaSet 이름이 {@code
   * {deployment}-{pod-template-hash}} 라 k8s 에 더 묻지 않는다.
   */
  static String deployment(Pod pod) {
    var suffix = "-" + pod.getMetadata().getLabels().get("pod-template-hash");
    return pod.getMetadata().getOwnerReferences().stream()
        .filter(owner -> "ReplicaSet".equals(owner.getKind()) && owner.getName().endsWith(suffix))
        .map(owner -> owner.getName().substring(0, owner.getName().length() - suffix.length()))
        .findFirst()
        .orElse(null);
  }

  /** 이름이 {@code http} 인 containerPort, 없으면 null. */
  static Integer httpPort(Pod pod) {
    return pod.getSpec().getContainers().stream()
        .flatMap(container ->
            container.getPorts() == null
                ? java.util.stream.Stream.empty()
                : container.getPorts().stream())
        .filter(port -> HTTP_PORT.equals(port.getName()))
        .map(io.fabric8.kubernetes.api.model.ContainerPort::getContainerPort)
        .findFirst()
        .orElse(null);
  }

  /** readinessProbe 를 통과했는지(condition Ready). */
  static boolean ready(Pod pod) {
    return pod.getStatus().getConditions() != null
        && pod.getStatus().getConditions().stream()
            .anyMatch(condition ->
                "Ready".equals(condition.getType()) && "True".equals(condition.getStatus()));
  }
}
