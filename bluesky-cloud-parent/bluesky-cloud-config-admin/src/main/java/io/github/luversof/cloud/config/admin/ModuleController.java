package io.github.luversof.cloud.config.admin;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * Pod 모듈 편집: 떠 있는 서비스가 실제로 쓰는 bluesky-boot 설정(앱 jar · 공통 설정 포함)에 그 서비스가 받는 출처의 반영 안 한 초안을 모두 얹어 불러와
 * 고치고, 모듈 구성이 어떻게 되는지 Preview Runner 로 계산해 오른쪽에 보인다. 이 화면은 저장소가 아니다: 고친 줄은 고른 Config Properties 대상의
 * 초안에 담기고, 반영은 이 Pod 반영 목록에서 대상마다 한다(1 Config Properties 변경 → 2 Pod refresh). Properties 대상을 불러오거나
 * 직접 쓰면 보기만 한다.
 */
@Controller
public class ModuleController {

  private static final String PREFIX = "bluesky-boot.";

  /**
   * 불러온 설정. error 가 있으면 나머지는 비어 있다.
   *
   * @param text 편집기 글: 서비스는 지금 값에 받는 출처의 반영 안 한 초안을 모두 얹은 값
   * @param original 고친 줄(초록 띠)을 가를 기준: 앱이 지금 쓰는 값. null 이면 text
   * @param targets 초안에 담을 수 있는 곳(서비스가 묻는 application 마다, 우선순위 높은 것부터)과 고른 곳. 담을 수 없으면 빈 목록
   * @param note 담을 수 없는 까닭(서비스일 때만)
   * @param request 서비스가 config server 에 묻는 요청과 받아 둔 출처(서비스이고 config server 를 쓸 때만)
   * @param all 모듈 설정에 한하지 않은 전체 설정(보기만). 서비스는 출처마다 {@code # 출처} 줄로 묶고 비밀값은 가린다
   * @param drafts 반영 안 한 초안 때문에 바뀌는 키(모듈 설정이 아닌 키 포함)와 그 초안 위치(서비스일 때만)
   * @param draftsHref 이 Pod 반영 목록(서비스이고 config server 를 쓸 때만)
   */
  public record Loaded(
      String text,
      String original,
      String profiles,
      List<SaveTarget> targets,
      String note,
      Request request,
      String all,
      List<DraftRow> drafts,
      String draftsHref,
      String error) {
    static Loaded failed(String error) {
      return new Loaded(null, null, null, List.of(), null, null, null, List.of(), null, error);
    }
  }

  /** 초안에 담을 수 있는 곳 하나: 고를 때 보내는 application, 화면 이름, 고른 곳인가. */
  public record SaveTarget(String application, String name, boolean selected) {}

  /**
   * 반영 안 한 초안 때문에 바뀌는 키 하나.
   *
   * @param now 서비스가 지금 쓰는 값(없으면 null)
   * @param after 초안을 모두 반영하면 config server 가 줄 값(지우면 null)
   * @param origin 그 초안이 있는 대상 이름, originHref 는 그 바뀐 점
   * @param shadowed 환경변수 · 실행 인자처럼 config server 보다 앞선 출처가 쥐고 있어 반영해도 서비스 값은 바뀌지 않는다
   * @param module 모듈 설정(편집기에 있는 키)인가. 아니면 편집기에 없고 그 대상에서 고친다
   * @param rank 초안 위치의 우선순위(1 이 가장 높다)
   */
  public record DraftRow(
      String key,
      String now,
      String after,
      String origin,
      String originHref,
      boolean shadowed,
      boolean module,
      int rank) {}

  /** 서비스가 config server 에서 받는 출처(config server 가 합치는 순서, 뒤가 이김). config server 를 쓰지 않으면 빈 목록. */
  private List<ConfigTarget> podSources(RefreshService.ServiceEnvironment environment) {
    var request = environment.request();
    if (request == null) {
      return List.of();
    }
    return previewService.sources(
        Arrays.stream(request.application().split(",")).map(String::trim).toList(),
        Arrays.stream(request.profile().split(",")).map(String::trim).toList(),
        request.label());
  }

