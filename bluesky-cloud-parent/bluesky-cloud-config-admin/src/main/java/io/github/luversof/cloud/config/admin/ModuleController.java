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
 * Pod Properties 편집: 떠 있는 서비스가 실제로 쓰는 bluesky-boot 설정(앱 jar · 공통 설정 포함)을 불러와 고치고, 모듈 구성이 어떻게 되는지
 * Preview Runner 로 계산해 오른쪽에 보인다. 저장하면 그 서비스 전용 config 대상({앱 이름} / profile / label)의 초안이 된다.
 * Properties 대상을 불러오거나 직접 쓰면 보기만 한다.
 */
@Controller
public class ModuleController {

  private static final String PREFIX = "bluesky-boot.";

  /**
   * 불러온 설정. error 가 있으면 나머지는 비어 있다.
   *
   * @param original 고친 줄(초록 띠)을 가를 기준: 앱이 지금 쓰는 값. 반영 안 한 초안은 text 에만 얹는다. null 이면 text
   * @param target 저장할 서비스 전용 대상의 이름(화면 표시용). 저장할 수 없으면 null
   * @param note 저장할 수 없는 까닭(서비스일 때만)
   */
  public record Loaded(
      String text, String original, String profiles, String target, String note, String error) {
    static Loaded failed(String error) {
      return new Loaded(null, null, null, null, null, error);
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
   * source 는 화면이 열리며 불러올 설정(주소에 남는다). 대상(application)을 달고 오면(예전 모듈 편집 주소) 그 대상의 Config Properties
   * 편집으로 보낸다.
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

  /** Pod Properties 가 다루는 bluesky-boot 설정의 반영 이력(어느 화면에서 반영했든, 최근 것부터). */
  @GetMapping("/modules/history")
  public String history(Model model) {
    model.addAttribute("title", "Pod Properties 반영 이력");
    model.addAttribute("description", "bluesky-boot 설정(" + PREFIX + "로 시작하는 키)의 반영 이력입니다.");
    model.addAttribute("backHref", "/modules");
    model.addAttribute("backLabel", "Pod Properties 로");
    model.addAttribute(
        "history", editService.recentHistory(ConfigAdminController.RECENT_HISTORY, PREFIX));
    model.addAttribute("limit", ConfigAdminController.RECENT_HISTORY);
    return "publishHistory";
  }

  /** 저장: 서비스 전용 대상의 초안으로 두고 바뀐 점을 보여 준다. 대상은 화면이 아니라 서비스의 설정으로 다시 정한다. */
  @PostMapping("/modules/stage")
  public String stage(
      @RequestParam String service,
      @RequestParam String text,
      @RequestParam(required = false) String runner,
      Model model,
      jakarta.servlet.http.HttpServletResponse response) {
    ConfigTarget target;
    try {
      var environment = refreshService.environment(service);
      target = saveTarget(environment);
      var isModule = moduleKey(runner);
      editService.stageOverrides(target, text, live(environment.values(), isModule), isModule);
    } catch (IllegalArgumentException | IllegalStateException exception) {
      response.setStatus(org.springframework.http.HttpStatus.BAD_REQUEST.value());
      return modulesView("service:" + service, text, exception.getMessage(), model);
    }
    return "redirect:/diff?" + target.query();
  }

  /**
   * 서비스가 읽는 전용 대상.
   *
   * @throws IllegalStateException 서비스가 전용 대상을 읽지 않을 때
   */
  private static ConfigTarget saveTarget(RefreshService.ServiceEnvironment environment) {
    if (environment.own() == null) {
      throw new IllegalStateException("이 서비스는 config server 를 쓰지 않아 저장할 곳이 없습니다.");
    }
    if (!environment.readsOwn()) {
      throw new IllegalStateException(
          "이 서비스는 아직 전용 대상("
              + environment.own().application()
              + ")을 읽지 않습니다. 앱의 spring.cloud.config.name 에 앱 이름을 넣고 다시 배포해야 저장할 수 있습니다.");
    }
    return environment.own();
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
   * 떠 있는 서비스가 실제로 쓰는 bluesky-boot 설정. 전용 대상에 반영 안 한 초안이 있으면 그 값을 얹어 이어서 고친다. 저장할 수 있으면 대상 이름을, 없으면
   * 까닭을 함께 준다.
   */
  @GetMapping("/modules/service")
  @ResponseBody
  public Loaded service(@RequestParam String id, @RequestParam(required = false) String runner) {
    try {
      var environment = refreshService.environment(id);
      var isModule = moduleKey(runner);
      var values = live(environment.values(), isModule);
      var original = text(values, runner);
      String target = null;
      String note = null;
      try {
        var own = saveTarget(environment);
        values.putAll(live(editService.afterPublish(own), isModule));
        target = own.displayName();
      } catch (IllegalStateException exception) {
        note = exception.getMessage();
      }
      return new Loaded(
          text(values, runner),
          original,
          String.join(",", environment.profiles()),
          target,
          note,
          null);
    } catch (RuntimeException exception) {
      return Loaded.failed(exception.getMessage());
    }
  }

  /** Properties 대상이 config server 에서 받을 값(운영) 가운데 bluesky-boot 설정. */
  @GetMapping("/modules/properties")
  @ResponseBody
  public Loaded properties(
      @ModelAttribute ConfigTarget target, @RequestParam(required = false) String runner) {
    try {
      return new Loaded(
          text(previewService.merged(target, editService.live(target)), runner),
          null,
          target.profile() == null ? "" : target.profile(),
          null,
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
   * Pod Properties 편집이 다루는 키: Runner 의 metadata 에 있는 bluesky-boot 갈래(metadata 를 못 읽으면 {@code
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
