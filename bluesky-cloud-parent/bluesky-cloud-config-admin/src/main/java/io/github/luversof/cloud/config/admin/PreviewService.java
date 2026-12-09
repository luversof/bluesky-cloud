package io.github.luversof.cloud.config.admin;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 대상의 초안을 반영했을 때 앱이 받을 설정을 Preview Runner 에 보내 bluesky-boot properties 계산 결과를 받는다 (docs/adr/0002).
 * 운영 값으로도 한 번 계산해 무엇이 바뀌는지 견준다.
 *
 * <p>설정은 config server 를 거치지 않고 DB 에서 같은 순서로 합친다 - {@code {cipher}} 값을 풀지 않은 채 보낸다.
 */
@Service
public class PreviewService {

  /** 고를 수 있는 Runner. */
  public record Runner(String instanceId, String uri, String version) {}

  /** Runner 가 돌려주는 값(PreviewController.PreviewResponse 와 같은 모양). */
  public record Response(
      String blueskyBootVersion,
      String error,
      Map<String, String> environment,
      Map<String, JsonNode> blueskyProperties) {}

  /** 빈 하나의 계산 결과(보기 좋게 편 JSON). changed 는 운영 값으로 계산한 것과 다르면 true. */
  public record Bean(String name, String json, boolean changed) {}

  /**
   * @param error Runner 를 못 부르거나 context 가 뜨지 못했으면 원인
   * @param liveError 운영 값으로는 뜨는데 초안으로 깨지는지 보이려고 따로 둔다
   */
  public record Result(
      Runner runner,
      String error,
      String liveError,
      Map<String, String> environment,
      List<Bean> beans) {}

  private final ConfigEditService editService;

  private final BundleService bundleService;

  private final DiscoveryClient discoveryClient;

  private final String serviceId;

  private final RestClient restClient;

  private final JsonMapper jsonMapper;

  public PreviewService(
      ConfigEditService editService,
      BundleService bundleService,
      DiscoveryClient discoveryClient,
      JsonMapper jsonMapper,
      @Value("${config-admin.preview-service-id:bluesky-boot-preview-service}") String serviceId) {
    this.editService = editService;
    this.bundleService = bundleService;
    this.discoveryClient = discoveryClient;
    this.serviceId = serviceId;
    this.jsonMapper = jsonMapper;
    var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    var factory = new JdkClientHttpRequestFactory(http);
    factory.setReadTimeout(Duration.ofSeconds(60));
    this.restClient = RestClient.builder().requestFactory(factory).build();
  }

  /** 버전 높은 순. */
  public List<Runner> runners() {
    return RefreshService.instancesOf(discoveryClient, serviceId).stream()
        .map(PreviewService::toRunner)
        .sorted(Comparator.comparing(Runner::version, Comparator.reverseOrder()))
        .toList();
  }

  /**
   * @param instanceId 고른 Runner, null 이면 가장 높은 버전
   * @return Runner 가 없으면 null
   */
  public Result preview(ConfigTarget target, String instanceId) {
    var runners = runners();
    var runner =
        runners.stream()
            .filter(candidate -> candidate.instanceId().equals(instanceId))
            .findFirst()
            .orElse(runners.isEmpty() ? null : runners.getFirst());
    if (runner == null) {
      return null;
    }
    var profiles = target.profile() == null ? List.<String>of() : List.of(target.profile());
    Response draft;
    Response live;
    try {
      draft = call(runner, profiles, merged(target, editService.afterPublish(target)));
      live = call(runner, profiles, merged(target, editService.live(target)));
    } catch (RuntimeException exception) {
      return new Result(
          runner, "Runner 를 부르지 못했습니다: " + exception.getMessage(), null, Map.of(), List.of());
    }
    var beans = new ArrayList<Bean>();
    draft
        .blueskyProperties()
        .forEach((name, value) ->
            beans.add(
                new Bean(
                    name,
                    jsonMapper.writerWithDefaultPrettyPrinter().writeValueAsString(value),
                    live.error() == null
                        && !Objects.equals(value, live.blueskyProperties().get(name)))));
    return new Result(runner, draft.error(), live.error(), draft.environment(), beans);
  }

  /** 대상 아래에 깔리는 출처 하나와 그 운영 값. */
  public record Layer(ConfigTarget source, Map<String, String> values) {}

  /**
   * 대상이 받는 다른 출처를 config server 가 합치는 순서로(뒤가 이김): application, Bundle(뒤가 이김), 앱, 그다음 profile 이 붙은
   * 같은 순서. 대상 자신은 빠지고, 대상은 언제나 이들 모두를 이긴다.
   */
  public List<Layer> layers(ConfigTarget target) {
    var applications = new LinkedHashSet<String>();
    applications.add("application");
    applications.addAll(bundleService.bundles(target.application()));
    applications.add(target.application());

    var profiles = new ArrayList<String>();
    profiles.add(null);
    if (target.profile() != null) {
      profiles.add(target.profile());
    }

    var layers = new ArrayList<Layer>();
    for (var profile : profiles) {
      for (var application : applications) {
        var source = new ConfigTarget(application, profile, target.label());
        if (!source.equals(target)) {
          layers.add(new Layer(source, editService.live(source)));
        }
      }
    }
    return layers;
  }

  /** config server 와 같은 순서로 합친다. 대상 자리에는 targetValues 를 쓴다. */
  Map<String, String> merged(ConfigTarget target, Map<String, String> targetValues) {
    var merged = new LinkedHashMap<String, String>();
    layers(target).forEach(layer -> merged.putAll(layer.values()));
    merged.putAll(targetValues);
    return merged;
  }

  private Response call(Runner runner, List<String> profiles, Map<String, String> properties) {
    return restClient
        .post()
        .uri(runner.uri() + "/preview")
        .body(Map.of("profiles", profiles, "properties", properties))
        .retrieve()
        .body(Response.class);
  }

  private static Runner toRunner(ServiceInstance instance) {
    var uri = instance.getUri().toString();
    return new Runner(
        instance.getInstanceId() == null ? uri : instance.getInstanceId(),
        uri.endsWith("/") ? uri.substring(0, uri.length() - 1) : uri,
        instance.getMetadata().getOrDefault("bluesky-boot-version", "?"));
  }
}