  /**
   * 서비스 기준 값.
   *
   * @param now 서비스가 지금 쓰는 모듈 값
   * @param withDrafts now 에 받는 출처의 반영 안 한 초안을 모두 얹은 값(앞선 출처가 쥔 키는 그대로)
   * @param rows 초안 때문에 바뀌는 키(모듈 설정이 아닌 키 포함, 그 비밀값은 가림)
   */
  record PodValues(Map<String, String> now, Map<String, String> withDrafts, List<DraftRow> rows) {}

  private PodValues podValues(
      RefreshService.ServiceEnvironment environment,
      java.util.function.Predicate<String> isModule,
      String service) {
    var now = live(environment.values(), isModule);
    var withDrafts = new TreeMap<>(now);
    var rows = new java.util.ArrayList<DraftRow>();
    var winners = new java.util.HashMap<String, String>();
    environment.properties().forEach(property -> winners.put(property.key(), property.source()));
    var configIndex =
        environment.sources().stream()
            .filter(name -> name.startsWith(RefreshService.CONFIG_SERVER_SOURCE))
            .findFirst()
            .map(environment.sources()::indexOf)
            .orElse(-1);
    var sources = podSources(environment);
    for (var change : previewService.draftChanges(sources)) {
      var module = isModule.test(change.key());
      var winnerIndex = environment.sources().indexOf(winners.get(change.key()));
      var shadowed = configIndex >= 0 && winnerIndex >= 0 && winnerIndex < configIndex;
      if (module && !shadowed) {
        if (change.after() == null) {
          withDrafts.remove(change.key());
        } else {
          withDrafts.put(change.key(), change.after());
        }
      }
      // 모듈 설정이 아닌 키는 편집기에 없지만 초안 위치는 보인다. 비밀 키 값은 가린다
      var hidden = !module && RefreshService.secret(change.key());
      rows.add(
          new DraftRow(
              change.key(),
              hidden ? HIDDEN : environment.values().get(change.key()),
              hidden && change.after() != null ? HIDDEN : change.after(),
              change.origin().displayName(),
              diffHref(change.origin(), service),
              shadowed,
              module,
              sources.size() - sources.indexOf(change.origin())));
    }
    return new PodValues(now, withDrafts, rows);
  }

  /** 대상의 바뀐 점. service 가 있으면 반영한 뒤 그 Pod 반영 목록으로 돌아온다. */
  static String diffHref(ConfigTarget target, String service) {
    return "/diff?" + target.query() + (service == null ? "" : "&service=" + encode(service));
  }

  /** 서비스의 반영 목록(바뀐 점 화면도 쓴다). */
  public static String draftsHref(String service) {
    return "/modules/drafts?service=" + encode(service);
  }

