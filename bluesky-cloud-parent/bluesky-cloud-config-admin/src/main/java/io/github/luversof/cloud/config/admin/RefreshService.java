package io.github.luversof.cloud.config.admin;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;

import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * DiscoveryClient 로 찾은 인스턴스에 {@code /actuator/refresh} 또는 {@code /actuator/blueskyRefresh} 를 직접
 * POST 한다 (docs/adr/0003).
 */
@Service
public class RefreshService {

  /** 보낼 엔드포인트. */
  public enum Mode {
    REFRESH("refresh", "refresh (전체 다시 읽기)"),
    BLUESKY("blueskyRefresh", "blueskyRefresh (bluesky 모듈 설정만)");

    private final String endpoint;

    private final String label;

    Mode(String endpoint, String label) {
      this.endpoint = endpoint;
      this.label = label;
    }

    public String endpoint() {
      return endpoint;
    }

    public String label() {
      return label;
    }
  }

  /** 화면에 보이는 인스턴스. key 는 폼이 돌려주는 값(serviceId/instanceId). */
  public record Instance(String serviceId, String instanceId, String uri) {

    public String key() {
      return serviceId + "/" + instanceId;
    }
  }

  /** 인스턴스 하나의 결과. 성공이면 바뀐 키, 실패면 error. */
  public record Result(Instance instance, List<String> changedKeys, String error) {

    public boolean ok() {
      return error == null;
    }
  }

  private final DiscoveryClient discoveryClient;

  private final RestClient restClient;

  public RefreshService(DiscoveryClient discoveryClient) {
    this.discoveryClient = discoveryClient;
    var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    var factory = new JdkClientHttpRequestFactory(http);
    factory.setReadTimeout(Duration.ofSeconds(30));
    this.restClient = RestClient.builder().requestFactory(factory).build();
  }

  /** 지금 등록된 인스턴스 전부(서비스 · 인스턴스 순). */
  public List<Instance> instances() {
    return discoveryClient.getServices().stream()
        .flatMap(serviceId -> instancesOf(discoveryClient, serviceId).stream())
        .map(RefreshService::toInstance)
        .distinct()
        .sorted(Comparator.comparing(Instance::serviceId).thenComparing(Instance::instanceId))
        .toList();
  }

  /**
   * Eureka 는 {@code getServices()} 에 appname({@code <앱>-service}, bootstrap 규칙)을 주지만 {@code
   * getInstances()} 는 VIP({@code spring.application.name})로 찾는다. 이름으로 비면 {@code -service} 를 뗀 VIP 로
   * 한 번 더 찾는다.
   */
  static List<ServiceInstance> instancesOf(DiscoveryClient discoveryClient, String serviceId) {
    var found = discoveryClient.getInstances(serviceId);
    if (!found.isEmpty() || !serviceId.endsWith("-service")) {
      return found;
    }
    return discoveryClient.getInstances(
        serviceId.substring(0, serviceId.length() - "-service".length()));
  }

  /**
   * 고른 인스턴스에 동시에 보낸다. 주소는 폼이 아니라 DiscoveryClient 에서 다시 찾는다 - 화면에서 받은 주소로 보내지 않는다.
   *
   * @param keys 고른 인스턴스의 {@link Instance#key()}. 목록에 없는 key 는 버린다
   */
  public List<Result> send(Set<String> keys, Mode mode) {
    var targets = instances().stream().filter(instance -> keys.contains(instance.key())).toList();
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      var futures =
          targets.stream().map(instance -> executor.submit(() -> send(instance, mode))).toList();
      return futures.stream()
          .map(future -> {
            try {
              return future.get();
            } catch (Exception exception) {
              throw new IllegalStateException(exception);
            }
          })
          .toList();
    }
  }

  private Result send(Instance instance, Mode mode) {
    try {
      List<String> changed =
          restClient
              .post()
              .uri(instance.uri() + "/actuator/" + mode.endpoint())
              .retrieve()
              .body(new ParameterizedTypeReference<List<String>>() {});
      return new Result(
          instance, changed == null ? List.of() : changed.stream().sorted().toList(), null);
    } catch (Exception exception) {
      return new Result(instance, List.of(), exception.getMessage());
    }
  }

  private static Instance toInstance(ServiceInstance instance) {
    var uri = instance.getUri().toString();
    return new Instance(
        instance.getServiceId(),
        instance.getInstanceId() == null ? uri : instance.getInstanceId(),
        uri.endsWith("/") ? uri.substring(0, uri.length() - 1) : uri);
  }
}
