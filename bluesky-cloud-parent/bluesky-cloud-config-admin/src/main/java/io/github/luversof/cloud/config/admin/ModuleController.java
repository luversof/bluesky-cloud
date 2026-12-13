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
 * 모듈 구성 판(모듈 미리보기 화면 · Properties 편집 화면): 편집기에 쓴 bluesky-boot 설정으로 모듈 구성이 어떻게 되는지 Preview Runner 로
 * 계산해 보인다. 저장은 Properties 편집이 한다.
 */
@Controller
public class ModuleController {

  private static final String PREFIX = "bluesky-boot.";

  /** 불러온 설정. error 가 있으면 나머지는 비어 있다. */
  public record Loaded(String text, String profiles, String error) {}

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
   * source 는 화면이 열리며 불러올 설정(주소에 남는다). 대상(application)을 달고 오면 그 대상의 Properties 편집으로 보낸다: 대상의 설정은 그
   * 화면이 같은 모듈 구성 판으로 고친다(예전 모듈 편집 주소).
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
    model.addAttribute("source", source);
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

  /** 떠 있는 서비스가 실제로 쓰는 bluesky-boot 설정. */
  @GetMapping("/modules/service")
  @ResponseBody
  public Loaded service(@RequestParam String id, @RequestParam(required = false) String runner) {
    try {
      var environment = refreshService.environment(id);
      return new Loaded(
          text(environment.values(), runner), String.join(",", environment.profiles()), null);
    } catch (RuntimeException exception) {
      return new Loaded(null, null, exception.getMessage());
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
          target.profile() == null ? "" : target.profile(),
          null);
    } catch (RuntimeException exception) {
      return new Loaded(null, null, exception.getMessage());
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
        // Properties 편집: 대상 아래에 깔리는 공통 설정 · Bundle 값을 config server 와 같은 순서로 깐다(대상에 쓴 것이 없어도 보인다)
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
  private String text(Map<String, String> values, String runner) {
    var isModule = moduleKey(runner);
    return new TreeMap<>(values)
        .entrySet().stream()
            .filter(entry -> isModule.test(entry.getKey()))
            .map(entry -> entry.getKey() + "=" + entry.getValue() + "\n")
            .collect(Collectors.joining());
  }

  /**
   * 모듈 구성 판이 다루는 키: Runner 의 metadata 에 있는 bluesky-boot 갈래(metadata 를 못 읽으면 {@code bluesky-boot.*}
   * 전부).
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