  private static String encode(String value) {
    return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8);
  }

  /** 전체 설정에서 비밀값 대신 쓰는 글. */
  static final String HIDDEN = "(값 숨김)";

  /** bluesky-boot 가 {cipher} 값을 풀어 앞에 얹는 출처. 암호문이던 값이라 키 이름과 상관없이 가린다. */
  private static final String DECRYPTED_SOURCE = "blueskyDecrypted";

  /** 서비스가 쓰는 모든 값: 이긴 출처마다 {@code # 출처} 아래 키 이름 순(출처는 우선순위 높은 것부터). */
  static String all(RefreshService.ServiceEnvironment environment) {
    var bySource = new java.util.LinkedHashMap<String, StringBuilder>();
    environment.sources().forEach(name -> bySource.put(name, new StringBuilder()));
    for (var property : environment.properties()) {
      var hidden = property.masked() || DECRYPTED_SOURCE.equals(property.source());
      bySource
          .computeIfAbsent(property.source(), name -> new StringBuilder())
          .append(property.key())
          .append('=')
          .append(hidden ? HIDDEN : property.value())
          .append('\n');
    }
    return bySource.entrySet().stream()
        .filter(entry -> !entry.getValue().isEmpty())
        .map(entry -> "# " + entry.getKey() + "\n" + entry.getValue())
        .collect(Collectors.joining("\n"));
  }

  /**
   * 서비스가 뜰 때 · refresh 때 config server 에 묻는 요청.
   *
   * @param url 앱이 실제로 묻는 주소(앱의 spring.cloud.config.uri/{application}/{profile}[/{label}]). 앱 설정에
   *     uri 가 없으면 null - Config Admin 이 대신 묻는 주소(localdev 는 localhost)와는 다르다
   * @param application 묻는 application(쉼표로 여럿)
   * @param label 묻는 label. 앱이 정하지 않으면 config server 기본값
   * @param defaultLabel label 을 앱이 정하지 않았는가
   * @param sources 그 응답으로 받아 둔 출처(우선순위 높은 것부터)
   * @param raw 같은 요청의 config server 응답을 Config Admin 이 대신 읽어 보이는 주소. config server 는 k8s 안 주소뿐이라
   *     브라우저에서 url 을 바로 열 수 없다(refresh 화면의 원본 데이터 보기와 같다, 비밀값은 가림)
   */
  public record Request(
      String url,
      String application,
      String profile,
      String label,
      boolean defaultLabel,
      List<String> sources,
      String raw) {
    static Request of(RefreshService.ServiceEnvironment environment) {
      var request = environment.request();
      return request == null
          ? null
          : new Request(
              request.appUrl(),
              request.application(),
              request.profile(),
              request.label() == null ? ConfigTarget.DEFAULT_LABEL : request.label(),
              request.label() == null,
              environment.configSources(),
              "/refresh/raw?instance="
                  + java.net.URLEncoder.encode(
                      environment.instance(), java.nio.charset.StandardCharsets.UTF_8)
                  + "&source="
                  + RefreshService.Raw.CONFIG_SERVER);
    }
  }

  /** 자동완성 키. error 가 있으면 목록은 비어 있다. */
  public record MetadataResult(List<PreviewService.Metadata> properties, String error) {}

  private final PreviewService previewService;

  private final RefreshService refreshService;

  private final ConfigEditService editService;

  public ModuleController(
      PreviewService previewService, RefreshService refreshService, ConfigEditService editService) {
    this.previewService = previewService;
    this.refreshService = refreshService;
    this.editService = editService;
  }

  /**
   * source 는 화면이 열리며 불러올 편집 기준(주소에 남는다). 대상(application)을 달고 오면(예전 모듈 편집 주소) 그 대상의 Config
   * Properties 편집으로 보낸다.
   */
  @GetMapping("/modules")
  public String modules(
      @RequestParam(required = false) String source,
      @RequestParam(required = false) String application,
      @RequestParam(required = false) String profile,
      @RequestParam(required = false) String label,
      Model model) {
    if (application != null) {
      return "redirect:/edit?" + new ConfigTarget(application, profile, label).query();
    }
    return modulesView(source, "", null, model);
  }

  /** Pod 모듈 편집이 다루는 bluesky-boot 설정의 반영 이력(어느 화면에서 반영했든, 최근 것부터). */
  @GetMapping("/modules/history")
  public String history(Model model) {
    model.addAttribute("title", "Pod 모듈 편집 반영 이력");
    model.addAttribute("description", "bluesky-boot 설정(" + PREFIX + "로 시작하는 키)의 반영 이력입니다.");
    model.addAttribute("backHref", "/modules");
    model.addAttribute("backLabel", "Pod 모듈 편집으로");
    model.addAttribute(
        "history", editService.recentHistory(ConfigAdminController.RECENT_HISTORY, PREFIX));
    model.addAttribute("limit", ConfigAdminController.RECENT_HISTORY);
    return "publishHistory";
  }

  /**
   * 초안에 담기: 이 화면에서 고친 줄(불러온 값 = 지금 값 + 모든 초안과 다른 줄)만 고른 곳(서비스가 묻는 application 가운데 하나)의 초안에 넣고 이 Pod
   * 반영 목록으로 간다. 다른 대상의 초안은 건드리지 않는다. 고를 수 있는 곳은 화면이 아니라 서비스의 설정으로 다시 정한다.
   */
  @PostMapping("/modules/stage")
  public String stage(
      @RequestParam String service,
      @RequestParam String text,
      @RequestParam(required = false) String runner,
      @RequestParam(required = false) String target,
      Model model,
      jakarta.servlet.http.HttpServletResponse response) {
    try {
      var environment = refreshService.environment(service);
      var chosen = saveTarget(environment, target);
      var isModule = moduleKey(runner);
      var loaded = podValues(environment, isModule, service).withDrafts();
      checkNotShadowed(saveTargets(environment), chosen, text, loaded, editService::afterPublish);
      editService.stageOverrides(chosen, text, loaded, isModule);
    } catch (IllegalArgumentException | IllegalStateException exception) {
      response.setStatus(org.springframework.http.HttpStatus.BAD_REQUEST.value());
      model.addAttribute("saveTarget", target);
      return modulesView("service:" + service, text, exception.getMessage(), model);
    }
    return "redirect:" + draftsHref(service);
  }

  /** 반영 목록에서 대상 하나. */
  public record DraftTarget(String name, int count, String href) {}

  /**
   * 이 Pod 반영 목록: 서비스가 받는 출처 가운데 반영 안 한 초안이 있는 대상, 우선순위 높은 것부터. 대상마다 바뀐 점에서 반영하면 여기로 돌아오고, 다 반영하면
   * Pod refresh 로 간다.
   */
  @GetMapping("/modules/drafts")
  public String drafts(@RequestParam String service, Model model) {
    model.addAttribute("service", service);
    model.addAttribute("editHref", "/modules?source=" + encode("service:" + service));
    try {
      var environment = refreshService.environment(service);
      var sources = podSources(environment);
      model.addAttribute(
          "targets",
          previewService.draftTargets(sources).stream()
              .map(summary ->
                  new DraftTarget(
                      summary.target().displayName(),
                      summary.draftCount(),
                      diffHref(summary.target(), service)))
              .toList());
      model.addAttribute("sourceCount", sources.size());
      model.addAttribute(
          "refreshHref",
          refreshService.instances().stream()
              .filter(instance -> instance.serviceId().equals(service))
              .map(instance -> "instance=" + encode(instance.key()))
              .collect(Collectors.joining("&", "/refresh?", "&read=true")));
      model.addAttribute("error", null);
    } catch (IllegalStateException exception) {
      model.addAttribute("targets", List.of());
      model.addAttribute("sourceCount", 0);
      model.addAttribute("refreshHref", "/refresh");
      model.addAttribute("error", exception.getMessage());
    }
    return "podDrafts";
  }

  /**
   * 초안에 담을 수 있는 곳: 서비스가 config server 에 묻는 application 마다의 대상, 우선순위 높은 것부터(뒤에 묻는 application 이
   * 이긴다). profile · label 은 전용 대상과 같다. config server 를 쓰지 않으면 빈 목록.
   */
  static List<ConfigTarget> saveTargets(RefreshService.ServiceEnvironment environment) {
    var own = environment.own();
    var request = environment.request();
    if (own == null || request == null) {
      return List.of();
    }
    var targets = new java.util.ArrayList<ConfigTarget>();
    for (var application : request.application().split(",")) {
      var target = new ConfigTarget(application, own.profile(), own.label());
      targets.remove(target);
      targets.addFirst(target);
    }
    return targets;
  }

  /**
   * 고른 담을 곳. 고르지 않았으면 전용 대상(서비스가 읽을 때), 아니면 우선순위가 가장 높은 곳.
   *
   * @throws IllegalStateException config server 를 쓰지 않아 담을 곳이 없을 때
   * @throws IllegalArgumentException 서비스가 묻지 않는 application 을 골랐을 때
   */
  static ConfigTarget saveTarget(
      RefreshService.ServiceEnvironment environment, String application) {
    var targets = saveTargets(environment);
    if (targets.isEmpty()) {
      throw new IllegalStateException("이 서비스는 config server 를 쓰지 않아 초안에 담을 곳이 없습니다.");
    }
    if (application == null || application.isBlank()) {
      return targets.contains(environment.own()) ? environment.own() : targets.getFirst();
    }
    return targets.stream()
        .filter(target -> target.application().equals(application.trim()))
        .findFirst()
        .orElseThrow(() ->
            new IllegalArgumentException(
                application + " 는 이 서비스가 묻지 않는 application 이라 담을 수 없습니다."));
  }

  /**
   * 고른 곳보다 우선순위가 높은 담을 곳(초안 포함, values)에 같은 키가 있으면 담아도 그 값에 가려 바뀌지 않는다.
   *
   * @param targets 담을 수 있는 곳, 우선순위 높은 것부터({@link #saveTargets})
   * @param live 불러온 값(지금 값 + 모든 초안): 이와 같은 줄은 담지 않으니 살피지 않는다
   * @throws IllegalArgumentException 바꾼 줄의 키가 위에서 가려질 때
   */
  static void checkNotShadowed(
      List<ConfigTarget> targets,
      ConfigTarget chosen,
      String text,
      Map<String, String> live,
      java.util.function.Function<ConfigTarget, Map<String, String>> values) {
    var changed =
        ConfigEditService.parse(text).entrySet().stream()
            .filter(entry -> !entry.getValue().equals(live.get(entry.getKey())))
            .map(Map.Entry::getKey)
            .toList();
    for (var higher : targets) {
      if (higher.equals(chosen)) {
        return;
      }
      var higherValues = values.apply(higher);
      changed.stream()
          .filter(higherValues::containsKey)
          .findFirst()
          .ifPresent(key -> {
            throw new IllegalArgumentException(
                key
                    + " 는 우선순위가 더 높은 "
                    + higher.displayName()
                    + " 에도 있어 "
                    + chosen.application()
                    + " 에 담아도 바뀌지 않습니다. "
                    + higher.application()
                    + " 에 담으세요.");
          });
    }
  }

  private String modulesView(String source, String text, String error, Model model) {
    model.addAttribute("source", source);
    model.addAttribute("text", text);
    model.addAttribute("error", error);
    model.addAttribute("runners", previewService.runners());
    model.addAttribute(
        "services",
        refreshService.instances().stream()
            .map(RefreshService.Instance::serviceId)
            .distinct()
            .toList());
    model.addAttribute(
        "targets", editService.targets().stream().map(TargetSummary::target).toList());
    return "modules";
  }

  @GetMapping("/modules/metadata")
  @ResponseBody
  public MetadataResult metadata(@RequestParam(required = false) String runner) {
    try {
      return new MetadataResult(previewService.metadata(runner), null);
    } catch (RuntimeException exception) {
      return new MetadataResult(List.of(), exception.getMessage());
    }
  }

  /**
   * 떠 있는 서비스가 실제로 쓰는 bluesky-boot 설정에 받는 출처의 반영 안 한 초안을 모두 얹어(config server 순서) 이어서 고친다. 초안마다 그
   * 위치를, 초안에 담을 수 있는 곳(target: 고른 application, 없으면 {@link #saveTarget} 의 기본) 목록을, 없으면 까닭을 함께 준다.
   */
  @GetMapping("/modules/service")
  @ResponseBody
  public Loaded service(
      @RequestParam String id,
      @RequestParam(required = false) String runner,
      @RequestParam(required = false) String target) {
    try {
      var environment = refreshService.environment(id);
      var isModule = moduleKey(runner);
      var values = podValues(environment, isModule, id);
      String note = null;
      ConfigTarget chosen = null;
      try {
        chosen = saveTarget(environment, target);
      } catch (IllegalArgumentException | IllegalStateException exception) {
        note = exception.getMessage();
      }
      var selected = chosen;
      var targets =
          selected == null
              ? List.<SaveTarget>of()
              : saveTargets(environment).stream()
                  .map(choice ->
                      new SaveTarget(
                          choice.application(), choice.displayName(), choice.equals(selected)))
                  .toList();
      return new Loaded(
          text(values.withDrafts(), runner),
          text(values.now(), runner),
          String.join(",", environment.profiles()),
          targets,
          note,
          Request.of(environment),
          all(environment),
          values.rows(),
          environment.request() == null ? null : draftsHref(id),
          null);
    } catch (RuntimeException exception) {
      return Loaded.failed(exception.getMessage());
    }
  }

  /**
   * Properties 대상이 config server 에서 받을 값(운영) 가운데 bluesky-boot 설정. 전체 설정은 Config Properties 편집 화면처럼
   * 값 그대로.
   */
  @GetMapping("/modules/properties")
  @ResponseBody
  public Loaded properties(
      @ModelAttribute ConfigTarget target, @RequestParam(required = false) String runner) {
    try {
      var merged = previewService.merged(target, editService.live(target));
      return new Loaded(
          text(merged, runner),
          null,
          target.profile() == null ? "" : target.profile(),
          List.of(),
          null,
          null,
          new TreeMap<>(merged)
              .entrySet().stream()
                  .map(entry -> entry.getKey() + "=" + entry.getValue() + "\n")
                  .collect(Collectors.joining()),
          List.of(),
          null,
          null);
    } catch (RuntimeException exception) {
      return Loaded.failed(exception.getMessage());
    }
  }

  /** 오른쪽 결과 조각. 잘못 쓴 글 · Runner 오류도 결과 자리에 보인다. */
  @PostMapping("/modules/preview")
  public String preview(
      @RequestParam String text,
      @RequestParam(defaultValue = "") String profiles,
      @RequestParam(required = false) String runner,
      @RequestParam(required = false) String application,
      @RequestParam(required = false) String profile,
      @RequestParam(required = false) String label,
      Model model) {
    String error = null;
    PreviewService.Response response = null;
    try {
      var properties = ConfigEditService.parse(text);
      if (application != null) {
        // 대상을 단 계산: 대상 아래에 깔리는 공통 설정 · Bundle 값을 config server 와 같은 순서로 깐다(대상에 쓴 것이 없어도 보인다)
        var target = new ConfigTarget(application, profile, label);
        properties = new TreeMap<>(previewService.merged(target, properties));
        var isModule = moduleKey(runner);
        properties.keySet().removeIf(key -> !isModule.test(key));
      }
      // 대상이 있으면 쓴 것이 없어도 bluesky-boot 기본값으로 계산한다
      if (!properties.isEmpty() || application != null) {
        response =
            previewService.modules(
                runner,
                Arrays.stream(profiles.split(","))
                    .map(String::strip)
                    .filter(name -> !name.isEmpty())
                    .toList(),
                properties);
      }
    } catch (RuntimeException exception) {
      error = exception.getMessage();
    }
    model.addAttribute("error", error);
    model.addAttribute("response", response);
    return "modulesResult";
  }

  /**
   * bluesky-boot 의 설정만 {@code key=value} 한 줄씩. connection-info 처럼 같은 접두어를 쓰는 다른 라이브러리 설정은 Runner 의
   * metadata 에 없는 갈래라 빠진다(metadata 를 못 읽으면 {@code bluesky-boot.*} 전부).
   */
  /** 모듈 설정만(키 이름 순). */
  private static TreeMap<String, String> live(
      Map<String, String> values, java.util.function.Predicate<String> isModule) {
    var result = new TreeMap<String, String>();
    values.forEach((key, value) -> {
      if (isModule.test(key)) {
        result.put(key, value);
      }
    });
    return result;
  }

  private String text(Map<String, String> values, String runner) {
    var isModule = moduleKey(runner);
    return new TreeMap<>(values)
        .entrySet().stream()
            .filter(entry -> isModule.test(entry.getKey()))
            .map(entry -> entry.getKey() + "=" + entry.getValue() + "\n")
            .collect(Collectors.joining());
  }

  /**
   * Pod 모듈 편집이 다루는 키: Runner 의 metadata 에 있는 bluesky-boot 갈래(metadata 를 못 읽으면 {@code
   * bluesky-boot.*} 전부).
   */
  private java.util.function.Predicate<String> moduleKey(String runner) {
    var branches =
        metadata(runner).properties().stream()
            .map(property -> branch(property.name()))
            .collect(Collectors.toSet());
    return key -> key.startsWith(PREFIX) && (branches.isEmpty() || branches.contains(branch(key)));
  }

  /** {@code bluesky-boot.core.module-names} → {@code core}. */
  private static String branch(String key) {
    return key.substring(PREFIX.length()).split("[.\\[]", 2)[0];
  }
}
