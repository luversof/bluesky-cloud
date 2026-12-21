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
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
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
      Map<String, JsonNode> blueskyProperties,
      List<Module> modules,
      List<String> warnings) {

    /** 같은 결과를 설정 묶음(prefix)마다 설정별로 모은다. 어느 모듈에도 보일 값이 없는 설정은 뺀다. */
    public Map<String, List<Property>> properties() {
      var found = new TreeMap<String, Map<String, Map<String, Setting>>>();
      for (var module : modules) {
        for (var setting : module.values()) {
          found
              .computeIfAbsent(setting.prefix(), _ -> new LinkedHashMap<>())
              .computeIfAbsent(setting.key(), _ -> new LinkedHashMap<>())
              .put(module.name(), setting);
        }
      }
      var properties = new LinkedHashMap<String, List<Property>>();
      found.forEach((prefix, keys) ->
          keys.forEach((key, settings) -> {
            if (!settings.values().stream().allMatch(Setting::blank)) {
              properties
                  .computeIfAbsent(prefix, _ -> new ArrayList<>())
                  .add(Property.of(key, settings));
            }
          }));
      return properties;
    }
  }

  /**
   * 설정 하나를 모듈끼리 견준 것.
   *
   * @param common 공통 값, 공통에 없는 설정이면 null
   * @param same 공통 값을 그대로 쓰는 모듈
   * @param own 공통과 다른 모듈 → 그 값
   */
  public record Property(String key, String common, List<String> same, Map<String, String> own) {

    private static Property of(String key, Map<String, Setting> settings) {
      var common = settings.get(null);
      var same = new ArrayList<String>();
      var own = new LinkedHashMap<String, String>();
      settings.forEach((module, setting) -> {
        if (module == null) {
          return;
        }
        if (setting.own() || common == null) {
          own.put(module, setting.value());
        } else {
          same.add(module);
        }
      });
      return new Property(key, common == null ? null : common.value(), same, own);
    }
  }

  /** 모듈 하나의 합쳐진 설정. name 이 null 이면 모든 모듈이 물려받는 공통 값. */
  public record Module(String name, List<String> groups, List<Setting> values) {

    /** 설정 묶음(prefix)마다 보일 설정. */
    public Map<String, List<Setting>> sections() {
      return values.stream()
          .filter(setting -> !setting.blank())
          .collect(Collectors.groupingBy(Setting::prefix, LinkedHashMap::new, Collectors.toList()));
    }

    /** 공통 값과 다른 설정 수. */
    public long ownCount() {
      return values.stream().filter(Setting::own).count();
    }
  }

  /** own 은 공통 값과 다르면 true. */
  public record Setting(String prefix, String key, String value, boolean own) {

    /** 공통 값 그대로인데 비어 있어 보일 것이 없는 설정. */
    public boolean blank() {
      return !own && (value.isEmpty() || value.equals("{}"));
    }
  }

  /** Runner 가 아는 설정 키 하나(MetadataController.Property 와 같은 모양). */
  public record Metadata(String name, String type, String description, List<String> values) {}

  /**
   * 빈 하나의 계산 결과(보기 좋게 편 JSON 을 줄마다). changed 는 운영 값으로 계산한 것과 다르면 true, lines 에는 운영 값에만 있는 줄도 들어 있다.
   */
  public record Bean(String name, List<Line> lines, boolean changed) {}

  /** JSON 한 줄. kind: 같음 {@code " "}, 초안에만 {@code "+"}, 운영 값에만 {@code "-"}. */
  public record Line(String text, String kind) {}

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

  private final PodLookup pods;

  private final String app;

  private final String runnerUrl;

  private final RestClient restClient;

  private final JsonMapper jsonMapper;

  /**
   * @param app Runner Pod 의 라벨 {@code app} 앞부분(버전마다 Deployment 가 따로 떠도 모두 찾는다)
   * @param runnerUrl 비어 있지 않으면 Pod 대신 이 주소의 Runner 하나만 쓴다(localdev 에서 로컬로 띄운 Runner)
   */
  public PreviewService(
      ConfigEditService editService,
      BundleService bundleService,
      PodLookup pods,
      JsonMapper jsonMapper,
      @Value("${config-admin.preview-app:bluesky-boot-preview}") String app,
      @Value("${config-admin.preview-runner-url:}") String runnerUrl) {
    this.editService = editService;
    this.bundleService = bundleService;
    this.pods = pods;
    this.app = app;
    this.runnerUrl = runnerUrl;
    this.jsonMapper = jsonMapper;
    var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    var factory = new JdkClientHttpRequestFactory(http);
    factory.setReadTimeout(Duration.ofSeconds(60));
    this.restClient = RestClient.builder().requestFactory(factory).build();
  }

  /** 버전 높은 순. 버전을 못 읽은 Runner(아직 뜨는 중인 Pod 등)는 맨 뒤라 기본으로 고르지 않는다. */
  public List<Runner> runners() {
    var found =
        runnerUrl.isEmpty()
            ? pods.apps().stream()
                .filter(pod -> PodLookup.app(pod).startsWith(app))
                .map(pod ->
                    Map.entry(
                        pod.getMetadata().getName(),
                        "http://" + pod.getStatus().getPodIP() + ":" + PodLookup.httpPort(pod)))
                .toList()
            : List.of(Map.entry("local", runnerUrl));
    return found.stream()
        .map(runner -> new Runner(runner.getKey(), runner.getValue(), version(runner.getValue())))
        .sorted(
            Comparator.comparing((Runner runner) -> runner.version().equals("?"))
                .thenComparing(Runner::version, (a, b) -> compareVersions(b, a)))
        .toList();
  }

  /** 숫자 자리끼리 견준다(4.10 &gt; 4.9). 숫자 뒤 글자(-SNAPSHOT 등)는 보지 않는다. */
  static int compareVersions(String a, String b) {
    var left = a.split("\\D+");
    var right = b.split("\\D+");
    for (var i = 0; i < Math.max(left.length, right.length); i++) {
      var compared = Long.compare(number(left, i), number(right, i));
      if (compared != 0) {
        return compared;
      }
    }
    return 0;
  }

  private static long number(String[] parts, int index) {
    return index < parts.length && !parts[index].isEmpty() ? Long.parseLong(parts[index]) : 0;
  }

  /** Runner 가 올린 bluesky-boot 버전({@code preview.bluesky-boot-version}). 못 읽으면 ?. */
  @SuppressWarnings("unchecked")
  private String version(String uri) {
    try {
      var body =
          restClient
              .get()
              .uri(uri + "/actuator/env/preview.bluesky-boot-version")
              .retrieve()
              .body(Map.class);
      var property = body == null ? null : (Map<String, Object>) body.get("property");
      return property == null ? "?" : String.valueOf(property.get("value"));
    } catch (RuntimeException exception) {
      return "?";
    }
  }

  /**
   * @param instanceId 고른 Runner, null 이면 가장 높은 버전
   * @param appValues 앱이 config server 밖(jar 의 application.properties 등)에서 받는 값을 읽어 올 떠 있는 앱의 설정. 비어
   *     있으면 config server 값만으로 계산한다
   * @return Runner 가 없으면 null
   */
  public Result preview(ConfigTarget target, String instanceId, Map<String, String> appValues) {
    var runner = runner(instanceId);
    if (runner == null) {
      return null;
    }
    var profiles = target.profile() == null ? List.<String>of() : List.of(target.profile());
    var liveValues = merged(target, editService.live(target));
    // config server 가 주는 키는 빼고 앱 안 값만 바닥에 깐다(지금 config server 값은 위에서 다시 덮는다)
    // shortcut: 같은 키가 jar 에도 있고 초안에서 지우면 jar 값으로 돌아가는 것은 못 보인다, 필요해지면 Pod env 의 출처별 값을 쓴다
    var base = new TreeMap<String, String>(appValues);
    base.keySet().removeAll(liveValues.keySet());
    Response draft;
    Response live;
    try {
      draft = call(runner, profiles, over(base, merged(target, editService.afterPublish(target))));
      live = call(runner, profiles, over(base, liveValues));
    } catch (RuntimeException exception) {
      return new Result(
          runner, "Runner 를 부르지 못했습니다: " + exception.getMessage(), null, Map.of(), List.of());
    }
    var beans = new ArrayList<Bean>();
    draft
        .blueskyProperties()
        .forEach((name, value) -> {
          var compared = live.error() == null;
          var before = compared ? live.blueskyProperties().get(name) : value;
          beans.add(
              new Bean(
                  name,
                  lines(before == null ? null : pretty(before), pretty(value)),
                  compared && !Objects.equals(value, before)));
        });
    return new Result(runner, draft.error(), live.error(), draft.environment(), beans);
  }

  private static Map<String, String> over(Map<String, String> base, Map<String, String> values) {
    var result = new LinkedHashMap<>(base);
    result.putAll(values);
    return result;
  }

  private String pretty(JsonNode value) {
    return jsonMapper.writerWithDefaultPrettyPrinter().writeValueAsString(value);
  }

  /**
   * 두 글을 줄 단위로 견준다(최장 공통 부분열). before 가 null 이면 모든 줄이 새 줄. JSON 은 뒤에 항목이 붙거나 빠지면 앞 줄 끝 쉼표만 바뀌므로 끝
   * 쉼표는 빼고 견준다(같은 줄은 초안 글자로 보인다).
   */
  static List<Line> lines(String before, String after) {
    var b = after.split("\r?\n", -1);
    var a = before == null ? new String[0] : before.split("\r?\n", -1);
    var common = new int[a.length + 1][b.length + 1];
    for (var i = a.length - 1; i >= 0; i--) {
      for (var j = b.length - 1; j >= 0; j--) {
        common[i][j] =
            same(a[i], b[j])
                ? common[i + 1][j + 1] + 1
                : Math.max(common[i + 1][j], common[i][j + 1]);
      }
    }
    var lines = new ArrayList<Line>();
    var i = 0;
    var j = 0;
    while (i < a.length || j < b.length) {
      if (i < a.length && j < b.length && same(a[i], b[j])) {
        lines.add(new Line(b[j++], " "));
        i++;
      } else if (i < a.length && (j == b.length || common[i + 1][j] >= common[i][j + 1])) {
        lines.add(new Line(a[i++], "-"));
      } else {
        lines.add(new Line(b[j++], "+"));
      }
    }
    return lines;
  }

  private static boolean same(String before, String after) {
    return before.equals(after) || (before + ",").equals(after) || before.equals(after + ",");
  }

  /**
   * 화면에 쓴 설정 그대로 모듈 구성을 계산한다(DB 를 읽지 않는다).
   *
   * @throws IllegalStateException Runner 가 없을 때
   */
  public Response modules(
      String instanceId, List<String> profiles, Map<String, String> properties) {
    return call(requireRunner(instanceId), profiles, properties);
  }

  /**
   * Runner 의 bluesky-boot 가 아는 설정 키.
   *
   * @throws IllegalStateException Runner 가 없을 때
   */
  public List<Metadata> metadata(String instanceId) {
    var metadata =
        restClient
            .get()
            .uri(requireRunner(instanceId).uri() + "/metadata")
            .retrieve()
            .body(Metadata[].class);
    return metadata == null ? List.of() : List.of(metadata);
  }

  private Runner requireRunner(String instanceId) {
    var runner = runner(instanceId);
    if (runner == null) {
      throw new IllegalStateException("Preview Runner 가 떠 있지 않습니다.");
    }
    return runner;
  }

  private Runner runner(String instanceId) {
    var runners = runners();
    return runners.stream()
        .filter(candidate -> candidate.instanceId().equals(instanceId))
        .findFirst()
        .orElse(runners.isEmpty() ? null : runners.getFirst());
  }

  /** 대상 아래에 깔리는 출처 하나와 그 운영 값. */
  public record Layer(ConfigTarget source, Map<String, String> values) {}

  /**
   * 대상이 받는 다른 출처를 config server 가 합치는 순서로(뒤가 이김): application, Bundle(뒤가 이김), 앱, 그다음 profile 이 붙은
   * 같은 순서. 대상 자신은 빠지고, 대상은 언제나 이들 모두를 이긴다.
   */
  public List<Layer> layers(ConfigTarget target) {
    return sources(target).stream()
        .filter(source -> !source.equals(target))
        .map(source -> new Layer(source, editService.live(source)))
        .toList();
  }

  /** 대상이 받는 출처 전부(대상 자신 포함), {@link #layers} 와 같은 순서. */
  public List<ConfigTarget> sources(ConfigTarget target) {
    return sources(
        List.of(target.application()),
        target.profile() == null ? List.of() : List.of(target.profile()),
        target.label());
  }

  /**
   * 여러 application 을 함께 묻는 서비스가 받는 출처, config server(BundleEnvironmentRepository)가 합치는 순서(뒤가 이김):
   * profile 없는 값이 먼저, 그 안에서 application → 묻는 application 마다 그 Bundle 다음 그 application.
   *
   * @param profiles 묻는 profile(뒤가 이김)
   */
  public List<ConfigTarget> sources(
      List<String> applications, List<String> profiles, String label) {
    var names = new LinkedHashSet<String>();
    names.add("application");
    for (var application : applications) {
      names.addAll(bundleService.bundles(application.trim()));
      names.remove(application.trim());
      names.add(application.trim());
    }
    var withProfiles = new ArrayList<String>();
    withProfiles.add(null);
    withProfiles.addAll(profiles);

    var sources = new ArrayList<ConfigTarget>();
    for (var profile : withProfiles) {
      for (var name : names) {
        sources.add(new ConfigTarget(name, profile, label));
      }
    }
    return sources;
  }

  /** 출처 가운데 반영 안 한 초안이 있는 것, 우선순위 높은 것부터. */
  public List<TargetSummary> draftTargets(List<ConfigTarget> sources) {
    var counts = new java.util.HashMap<ConfigTarget, TargetSummary>();
    editService.targets().stream()
        .filter(summary -> summary.draftCount() > 0)
        .forEach(summary -> counts.put(summary.target(), summary));
    return sources.reversed().stream()
        .distinct()
        .map(counts::get)
        .filter(Objects::nonNull)
        .toList();
  }

  /**
   * 반영 안 한 초안 때문에 합친 값이 달라지는 키 하나.
   *
   * @param live 지금 운영 값을 합친 값(없으면 null)
   * @param after 모든 초안을 반영하면 합쳐질 값(초안이 지우면 null)
   * @param origin 그 키를 바꾸는 초안이 있는 출처(바꾼 것 가운데 우선순위가 가장 높은 것)
   */
  public record DraftChange(String key, String live, String after, ConfigTarget origin) {}

  /** 출처들을 운영 값과 초안 반영 뒤 값으로 각각 합쳐(config server 순서) 값이 달라지는 키. 키 이름 순. */
  public List<DraftChange> draftChanges(List<ConfigTarget> sources) {
    var live = new LinkedHashMap<ConfigTarget, Map<String, String>>();
    var after = new LinkedHashMap<ConfigTarget, Map<String, String>>();
    var hasDraft = draftTargets(sources);
    for (var source : sources) {
      var values = editService.live(source);
      live.put(source, values);
      after.put(
          source,
          hasDraft.stream().anyMatch(summary -> summary.target().equals(source))
              ? editService.afterPublish(source)
              : values);
    }
    var mergedLive = new java.util.HashMap<String, String>();
    var mergedAfter = new java.util.HashMap<String, String>();
    live.values().forEach(mergedLive::putAll);
    after.values().forEach(mergedAfter::putAll);
    var keys = new java.util.TreeSet<>(mergedLive.keySet());
    keys.addAll(mergedAfter.keySet());
    var changes = new ArrayList<DraftChange>();
    for (var key : keys) {
      if (Objects.equals(mergedLive.get(key), mergedAfter.get(key))) {
        continue;
      }
      var origin =
          sources.reversed().stream()
              .filter(
                  source -> !Objects.equals(live.get(source).get(key), after.get(source).get(key)))
              .findFirst()
              .orElseThrow();
      changes.add(new DraftChange(key, mergedLive.get(key), mergedAfter.get(key), origin));
    }
    return changes;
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
}
