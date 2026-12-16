package io.github.luversof.cloud.config.admin;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;

import io.fabric8.kubernetes.api.model.apps.Deployment;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.dsl.base.PatchContext;
import io.fabric8.kubernetes.client.dsl.base.PatchType;

/**
 * 서비스의 Deployment 를 rolling restart 한다({@code kubectl rollout restart} 와 같다). refresh 로 바뀌지 않는, 앱이
 * 뜰 때 한 번만 읽는 설정을 반영할 때 쓴다. Pod 를 지우지 않으므로 새 Pod 가 준비된 뒤에 옛 Pod 가 내려간다.
 */
@Service
public class RestartService {

  /**
   * 재시작 진행 상태.
   *
   * @param deployment 재시작한 Deployment, 찾지 못했으면 null
   * @param done 새 Pod 로 모두 바뀌었는지
   * @param text 화면에 보일 상태
   * @param error 실패한 까닭, 아니면 null
   */
  public record Progress(String deployment, boolean done, String text, String error) {}

  private record Target(String namespace, String name) {}

  private final PodLookup pods;

  private final KubernetesClient client;

  public RestartService(PodLookup pods, KubernetesClient client) {
    this.pods = pods;
    this.client = client;
  }

  /** 재시작을 요청하고 바로 돌아온다. 끝났는지는 {@link #progress} 로 본다. */
  public Progress restart(String serviceId) {
    Target target = null;
    try {
      target = target(serviceId);
      var patch =
          """
          {"spec":{"template":{"metadata":{"annotations":{"kubectl.kubernetes.io/restartedAt":"%s"}}}}}\
          """
              .formatted(Instant.now());
      var patched =
          client
              .apps()
              .deployments()
              .inNamespace(target.namespace())
              .withName(target.name())
              .patch(PatchContext.of(PatchType.STRATEGIC_MERGE), patch);
      if (patched == null) {
        throw new IllegalStateException("Deployment 가 없습니다: " + target.name());
      }
      return new Progress(target.name(), false, "재시작을 요청했습니다.", null);
    } catch (RuntimeException exception) {
      return failed(target, exception);
    }
  }

  public Progress progress(String serviceId) {
    Target target = null;
    try {
      target = target(serviceId);
      var deployment =
          client.apps().deployments().inNamespace(target.namespace()).withName(target.name()).get();
      if (deployment == null) {
        throw new IllegalStateException("Deployment 가 없습니다: " + target.name());
      }
      return progress(deployment);
    } catch (RuntimeException exception) {
      return failed(target, exception);
    }
  }

  /** {@code kubectl rollout status} 와 같은 판단. */
  private static Progress progress(Deployment deployment) {
    var name = deployment.getMetadata().getName();
    var status = deployment.getStatus();
    // 컨트롤러가 이번 요청을 아직 보지 않았으면 나머지 값은 재시작 전의 것이다
    if (status == null
        || status.getObservedGeneration() == null
        || status.getObservedGeneration() < deployment.getMetadata().getGeneration()) {
      return new Progress(name, false, "재시작을 준비하는 중입니다.", null);
    }
    if (status.getConditions().stream()
        .anyMatch(condition -> "ProgressDeadlineExceeded".equals(condition.getReason()))) {
      return new Progress(
          name, false, null, "새 Pod 가 제한 시간 안에 준비되지 않았습니다. Pod 로그를 확인하세요. 옛 Pod 는 그대로 둡니다.");
    }
    var wanted = count(deployment.getSpec().getReplicas());
    var updated = count(status.getUpdatedReplicas());
    var old = count(status.getReplicas()) - updated;
    if (updated >= wanted && old <= 0 && count(status.getAvailableReplicas()) >= updated) {
      return new Progress(name, true, "재시작을 마쳤습니다.", null);
    }
    return new Progress(
        name,
        false,
        "새 Pod " + updated + "/" + wanted + "개를 띄웠고 준비를 기다립니다. 옛 Pod " + Math.max(old, 0) + "개.",
        null);
  }

  private static int count(Integer value) {
    return value == null ? 0 : value;
  }

  private static Progress failed(Target target, RuntimeException exception) {
    return new Progress(target == null ? null : target.name(), false, null, exception.getMessage());
  }

  /** 떠 있는 Pod 에서 찾는다: 화면이 보낸 이름으로 Deployment 를 바로 고르지 않는다. */
  private Target target(String serviceId) {
    var found =
        pods.apps().stream()
            .filter(pod -> serviceId.equals(PodLookup.app(pod)))
            .filter(pod -> PodLookup.deployment(pod) != null)
            .map(pod -> new Target(pod.getMetadata().getNamespace(), PodLookup.deployment(pod)))
            .distinct()
            .toList();
    if (found.size() != 1) {
      throw new IllegalStateException(
          found.isEmpty()
              ? serviceId + " 의 Deployment 를 찾지 못했습니다."
              : serviceId + " 에 Deployment 가 여럿입니다: " + names(found));
    }
    return found.getFirst();
  }

  private static String names(List<Target> targets) {
    return String.join(", ", targets.stream().map(Target::name).toList());
  }
}
