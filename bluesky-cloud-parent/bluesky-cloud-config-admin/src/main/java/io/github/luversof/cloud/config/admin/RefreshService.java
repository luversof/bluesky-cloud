package io.github.luversof.cloud.config.admin;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import io.fabric8.kubernetes.api.model.Pod;

/**
 * k8s 에서 찾은 앱 Pod({@link PodLookup})에 {@code /actuator/refresh} 또는 {@code /actuator/blueskyRefresh}
 * 를 직접 POST 한다 (docs/adr/0003).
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

    /**
     * 설정 조회 결과로 고르는 기본 방식: refresh 하면 바뀔 키가 모두 bluesky-boot 모듈 설정({@code bluesky-boot.*})이면
     * blueskyRefresh, 하나라도 그 밖이면 refresh. 바뀔 값이 없으면 blueskyRefresh.
     */
    public static Mode suggest(List<Snapshot> snapshots) {
      return changingKeys(snapshots).stream().allMatch(key -> key.startsWith(BLUESKY_PREFIX))
          ? BLUESKY
          : REFRESH;
    }
  }

  /** blueskyRefresh 가 다시 읽는 키. */
  static final String BLUESKY_PREFIX = "bluesky-boot.";

  /** refresh 하면 바뀔 키(키 이름 순, 인스턴스끼리 겹치면 하나). 앞선 출처가 이기는 키는 refresh 해도 앱 값이 그대로라 뺀다. */
  public static java.util.SortedSet<String> changingKeys(List<Snapshot> snapshots) {
    return snapshots == null
        ? new java.util.TreeSet<>()
        : snapshots.stream()
            .flatMap(snapshot -> snapshot.pending().stream())
            .filter(pending -> pending.overriddenBy() == null)
            .map(Pending::key)
            .collect(java.util.stream.Collectors.toCollection(java.util.TreeSet::new));
  }

  /**
   * 화면에 보이는 인스턴스(앱 Pod 하나). key 는 폼이 돌려주는 값(serviceId/instanceId).
   *
   * @param serviceId Pod 라벨 {@code app}
   * @param instanceId Pod 이름
   * @param uri 앱 주소(pod IP 와 {@code http} 포트)
   * @param actuator actuator 엔드포인트의 기준 주소
   * @param ready readinessProbe 를 통과했는지
   * @param node Pod 가 뜬 노드
   */
  public record Instance(
      String serviceId,
      String instanceId,
      String uri,
      String actuator,
      boolean ready,
      String node) {

    public String key() {
      return serviceId + "/" + instanceId;
    }
  }

  /**
   * 인스턴스 하나의 결과. 성공이면 바뀐 키와 키마다 보내기 전 · 후 값, 실패면 error.
   *
   * @param changedKeys 앱이 바뀌었다고 돌려준 키
   * @param changes 돌려준 키와, 보내기 전 · 뒤 env 를 견줘 값이 달라진 키의 앞뒤 값(키 이름 순)
   * @param envError 앞뒤 값을 읽는 {@code /actuator/env} 가 실패한 까닭(refresh 자체는 성공일 수 있다)
   */
  public record Result(
      Instance instance,
      List<String> changedKeys,
      List<Change> changes,
      String envError,
      String error) {

    public boolean ok() {
      return error == null;
    }
  }

  /** 앱 Environment 에서 이긴 키 하나와 그 property source. masked 면 비밀값이라 value 는 비운다. */
  public record Property(String key, String value, String source, boolean masked) {

    Property shown() {
      return secret(key, source) ? new Property(key, null, source, true) : this;
    }
  }

  /**
   * 앞선 출처에 가려 앱이 쓰지 않는 키 하나. masked 면 비밀값이라 value 는 비운다.
   *
   * @param source 이 값이 있는 출처
   * @param winner 이 키를 대신 쓰는(이긴) 출처
   */
  public record Shadowed(String key, String value, String source, String winner, boolean masked) {

    Shadowed shown() {
      return secret(key, source) ? new Shadowed(key, null, source, winner, true) : this;
    }
  }

  /** 출처 하나: 앱이 쓰는 키(이긴 키)와 앞선 출처에 가려진 키. */
  public record SourceGroup(String name, List<Property> used, List<Shadowed> shadowed) {}

  /**
   * 인스턴스 하나의 상황: {@code /actuator/health} · {@code /info} · {@code /metrics/process.uptime}. 못 읽은
   * 값은 null 이고, 셋 다 못 읽으면 error.
   *
   * @param buildNumber 빌드 번호(Jenkins 빌드 번호를 build-info 에 넣은 앱만)
   */
  public record Status(
      String instance,
      String health,
      String version,
      String buildNumber,
      String buildTime,
      Double uptimeSeconds,
      String error) {

    /** 같은 빌드인지 견줄 값. 버전 · 빌드 번호를 모르면 null. */
    public String build() {
      return version == null && buildNumber == null
          ? null
          : (version == null ? "" : version) + (buildNumber == null ? "" : " #" + buildNumber);
    }

    /** 떠 있는 시간을 사람이 읽는 꼴로(예: 3일 4시간, 2시간 5분, 40초). */
    public String uptime() {
      return uptimeSeconds == null ? null : uptimeText(uptimeSeconds.longValue());
    }
  }

  static String uptimeText(long total) {
    long days = total / 86400;
    long hours = total % 86400 / 3600;
    long minutes = total % 3600 / 60;
    return days > 0
        ? days + "일 " + hours + "시간"
        : hours > 0 ? hours + "시간 " + minutes + "분" : minutes > 0 ? minutes + "분" : total + "초";
  }

  /** 인스턴스 하나가 열어 둔 actuator 엔드포인트 이름({@code GET /actuator} 의 _links). 실패면 error. */
  public record Endpoints(String instance, Set<String> names, String error) {}

  /**
   * refresh 하면 바뀔 키 하나: 앱이 지금 config server 에서 받아 둔 값과 config server 가 지금 줄 값. masked 면 값은 비운다.
   *
   * @param overriddenBy 이 키를 config server 보다 앞선 출처(환경 변수 · 실행 인자 등)가 이기고 있으면 그 출처 - refresh 해도 앱
   *     값은 그대로다
   */
  public record Pending(
      String key, String before, String after, boolean masked, String overriddenBy) {}

  /**
   * 인스턴스 하나의 설정 조회 결과(키 이름 순). 실패면 error.
   *
   * @param request 앱이 config server 에 묻는 설정(앱 설정으로 만든 것). config server 를 쓰지 않는 앱이면 null
   * @param pending refresh 하면 바뀔 키(키 이름 순)
   * @param pendingError config server 를 읽지 못한 까닭(설정 조회 자체는 성공일 수 있다)
   * @param shadowed 앞선 출처에 가려진 키(출처는 앱에서 앞서는 순, 안에서는 키 이름 순)
   * @param sourceNames 앱의 출처 이름(앞서는 순)
   */
  public record Snapshot(
      Instance instance,
      List<Property> properties,
      List<Shadowed> shadowed,
      List<String> sourceNames,
      ConfigRequest request,
      List<Pending> pending,
      String pendingError,
      String error) {

    public boolean ok() {
      return error == null;
    }

    /** refresh 가 읽을 config server 주소. */
    public String configServer() {
      return request == null ? null : request.url();
    }

    /** 출처별로 묶은 키(출처는 앱에서 앞서는 순, 안에서는 키 이름 순). */
    public Map<String, List<Property>> bySource() {
      return properties.stream()
          .collect(
              java.util.stream.Collectors.groupingBy(
                  Property::source,
                  java.util.LinkedHashMap::new,
                  java.util.stream.Collectors.toList()));
    }

    /** 출처마다 쓰는 키와 가려진 키(앱에서 앞서는 순). 키가 모두 가려진 출처도 나오고, 키가 없는 출처는 빠진다. */
    public List<SourceGroup> sources() {
      var used = bySource();
      var hidden =
          shadowed.stream().collect(java.util.stream.Collectors.groupingBy(Shadowed::source));
      return sourceNames.stream()
          .filter(name -> used.containsKey(name) || hidden.containsKey(name))
          .map(name ->
              new SourceGroup(
                  name, used.getOrDefault(name, List.of()), hidden.getOrDefault(name, List.of())))
          .toList();
    }
  }

  /**
   * 앱이 config server 에 묻는 설정.
   *
   * @param base Config Admin 이 같은 요청을 대신 보낼 config server 주소(localdev 는 host 를 instance-host 로 바꾼다)
   * @param uri 앱 설정의 {@code spring.cloud.config.uri}(여럿이면 처음, 끝 / 없이). 앱이 정하지 않았으면 null
   * @param label 앱이 정하지 않았으면 null(config server 기본 label 을 쓴다)
   */
  public record ConfigRequest(
      String base, String uri, String application, String profile, String label) {

    /** Config Admin 이 묻는 주소. */
    String url() {
      return base + path();
    }

    /** 앱이 실제로 묻는 주소. 앱 설정에 uri 가 없으면 null. */
    String appUrl() {
      return uri == null ? null : uri + path();
    }

    private String path() {
      return "/" + application + "/" + profile + (label == null ? "" : "/" + label);
    }
  }

  /** 키 하나의 앞뒤 값(앱 Environment 에서 이긴 값). null 은 그 키가 없음. masked 면 비밀값이라 값은 비우고 바뀌었는지만 남긴다. */
  public record Change(String key, String before, String after, boolean masked, boolean changed) {

    static Change of(String key, String before, String after) {
      return of(key, before, after, secret(key));
    }

    static Change of(String key, String before, String after, boolean secret) {
      var changed = !java.util.Objects.equals(before, after);
      return secret
          ? new Change(key, null, null, true, changed)
          : new Change(key, before, after, false, changed);
    }
  }

  /** 값을 화면에 보이지 않을 키(Spring 의 기본 가림 규칙과 비슷하게, 환경 변수 이름도). */
  private static final Pattern SECRET_KEY =
      Pattern.compile(
          "(?i).*(password|passwd|secret|token|credential|private[-_.]?key|api[-_.]?key|access[-_.]?key).*");

  /** 화면에서 값을 가리는 키(비밀번호 · 토큰 따위). */
  static boolean secret(String key) {
    return SECRET_KEY.matcher(key).matches();
  }

  /**
   * bluesky-boot-crypto 가 암호문을 풀어 앞에 얹는 출처의 앞머리(환경변수를 푼 것은 뒤에 {@code -systemEnvironment} 가 붙는다).
   */
  private static final String DECRYPTED_SOURCE = "blueskyDecrypted";

  /** 화면에서 값을 가리는 키이거나, 암호문을 푼 출처의 값(암호문이던 값이라 키 이름과 상관없이 가린다). */
  private static boolean secret(String key, String source) {
    return secret(key) || source.startsWith(DECRYPTED_SOURCE);
  }

  private final PodLookup pods;

  private final RestClient restClient;

  /** 비어 있지 않으면 인스턴스 주소의 host 를 이것으로 바꾼다(port 는 그대로). */
  private final String instanceHost;

  /** 앱 설정에 spring.cloud.config.uri 가 없을 때 쓸 config server 주소. */
  private final String configServerUrl;

  /**
   * @param instanceHost 로컬에서 띄운 Config Admin 은 pod IP 에 닿지 않는다. k8s 서비스는 nodePort 가 port 와 같으므로
   *     localdev 에서 localhost 로 바꿔 보낸다({@code config-admin.instance-host})
   */
  public RefreshService(
      PodLookup pods,
      @Value("${config-admin.instance-host:}") String instanceHost,
      @Value("${config-admin.config-server-url:http://localhost:30101}") String configServerUrl) {
    this.pods = pods;
    this.instanceHost = instanceHost;
    this.configServerUrl = configServerUrl;
    var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    var factory = new JdkClientHttpRequestFactory(http);
    factory.setReadTimeout(Duration.ofSeconds(30));
    this.restClient =
        RestClient.builder()
            .requestFactory(factory)
            .requestInterceptor((request, body, execution) -> {
              SelfCall.mark(request);
              return execution.execute(request, body);
            })
            .build();
  }

  /** 우리 앱이 뜨는 namespace. */
  static final String APP_NAMESPACE = "default";

  /** Pod 가 있는 namespace 와 그 Pod(이름 순). {@link #APP_NAMESPACE} 가 맨 앞이고, 읽지 못해도 들어 있다. */
  public Map<String, List<PodRow>> podsByNamespace() {
    var now = java.time.Instant.now();
    var found = new java.util.LinkedHashMap<String, List<PodRow>>();
    found.put(APP_NAMESPACE, new java.util.ArrayList<>());
    pods.all().stream()
        .sorted(Comparator.comparing(pod -> pod.getMetadata().getNamespace()))
        .forEach(pod ->
            found
                .computeIfAbsent(
                    pod.getMetadata().getNamespace(), key -> new java.util.ArrayList<>())
                .add(PodRow.of(pod, now)));
    found
        .values()
        .forEach(rows -> rows.sort(Comparator.comparing(PodRow::name).thenComparing(PodRow::pod)));
    return found;
  }

  /** 지금 떠 있는 앱 Pod 전부(서비스 · 인스턴스 순). */
  public List<Instance> instances() {
    return pods.apps().stream()
        .map(this::toInstance)
        .sorted(Comparator.comparing(Instance::serviceId).thenComparing(Instance::instanceId))
        .toList();
  }

  /**
   * 고른 인스턴스에 동시에 보낸다. 주소는 폼이 아니라 k8s 에서 다시 찾는다 - 화면에서 받은 주소로 보내지 않는다.
   *
   * @param keys 고른 인스턴스의 {@link Instance#key()}. 목록에 없는 key 는 버린다
   */
  public List<Result> send(Set<String> keys, Mode mode) {
    return each(keys, instance -> send(instance, mode));
  }

  /**
   * 주소(URL)에 남은 인스턴스 key 를 지금 Pod 목록에 맞춘다. 그대로 있으면 두고, Pod 가 바뀌어 없어졌으면 같은 서비스의 지금 인스턴스로 바꾼다. 서비스까지
   * 없어졌으면 버린다.
   */
  public Set<String> resolve(Set<String> keys) {
    var current = instances();
    var resolved = new java.util.LinkedHashSet<String>();
    for (var key : keys) {
      if (current.stream().anyMatch(instance -> instance.key().equals(key))) {
        resolved.add(key);
        continue;
      }
      var serviceId = key.contains("/") ? key.substring(0, key.indexOf('/')) : key;
      current.stream()
          .filter(instance -> instance.serviceId().equals(serviceId))
          .forEach(instance -> resolved.add(instance.key()));
    }
    return resolved;
  }

  /**
   * 반영한 대상을 받는 인스턴스: config server 에 묻는 이름이 names 가운데 하나이고(공통 설정이면 config server 를 쓰는 모든 앱),
   * profile 이 있으면 그 profile 을 켜고, label 이 같은 앱. 설정을 읽지 못한 인스턴스는 뺀다.
   */
  public Set<String> usersOf(Set<String> names, String profile, String label) {
    var all = instances().stream().map(Instance::key).collect(java.util.stream.Collectors.toSet());
    return each(
            all,
            instance -> {
              try {
                var env = readEnv(instance);
                if (!env.usesConfigServer()) {
                  return null;
                }
                var request = configRequest(env);
                // 앱은 이름 여럿을 쉼표로 이어 묻는다(bluesky-project,{앱 이름} - 공통 다음에 앱 전용 대상)
                var named =
                    names.contains(ConfigDirectory.COMMON)
                        || java.util.Arrays.stream(request.application().split(","))
                            .map(String::trim)
                            .anyMatch(names::contains);
                var profiled =
                    profile == null || List.of(request.profile().split(",")).contains(profile);
                var labeled =
                    label.equals(
                        request.label() == null ? ConfigTarget.DEFAULT_LABEL : request.label());
                return named && profiled && labeled ? instance.key() : null;
              } catch (Exception exception) {
                return null;
              }
            })
        .stream()
        .filter(java.util.Objects::nonNull)
        .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new));
  }

  /**
   * 고른 인스턴스의 {@code /actuator/env} 를 읽기만 한다(refresh 를 보내지 않는다).
   *
   * @param keys 고른 인스턴스의 {@link Instance#key()}. 목록에 없는 key 는 버린다
   */
  public List<Snapshot> read(Set<String> keys) {
    return each(keys, this::read);
  }

  /**
   * 고른 인스턴스가 열어 둔 actuator 엔드포인트. refresh · blueskyRefresh 를 보낼 수 있는지 미리 본다.
   *
   * @param keys 고른 인스턴스의 {@link Instance#key()}. 목록에 없는 key 는 버린다
   */
  public List<Endpoints> endpoints(Set<String> keys) {
    return each(keys, this::endpoints);
  }

  @SuppressWarnings("unchecked")
  private Endpoints endpoints(Instance instance) {
    try {
      var body = restClient.get().uri(instance.actuator()).retrieve().body(Map.class);
      var links = body == null ? null : (Map<String, Object>) body.get("_links");
      if (links == null) {
        throw new IllegalStateException("/actuator 응답에 _links 가 없습니다.");
      }
      return new Endpoints(instance.key(), new java.util.TreeSet<>(links.keySet()), null);
    } catch (Exception exception) {
      return new Endpoints(instance.key(), Set.of(), exception.getMessage());
    }
  }

  /**
   * 고른 인스턴스의 상황(health · 빌드 · 떠 있는 시간). refresh 대상을 고를 때 본다.
   *
   * @param keys 고른 인스턴스의 {@link Instance#key()}. 목록에 없는 key 는 버린다
   * @return key 마다 상황(인스턴스 순)
   */
  public Map<String, Status> statuses(Set<String> keys) {
    var map = new java.util.LinkedHashMap<String, Status>();
    each(keys, this::status).forEach(status -> map.put(status.instance(), status));
    return map;
  }

  @SuppressWarnings("unchecked")
  private Status status(Instance instance) {
    var errors = new java.util.ArrayList<String>();
    String health = null;
    try {
      var body = restClient.get().uri(instance.actuator() + "/health").retrieve().body(Map.class);
      health = body == null ? null : (String) body.get("status");
    } catch (Exception exception) {
      errors.add("health: " + exception.getMessage());
    }
    String version = null;
    String buildNumber = null;
    String buildTime = null;
    try {
      var body = restClient.get().uri(instance.actuator() + "/info").retrieve().body(Map.class);
      var build = body == null ? null : (Map<String, Object>) body.get("build");
      if (build != null) {
        version = text(build.get("version"));
        buildNumber = text(build.get("buildNumber"));
        buildTime = text(build.get("time"));
      }
    } catch (Exception exception) {
      errors.add("info: " + exception.getMessage());
    }
    Double uptime = null;
    try {
      var body =
          restClient
              .get()
              .uri(instance.actuator() + "/metrics/process.uptime")
              .retrieve()
              .body(Map.class);
      var measurements = body == null ? null : (List<Map<String, Object>>) body.get("measurements");
      if (measurements != null && !measurements.isEmpty()) {
        uptime = ((Number) measurements.get(0).get("value")).doubleValue();
      }
    } catch (Exception exception) {
      errors.add("uptime: " + exception.getMessage());
    }
    return new Status(
        instance.key(),
        health,
        version,
        buildNumber,
        buildTime,
        uptime,
        errors.size() == 3 ? String.join(" / ", errors) : null);
  }

  /**
   * 서비스 하나의 요약(서비스 현황 화면의 한 줄).
   *
   * @param keys 이 서비스 인스턴스의 {@link Instance#key()}(Pod 화면으로 넘길 것)
   * @param notUp UP 이 아닌 인스턴스 수(Pod 가 Ready 가 아니거나 health 가 UP 이 아니면)
   * @param builds 인스턴스들의 빌드(겹치지 않게, 모르면 빼고). 둘 이상이면 배포 중일 수 있다
   * @param youngest 가장 최근에 뜬 인스턴스가 떠 있는 시간
   * @param pending refresh 하면 바뀔 값이 있는 인스턴스 수
   * @param unknown 설정이나 바뀔 값을 읽지 못한 인스턴스 수
   * @param noConfigServer config server 를 쓰지 않는 인스턴스 수
   */
  public record ServiceSummary(
      String serviceId,
      List<String> keys,
      int notUp,
      List<String> builds,
      String youngest,
      int pending,
      int unknown,
      int noConfigServer) {}

  /**
   * 등록된 서비스마다 요약(서비스 이름 순). 모든 인스턴스의 상황과 설정을 한꺼번에 읽는다.
   *
   * <p>shortcut: 열 때마다 모든 인스턴스를 동시에 읽는다(인스턴스마다 HTTP 5번 남짓), 인스턴스가 수백 개가 되면 서비스별로 나눠 읽거나 잠깐 캐시한다.
   */
  public List<ServiceSummary> summaries() {
    var all = instances();
    var keys =
        all.stream()
            .map(Instance::key)
            .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new));
    var statuses = statuses(keys);
    var snapshots =
        read(keys).stream()
            .collect(
                java.util.stream.Collectors.toMap(
                    snapshot -> snapshot.instance().key(), snapshot -> snapshot));
    var byService =
        all.stream()
            .collect(
                java.util.stream.Collectors.groupingBy(
                    Instance::serviceId,
                    java.util.TreeMap::new,
                    java.util.stream.Collectors.toList()));
    return byService.entrySet().stream()
        .map(entry -> summary(entry.getKey(), entry.getValue(), statuses, snapshots))
        .toList();
  }

  private static ServiceSummary summary(
      String serviceId,
      List<Instance> instances,
      Map<String, Status> statuses,
      Map<String, Snapshot> snapshots) {
    int notUp = 0;
    int pending = 0;
    int unknown = 0;
    int noConfigServer = 0;
    var builds = new java.util.TreeSet<String>();
    Status youngest = null;
    for (var instance : instances) {
      var status = statuses.get(instance.key());
      var health = status == null ? null : status.health();
      if (!instance.ready()
          || (health != null && !health.equals("UP"))
          || (status != null && status.error() != null)) {
        notUp++;
      }
      if (status != null && status.build() != null) {
        builds.add(status.build());
      }
      if (status != null
          && status.uptimeSeconds() != null
          && (youngest == null || status.uptimeSeconds() < youngest.uptimeSeconds())) {
        youngest = status;
      }
      var snapshot = snapshots.get(instance.key());
      if (snapshot == null || !snapshot.ok() || snapshot.pendingError() != null) {
        unknown++;
      } else if (snapshot.request() == null) {
        noConfigServer++;
      } else if (!snapshot.pending().isEmpty()) {
        pending++;
      }
    }
    return new ServiceSummary(
        serviceId,
        instances.stream().map(Instance::key).toList(),
        notUp,
        List.copyOf(builds),
        youngest == null ? null : youngest.uptime(),
        pending,
        unknown,
        noConfigServer);
  }

  private static String text(Object value) {
    return value == null ? null : String.valueOf(value);
  }

  /** 설정 조회의 원본 응답: 앱의 {@code /actuator/env}, 또는 그 앱이 refresh 때 읽을 config server 응답. */
  public enum Raw {
    ENV,
    CONFIG_SERVER
  }

  /**
   * 원본 응답 그대로, 비밀값만 화면과 같은 규칙으로 가린다. Pod 주소는 브라우저에서 닿지 않아 여기서 읽는다.
   *
   * @param key 인스턴스의 {@link Instance#key()}. 목록에 없으면 빈 값
   */
  public java.util.Optional<Object> raw(String key, Raw raw) {
    return instances().stream()
        .filter(instance -> instance.key().equals(key))
        .findFirst()
        .map(instance -> {
          var uri =
              raw == Raw.ENV
                  ? instance.actuator() + "/env"
                  : configRequest(readEnv(instance)).url();
          return mask(restClient.get().uri(URI.create(uri)).retrieve().body(Map.class));
        });
  }

  private static Object mask(Object node) {
    if (node instanceof Map<?, ?> map) {
      var decrypted = String.valueOf(map.get("name")).startsWith(DECRYPTED_SOURCE);
      var masked = new java.util.LinkedHashMap<Object, Object>();
      map.forEach((key, value) ->
          masked.put(
              key,
              secret(String.valueOf(key))
                  ? "******"
                  : decrypted && value instanceof Map<?, ?> properties
                      ? hidden(properties)
                      : mask(value)));
      return masked;
    }
    return node instanceof List<?> list ? list.stream().map(RefreshService::mask).toList() : node;
  }

  private static Map<Object, Object> hidden(Map<?, ?> properties) {
    var hidden = new java.util.LinkedHashMap<Object, Object>();
    properties.keySet().forEach(key -> hidden.put(key, "******"));
    return hidden;
  }

  private Snapshot read(Instance instance) {
    Env env;
    try {
      env = readEnv(instance);
    } catch (Exception exception) {
      return new Snapshot(
          instance, List.of(), List.of(), List.of(), null, List.of(), null, envFailure(exception));
    }
    var properties =
        env.winners().values().stream()
            .sorted(Comparator.comparingInt(property -> env.sources().indexOf(property.source())))
            .map(Property::shown)
            .toList();
    var shadowed =
        env.shadowed().stream()
            .sorted(
                Comparator.comparingInt((Shadowed hidden) -> env.sources().indexOf(hidden.source()))
                    .thenComparing(Shadowed::key))
            .map(Shadowed::shown)
            .toList();
    if (!env.usesConfigServer()) {
      return new Snapshot(
          instance, properties, shadowed, env.sources(), null, List.of(), null, null);
    }
    ConfigRequest request = null;
    try {
      request = configRequest(env);
      return new Snapshot(
          instance,
          properties,
          shadowed,
          env.sources(),
          request,
          pending(env, configServer(request.url())),
          null,
          null);
    } catch (Exception exception) {
      return new Snapshot(
          instance,
          properties,
          shadowed,
          env.sources(),
          request,
          List.of(),
          exception.getMessage(),
          null);
    }
  }

  /**
   * 앱이 refresh 때 config server 에 묻는 설정: {@code spring.cloud.config.uri}(여럿이면 처음) / name / profile
   * [/ label]. name · profile · label 은 앱 설정 그대로(없으면 spring.application.name · 켠 profile · config
   * server 기본 label).
   */
  private ConfigRequest configRequest(Env env) {
    var name = first(env, "spring.cloud.config.name", "spring.application.name");
    if (name == null) {
      throw new IllegalStateException("앱 설정에 spring.application.name 이 없습니다.");
    }
    var profile = first(env, "spring.cloud.config.profile");
    if (profile == null) {
      profile = env.activeProfiles().isEmpty() ? "default" : String.join(",", env.activeProfiles());
    }
    var label = first(env, "spring.cloud.config.label");
    var uri = first(env, "spring.cloud.config.uri");
    var own = uri == null ? null : uri.split(",")[0].trim().replaceFirst("/+$", "");
    var base = configServerUrl;
    if (uri != null) {
      var parsed = java.net.URI.create(uri.split(",")[0].trim());
      base =
          instanceHost.isEmpty()
              ? parsed.toString()
              : parsed.getScheme()
                  + "://"
                  + instanceHost
                  + (parsed.getPort() < 0 ? "" : ":" + parsed.getPort());
    }
    base = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    return new ConfigRequest(base, own, name, profile, label);
  }

  private static String first(Env env, String... keys) {
    for (var key : keys) {
      var property = env.winners().get(key);
      if (property != null && !property.value().isBlank()) {
        return property.value();
      }
    }
    return null;
  }

  /** config server 가 지금 줄 값(키마다 앞선 property source 의 값). */
  @SuppressWarnings("unchecked")
  private Map<String, String> configServer(String url) {
    var body = restClient.get().uri(java.net.URI.create(url)).retrieve().body(Map.class);
    var sources = body == null ? null : (List<Map<String, Object>>) body.get("propertySources");
    if (sources == null) {
      throw new IllegalStateException(url + " 응답에 propertySources 가 없습니다.");
    }
    var values = new java.util.HashMap<String, String>();
    for (var source : sources) {
      var properties = (Map<String, Object>) source.get("source");
      if (properties != null) {
        properties.forEach((key, value) -> values.putIfAbsent(key, String.valueOf(value)));
      }
    }
    return values;
  }

  /** 앱이 config server 에서 받아 둔 값과 config server 가 지금 줄 값이 다른 키. */
  private static List<Pending> pending(Env env, Map<String, String> now) {
    var keys = new java.util.TreeSet<>(env.fromConfigServer().keySet());
    keys.addAll(now.keySet());
    var pending = new java.util.ArrayList<Pending>();
    for (var key : keys) {
      var before = env.fromConfigServer().get(key);
      var after = now.get(key);
      if (java.util.Objects.equals(before, after)) {
        continue;
      }
      var change = Change.of(key, before, after);
      var winner = env.winners().get(key);
      // blueskyDecrypted 는 config server 값을 푼 것이라 config server 쪽으로 본다
      var overriddenBy =
          winner == null
                  || winner.source().startsWith(CONFIG_SERVER_SOURCE)
                  || winner.source().equals(DECRYPTED_SOURCE)
              ? null
              : winner.source();
      pending.add(new Pending(key, change.before(), change.after(), change.masked(), overriddenBy));
    }
    return pending;
  }

  /** 앱 Environment 에서 config server 가 준 property source 이름의 앞머리. */
  static final String CONFIG_SERVER_SOURCE = "configserver:";

  /**
   * @param winners 키마다 이긴 값
   * @param fromConfigServer 키마다 config server 가 준 property source 에서 앞선 값
   * @param usesConfigServer config server 에서 받은 출처가 있거나 {@code spring.config.import} 로 부르는 앱인가.
   *     {@code spring.cloud.config.uri} 는 공통 bootstrap 파일이 모든 앱에 넣어 판단에 쓸 수 없다
   * @param activeProfiles 켠 profile
   * @param shadowed 앞선 출처에 가려진 키(비밀값도 그대로)
   */
  private record Env(
      Map<String, Property> winners,
      List<Shadowed> shadowed,
      Map<String, String> fromConfigServer,
      boolean usesConfigServer,
      List<String> activeProfiles,
      List<String> sources) {}

  private <T> List<T> each(Set<String> keys, Function<Instance, T> task) {
    var targets = instances().stream().filter(instance -> keys.contains(instance.key())).toList();
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      var futures =
          targets.stream().map(instance -> executor.submit(() -> task.apply(instance))).toList();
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
    Map<String, Property> before;
    String envError = null;
    try {
      before = env(instance);
    } catch (Exception exception) {
      before = null;
      envError = envFailure(exception);
    }
    List<String> changed;
    try {
      var body =
          restClient
              .post()
              .uri(instance.actuator() + "/" + mode.endpoint())
              .retrieve()
              .body(new ParameterizedTypeReference<List<String>>() {});
      changed = body == null ? List.of() : body.stream().sorted().toList();
    } catch (Exception exception) {
      return new Result(instance, List.of(), List.of(), envError, exception.getMessage());
    }
    Map<String, Property> after = null;
    if (before != null) {
      try {
        after = env(instance);
      } catch (Exception exception) {
        envError = envFailure(exception);
      }
    }
    if (before == null || after == null) {
      return new Result(instance, changed, List.of(), envError, null);
    }
    var old = before;
    var now = after;
    var keys = new java.util.TreeSet<>(changed);
    java.util.stream.Stream.concat(old.keySet().stream(), now.keySet().stream())
        .filter(key -> !java.util.Objects.equals(value(old, key), value(now, key)))
        .forEach(keys::add);
    var changes =
        keys.stream()
            .map(key ->
                Change.of(
                    key, value(old, key), value(now, key), secret(old, key) || secret(now, key)))
            .toList();
    return new Result(instance, changed, changes, envError, null);
  }

  private static boolean secret(Map<String, Property> env, String key) {
    var property = env.get(key);
    return property == null ? secret(key) : secret(key, property.source());
  }

  private static String value(Map<String, Property> env, String key) {
    var property = env.get(key);
    return property == null ? null : property.value();
  }

  /**
   * 앱 Environment 의 키마다 이긴 값(키 이름 순, 비밀값도 그대로). {@code /actuator/env} 는 property source 를 우선순위 순으로
   * 주므로 처음 나온 값이 이긴다. 앱에서 {@code management.endpoint.env.show-values} 가 always 가 아니면 값은 가려진 채로 온다.
   */
  @SuppressWarnings("unchecked")
  private Map<String, Property> env(Instance instance) {
    return readEnv(instance).winners();
  }

  @SuppressWarnings("unchecked")
  private Env readEnv(Instance instance) {
    var body = restClient.get().uri(instance.actuator() + "/env").retrieve().body(Map.class);
    var values = new java.util.TreeMap<String, Property>();
    var shadowed = new java.util.ArrayList<Shadowed>();
    var fromConfigServer = new java.util.HashMap<String, String>();
    var names = new java.util.ArrayList<String>();
    var usesConfigServer = false;
    var sources = body == null ? null : (List<Map<String, Object>>) body.get("propertySources");
    if (sources == null) {
      throw new IllegalStateException("/actuator/env 응답에 propertySources 가 없습니다.");
    }
    for (var source : sources) {
      var properties = (Map<String, Map<String, Object>>) source.get("properties");
      if (properties == null) {
        continue;
      }
      var name = String.valueOf(source.get("name"));
      names.add(name);
      // 앞선 출처에 가려진 import 도 앱은 읽으므로, 이긴 값이 아니라 모든 출처를 본다
      usesConfigServer |=
          name.startsWith(CONFIG_SERVER_SOURCE)
              || properties.entrySet().stream()
                  .anyMatch(property ->
                      property.getKey().startsWith("spring.config.import")
                          && String.valueOf(property.getValue().get("value"))
                              .contains(CONFIG_SERVER_SOURCE));
      properties.forEach((key, property) -> {
        var value = String.valueOf(property.get("value"));
        var winner = values.putIfAbsent(key, new Property(key, value, name, false));
        if (winner != null) {
          shadowed.add(new Shadowed(key, value, name, winner.source(), false));
        }
        if (name.startsWith(CONFIG_SERVER_SOURCE)) {
          fromConfigServer.putIfAbsent(key, value);
        }
      });
    }
    var profiles = (List<String>) body.get("activeProfiles");
    return new Env(
        values,
        shadowed,
        fromConfigServer,
        usesConfigServer,
        profiles == null ? List.of() : profiles,
        names);
  }

  /**
   * 떠 있는 서비스의 Environment 에서 이긴 값과 켠 profile.
   *
   * @param own 이 서비스 전용 config 대상({@code spring.application.name} / 켠 profile 하나 / label). config
   *     server 를 안 쓰거나 이름을 모르면 null. profile 이 여럿이면 profile 없음
   * @param readsOwn 서비스가 own 을 실제로 config server 에 묻는가({@code spring.cloud.config.name} 에 앱 이름이
   *     있는가)
   * @param request 서비스가 config server 에 묻는 요청. config server 를 안 쓰면 null
   * @param sources 서비스 Environment 의 property source 이름(우선순위 높은 것부터)
   * @param properties 키마다 이긴 값과 그 출처(키 이름 순, 비밀값은 가림)
   * @param instance 읽은 인스턴스의 {@link Instance#key()}(원본 응답 {@link #raw} 에 쓴다)
   */
  public record ServiceEnvironment(
      Map<String, String> values,
      List<String> profiles,
      ConfigTarget own,
      boolean readsOwn,
      ConfigRequest request,
      List<String> sources,
      List<Property> properties,
      String instance) {

    /** config server 에서 받아 둔 출처 이름({@code configserver:} 뒤, 우선순위 높은 것부터). */
    public List<String> configSources() {
      return sources.stream()
          .filter(name -> name.startsWith(CONFIG_SERVER_SOURCE))
          .map(name -> name.substring(CONFIG_SERVER_SOURCE.length()))
          .toList();
    }
  }

  /**
   * 서비스 인스턴스 하나의 {@code /actuator/env} 를 읽는다.
   *
   * @throws IllegalStateException 떠 있지 않거나 읽지 못했을 때
   */
  public ServiceEnvironment environment(String serviceId) {
    var instance =
        instances().stream()
            .filter(candidate -> candidate.serviceId().equals(serviceId))
            // 재시작 중에는 아직 안 뜬 새 Pod 가 앞에 올 수 있다
            .sorted(Comparator.comparing(Instance::ready).reversed())
            .findFirst()
            .orElseThrow(() -> new IllegalStateException(serviceId + " 가 떠 있지 않습니다."));
    try {
      var env = readEnv(instance);
      var values = new java.util.TreeMap<String, String>();
      env.winners().forEach((key, property) -> values.put(key, property.value()));
      var app = values.get("spring.application.name");
      ConfigTarget own = null;
      var readsOwn = false;
      ConfigRequest request = null;
      if (app != null && !app.isBlank() && env.usesConfigServer()) {
        request = configRequest(env);
        var profiles = request.profile().split(",");
        // profile 붙은 값이 profile 없는 값보다 앞서므로 공통 bluesky-project-{profile} 을 이기려면 같은 profile 로 둔다
        var profile =
            profiles.length == 1 && !"default".equals(profiles[0].trim()) ? profiles[0] : null;
        own = new ConfigTarget(app, profile, request.label());
        readsOwn =
            java.util.Arrays.stream(request.application().split(","))
                .map(String::trim)
                .anyMatch(app.trim()::equals);
      }
      return new ServiceEnvironment(
          values,
          env.activeProfiles(),
          own,
          readsOwn,
          request,
          env.sources(),
          env.winners().values().stream().map(Property::shown).toList(),
          instance.key());
    } catch (Exception exception) {
      throw new IllegalStateException(envFailure(exception), exception);
    }
  }

  /** /actuator/env 를 못 읽은 까닭. 엔드포인트를 안 연 앱(404)은 응답 원문 대신 알아보기 쉽게. */
  private static String envFailure(Exception exception) {
    return exception instanceof org.springframework.web.client.HttpClientErrorException.NotFound
        ? "/actuator/env 가 열려 있지 않습니다(404). 앱의 management.endpoints.web.exposure.include 에 env 를 넣어야 읽을 수 있습니다."
        : exception.getMessage();
  }

  /**
   * shortcut: actuator 는 앱 포트의 /actuator 로 본다(management.server.port 를 따로 쓰는 앱이 없다), 생기면 Pod 의 포트
   * 이름이나 annotation 으로 받는다.
   */
  private Instance toInstance(Pod pod) {
    var uri =
        "http://"
            + (instanceHost.isEmpty() ? pod.getStatus().getPodIP() : instanceHost)
            + ":"
            + PodLookup.httpPort(pod);
    return new Instance(
        PodLookup.app(pod),
        pod.getMetadata().getName(),
        uri,
        uri + "/actuator",
        PodLookup.ready(pod),
        pod.getSpec().getNodeName());
  }
}
