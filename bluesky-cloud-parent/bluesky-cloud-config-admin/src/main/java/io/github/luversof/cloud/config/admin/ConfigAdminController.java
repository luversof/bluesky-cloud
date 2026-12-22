package io.github.luversof.cloud.config.admin;

import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import org.springframework.beans.BeanInstantiationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * 대상 목록 → 편집(초안) → 바뀐 점 확인 → 반영 → refresh 보내기 → 이력. 대상은 매 요청 application · profile · label 로 받는다.
 */
@Controller
public class ConfigAdminController {

  /** 반영 이력 화면(Config Properties · Pod 모듈 편집 · 대상 하나)이 보여 주는 최근 반영 횟수. 반영 한 번의 키 줄은 모두 보인다. */
  static final int RECENT_HISTORY = 100;

  private static final JsonMapper PRETTY =
      JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

  private final ConfigEditService service;

  private final RefreshService refreshService;

  private final BundleService bundleService;

  private final PreviewService previewService;

  private final CipherService cipherService;

  private final ConfigDirectory directory;

  private final RefreshHistoryService refreshHistory;

  private final RestartService restartService;

  /** 편집 제목 옆 호출 링크의 Config Server 주소(사람이 브라우저로 연다). */
  private final String configServerUrl;

  public ConfigAdminController(
      ConfigEditService service,
      RefreshService refreshService,
      BundleService bundleService,
      PreviewService previewService,
      CipherService cipherService,
      ConfigDirectory directory,
      RefreshHistoryService refreshHistory,
      RestartService restartService,
      @Value("${config-admin.config-server-url:http://localhost:30101}") String configServerUrl) {
    this.service = service;
    this.refreshService = refreshService;
    this.bundleService = bundleService;
    this.previewService = previewService;
    this.cipherService = cipherService;
    this.directory = directory;
    this.refreshHistory = refreshHistory;
    this.restartService = restartService;
    this.configServerUrl = configServerUrl;
  }

  /** 초안을 반영하면 bluesky-boot properties 가 어떻게 계산되는지. all 이 아니면 bluesky-boot.* 키만 보인다. */
  @GetMapping("/preview")
  public String preview(
      @ModelAttribute ConfigTarget target,
      @RequestParam(required = false) String runner,
      @RequestParam(defaultValue = "false") boolean all,
      Model model) {
    // 앱 jar 의 application.properties 같은 config server 밖 값은 떠 있는 앱에서 읽어 바닥에 깐다
    var appValues = new TreeMap<String, String>();
    String appNote;
    try {
      var environment = refreshService.environment(target.application());
      if (target.profile() == null || environment.profiles().contains(target.profile())) {
        environment
            .values()
            .forEach((key, value) -> {
              if (key.startsWith("bluesky-boot.") && value != null) {
                appValues.put(key, value);
              }
            });
        appNote =
            "앱 안 설정(jar 의 application.properties 등)은 떠 있는 "
                + target.application()
                + " 에서 읽어 깔았습니다.";
      } else {
        appNote =
            "떠 있는 "
                + target.application()
                + " 의 profile("
                + String.join(",", environment.profiles())
                + ")이 달라 앱 안 설정(jar 의 application.properties 등)은 빠졌습니다. 실제와 다를 수 있습니다.";
      }
    } catch (IllegalStateException exception) {
      appNote =
          "앱 안 설정(jar 의 application.properties 등)은 빠졌습니다("
              + exception.getMessage()
              + "). 실제와 다를 수 있습니다.";
    }
    model.addAttribute("target", target);
    model.addAttribute("runners", previewService.runners());
    model.addAttribute("result", previewService.preview(target, runner, appValues));
    model.addAttribute("appNote", appNote);
    model.addAttribute("all", all);
    return "preview";
  }

  /** 첫 화면(Properties): 이름마다 profile · 키 수와 최근 반영 이력. 이름을 누르면 편집으로 간다. */
  @GetMapping("/")
  public String home(Model model) {
    return propertiesView(null, model);
  }

  /** 앱이 값을 받는 길 · 우선순위 · 고치는 순서 설명. */
  @GetMapping("/guide")
  public String guide() {
    return "guide";
  }

  /** Bundle 정의를 만들고 그 Bundle 편집 화면으로 간다(값은 거기서 넣는다). */
  @PostMapping("/bundle-definitions")
  public String defineBundle(@RequestParam String name, Model model, HttpServletResponse response) {
    try {
      bundleService.define(name);
    } catch (IllegalArgumentException exception) {
      response.setStatus(HttpStatus.BAD_REQUEST.value());
      return propertiesView(exception.getMessage(), model);
    }
    return redirect("/edit", new ConfigTarget(name, null, ConfigTarget.DEFAULT_LABEL));
  }

  @PostMapping("/bundle-definitions/remove")
  public String removeBundle(@RequestParam String name, Model model, HttpServletResponse response) {
    try {
      bundleService.remove(name);
    } catch (IllegalArgumentException exception) {
      response.setStatus(HttpStatus.BAD_REQUEST.value());
      return propertiesView(exception.getMessage(), model);
    }
    return "redirect:/";
  }

  /** 앱이 포함하는 Bundle 목록(한 줄에 하나, 순서대로). profile · label 과 상관없이 앱 단위로 바로 적용된다. */
  @PostMapping("/bundles")
  public String saveBundles(
      @ModelAttribute ConfigTarget target,
      @RequestParam String text,
      @AuthenticationPrincipal OAuth2User user,
      Model model,
      HttpServletResponse response) {
    try {
      bundleService.save(target.application(), text, SecurityConfig.loginOf(user));
    } catch (IllegalArgumentException exception) {
      response.setStatus(HttpStatus.BAD_REQUEST.value());
      return editView(target, service.text(target), exception.getMessage(), model);
    }
    return redirect("/edit", target) + "&bundlesSaved=true";
  }

  /** 평문을 앱이 직접 푸는 {text} 값으로 바꿔 보인다. 평문은 저장하지도 다시 보이지도 않는다. */
  @PostMapping("/encrypt")
  public String encrypt(
      @ModelAttribute ConfigTarget target, @RequestParam String plain, Model model) {
    var view = editView(target, service.text(target), null, model);
    model.addAttribute("encrypted", cipherService.encrypt(plain));
    return view;
  }

  /** decrypt 면 {cipher} 값을 풀어 textarea 밖에 읽기 전용으로 보인다(textarea 는 늘 암호문). */
  @GetMapping("/edit")
  public String edit(
      @ModelAttribute ConfigTarget target,
      @RequestParam(defaultValue = "false") boolean decrypt,
      @RequestParam(defaultValue = "false") boolean bundlesSaved,
      Model model) {
    var view = editView(target, service.text(target), null, model);
    model.addAttribute("bundlesSaved", bundlesSaved);
    model.addAttribute(
        "decrypted", decrypt ? cipherService.decrypt(service.afterPublish(target)) : null);
    return view;
  }

  /** 편집한 전체 설정을 초안으로 두고 바뀐 점을 보여 준다. 읽을 수 없는 글이면 고친 내용을 그대로 두고 편집 화면을 다시 낸다. */
  @PostMapping("/stage")
  public String stage(
      @ModelAttribute ConfigTarget target,
      @RequestParam String text,
      @RequestParam(required = false) String opened,
      Model model,
      HttpServletResponse response) {
    try {
      ConfigEditService.checkOpened(service.text(target), opened);
      service.stageText(target, text);
    } catch (IllegalArgumentException exception) {
      response.setStatus(HttpStatus.BAD_REQUEST.value());
      var view = editView(target, text, exception.getMessage(), model);
      // 글이 처음 연 화면의 것이므로 지문도 그대로 둔다(새 지문을 주면 다시 누를 때 막히지 않는다)
      model.addAttribute("opened", opened);
      return view;
    }
    return redirect("/diff", target);
  }

  /** 초안 버리기. 이 Pod 반영 목록에서 왔으면(pod) 그리로 돌아간다. */
  @PostMapping("/discard")
  public String discard(
      @ModelAttribute ConfigTarget target,
      @RequestParam(name = "service", required = false) String pod) {
    service.discard(target);
    return pod == null || pod.isBlank()
        ? redirect("/edit", target)
        : "redirect:" + ModuleController.draftsHref(pod);
  }

  /** 바뀐 점. 이 Pod 반영 목록에서 왔으면(pod) 그 목록으로 돌아가는 길을 보이고, 반영 · 버린 뒤 그리로 돌아간다. */
  @GetMapping("/diff")
  public String diff(
      @ModelAttribute ConfigTarget target,
      @RequestParam(name = "service", required = false) String pod,
      Model model) {
    model.addAttribute("target", target);
    model.addAttribute("service", pod == null || pod.isBlank() ? null : pod);
    model.addAttribute("changes", service.changes(target));
    model.addAttribute(
        "pending",
        previewService.draftTargets(previewService.sources(target)).stream()
            .filter(summary -> !summary.target().equals(target))
            .toList());
    return "diff";
  }

  /** 반영. 이 Pod 반영 목록에서 왔으면(pod) 남은 대상을 이어 반영하도록 그리로, 아니면 그 대상을 받는 Pod 의 refresh 로 간다. */
  @PostMapping("/publish")
  public String publish(
      @ModelAttribute ConfigTarget target,
      @RequestParam(name = "service", required = false) String pod,
      @AuthenticationPrincipal OAuth2User user) {
    service.publish(target, SecurityConfig.loginOf(user));
    return pod == null || pod.isBlank()
        ? redirect("/refresh", target)
        : "redirect:" + ModuleController.draftsHref(pod);
  }

  /** 왼쪽 Pod 메뉴: 인스턴스를 보고 refresh 를 보낸다. */
  @GetMapping(value = "/refresh", params = "!application")
  public String pods(
      @RequestParam(name = "instance", required = false) Set<String> instances,
      @RequestParam(defaultValue = "false") boolean read,
      // 없으면 설정 조회 결과로 고른다(RefreshService.Mode.suggest)
      @RequestParam(required = false) RefreshService.Mode mode,
      Model model) {
    return pick(instances, read, mode, model);
  }

  /** 고른 인스턴스가 열어 둔 actuator 엔드포인트(화면이 칩을 고를 때 묻는다). */
  @GetMapping("/refresh/endpoints")
  @ResponseBody
  public List<RefreshService.Endpoints> endpoints(
      @RequestParam(name = "instance") Set<String> instances) {
    return refreshService.endpoints(instances);
  }

  /** 설정 조회의 원본 데이터(JSON, 비밀값은 가림)를 새 탭에 보인다. */
  @GetMapping("/refresh/raw")
  @ResponseBody
  public ResponseEntity<String> raw(
      @RequestParam String instance, @RequestParam RefreshService.Raw source) {
    try {
      return refreshService
          .raw(instance, source)
          .map(body ->
              ResponseEntity.ok()
                  .contentType(MediaType.APPLICATION_JSON)
                  .body(PRETTY.writeValueAsString(body)))
          .orElseGet(() -> text(HttpStatus.NOT_FOUND, "지금 떠 있지 않은 인스턴스입니다. Pod 화면에서 다시 골라 주세요."));
    } catch (Exception exception) {
      return text(HttpStatus.BAD_GATEWAY, "원본 데이터를 읽지 못했습니다: " + exception.getMessage());
    }
  }

  private static ResponseEntity<String> text(HttpStatus status, String message) {
    return ResponseEntity.status(status)
        .contentType(new MediaType("text", "plain", java.nio.charset.StandardCharsets.UTF_8))
        .body(message);
  }

  /** action=read 면 refresh 없이 설정만 읽는다(화면은 읽은 뒤에만 보내기를 연다). 그 밖(send)이면 보낸다. */
  @PostMapping("/refresh")
  public String sendPodRefresh(
      @RequestParam(name = "instance", required = false) Set<String> instances,
      @RequestParam(name = "send", required = false) Set<String> sendTo,
      // 고른 인스턴스에 refresh 엔드포인트가 하나도 없으면 화면이 mode 를 보내지 않는다(설정 조회는 mode 를 쓰지 않음)
      @RequestParam(defaultValue = "BLUESKY") RefreshService.Mode mode,
      @RequestParam(required = false) String action,
      @AuthenticationPrincipal OAuth2User user,
      Model model) {
    return sendOrRead(instances, sendTo, mode, action, user, model);
  }

  /** 서비스를 rolling restart 한다. 요청만 하고 바로 답하고, 화면(js/services.js)이 아래 GET 으로 끝났는지 묻는다. */
  @PostMapping("/services/restart")
  @ResponseBody
  public RestartService.Progress restart(
      @RequestParam String service, @AuthenticationPrincipal OAuth2User user) {
    var progress = restartService.restart(service);
    if (progress.deployment() != null) {
      refreshHistory.recordRestart(service, progress, SecurityConfig.loginOf(user));
    }
    return progress;
  }

  @GetMapping("/services/restart")
  @ResponseBody
  public RestartService.Progress restartProgress(@RequestParam String service) {
    return restartService.progress(service);
  }

  /**
   * 서비스 현황: 서비스마다 인스턴스 수 · 상태 · 빌드 · refresh 할 곳을 한 줄로. 줄을 누르면 그 서비스를 고른 Pod 화면으로 간다. 다른 namespace
   * 는 Pod 만 보인다.
   */
  @GetMapping("/services")
  public String services(
      @RequestParam(defaultValue = RefreshService.APP_NAMESPACE) String namespace, Model model) {
    var pods = refreshService.podsByNamespace();
    // Pod 가 모두 없어진 namespace 의 옛 주소는 우리 앱으로
    var chosen = pods.containsKey(namespace) ? namespace : RefreshService.APP_NAMESPACE;
    var apps = RefreshService.APP_NAMESPACE.equals(chosen);
    model.addAttribute("namespaces", List.copyOf(pods.keySet()));
    model.addAttribute("namespace", chosen);
    // 앱 표는 actuator 까지 읽어 느리므로 그 namespace 를 볼 때만 만든다
    model.addAttribute("summaries", apps ? refreshService.summaries() : null);
    model.addAttribute("pods", apps ? null : pods.get(chosen));
    return "services";
  }

  /** Pod 화면에서 보낸 refresh 요청의 결과(인스턴스마다 한 줄, 최근 것부터). */
  @GetMapping("/refresh/history")
  public String refreshHistory(Model model) {
    model.addAttribute("history", refreshHistory.recent());
    return "refreshHistory";
  }

  /** 반영 뒤: 그 대상을 받는 인스턴스를 미리 고르고 설정 조회까지 한 Pod 화면으로 보낸다. Bundle 이면 그 Bundle 을 포함하는 앱을 받는 인스턴스다. */
  @GetMapping("/refresh")
  public String refresh(@ModelAttribute ConfigTarget target, RedirectAttributes redirect) {
    var names = new java.util.HashSet<>(Set.of(target.application()));
    directory.load().bundles().stream()
        .filter(entry -> entry.name().equals(target.application()))
        .forEach(entry -> names.addAll(entry.usedBy()));
    var keys = refreshService.usersOf(names, target.profile(), target.label());
    redirect.addFlashAttribute(
        "notice",
        keys.isEmpty()
            ? target.displayName() + " 를 받는 인스턴스를 찾지 못했습니다. 직접 골라 주세요."
            : target.displayName()
                + " 를 받는 인스턴스 "
                + keys.size()
                + "곳을 골라 설정을 조회했습니다. 바뀔 값을 확인하세요.");
    var query = new StringBuilder();
    keys.forEach(key ->
        query
            .append(query.isEmpty() ? "?" : "&")
            .append("instance=")
            .append(java.net.URLEncoder.encode(key, java.nio.charset.StandardCharsets.UTF_8)));
    return "redirect:/refresh" + query + (keys.isEmpty() ? "" : "&read=true");
  }

  /**
   * 고른 인스턴스 · 설정 조회는 주소(instance · read · mode)에 남아, 주소로 열어도 같은 화면이 나온다. Pod 가 바뀌어 없어진 인스턴스는 같은
   * 서비스의 지금 인스턴스로 바꾼다.
   */
  private String pick(Set<String> instances, boolean read, RefreshService.Mode mode, Model model) {
    var keys = refreshService.resolve(instances == null ? Set.of() : instances);
    model.addAttribute("chosen", List.copyOf(keys));
    return refreshView(
        null, read && !keys.isEmpty() ? refreshService.read(keys) : null, mode, model);
  }

  private String sendOrRead(
      Set<String> instances,
      Set<String> sendTo,
      RefreshService.Mode mode,
      String action,
      OAuth2User user,
      Model model) {
    var keys = instances == null ? Set.<String>of() : instances;
    if ("read".equals(action)) {
      // 조회는 주소로 돌려보내 새로 고침 · 주소 공유에도 같은 조회가 나온다. 방식은 새 조회 결과로 다시 고른다
      var query = new StringBuilder();
      keys.forEach(key ->
          query
              .append("instance=")
              .append(java.net.URLEncoder.encode(key, java.nio.charset.StandardCharsets.UTF_8))
              .append('&'));
      return "redirect:/refresh?" + query + "read=true";
    }
    // 보낸 뒤 다시 읽어 refresh 하고도 남은 차이(앞선 출처가 이기는 키 등)를 바로 보인다
    // 설정 조회 결과에서 체크한 곳에만 보낸다(고른 인스턴스 밖의 값은 버린다)
    var picked =
        sendTo == null
            ? Set.<String>of()
            : sendTo.stream()
                .filter(keys::contains)
                .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new));
    var results = refreshService.send(picked, mode);
    refreshHistory.record(results, mode, SecurityConfig.loginOf(user));
    return refreshView(results, refreshService.read(keys), mode, model);
  }

  /** Config Properties 의 모든 대상 반영 이력(최근 것부터). */
  @GetMapping("/history/all")
  public String allHistory(Model model) {
    model.addAttribute("title", "Config Properties 반영 이력");
    model.addAttribute("description", "모든 대상의 반영 이력입니다.");
    model.addAttribute("backHref", "/");
    model.addAttribute("backLabel", "Config Properties 로");
    model.addAttribute("history", service.recentHistory(RECENT_HISTORY));
    model.addAttribute("limit", RECENT_HISTORY);
    return "publishHistory";
  }

  @GetMapping("/history")
  public String history(@ModelAttribute ConfigTarget target, Model model) {
    model.addAttribute("target", target);
    model.addAttribute("history", service.history(target, RECENT_HISTORY));
    model.addAttribute("limit", RECENT_HISTORY);
    return "history";
  }

  /** 입력 검사 실패(ConfigTarget 생성자에서 나면 BeanInstantiationException 으로 감싸진다). */
  @ExceptionHandler({IllegalArgumentException.class, BeanInstantiationException.class})
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  public String badRequest(Exception exception, Model model) {
    var cause =
        exception instanceof BeanInstantiationException wrapped && wrapped.getCause() != null
            ? wrapped.getCause()
            : exception;
    model.addAttribute("message", cause.getMessage());
    return "badRequest";
  }

  private String refreshView(
      List<RefreshService.Result> results,
      List<RefreshService.Snapshot> snapshots,
      RefreshService.Mode mode,
      Model model) {
    model.addAttribute("instances", refreshService.instances());
    model.addAttribute("results", results);
    model.addAttribute("snapshots", snapshots);
    // 고른 인스턴스의 상황(health · 빌드 · 떠 있는 시간) - 설정 조회 칸에 같이 보인다
    model.addAttribute(
        "statuses",
        snapshots == null
            ? java.util.Map.of()
            : refreshService.statuses(
                snapshots.stream()
                    .map(snapshot -> snapshot.instance().key())
                    .collect(java.util.stream.Collectors.toSet())));
    // 방식을 고르지 않았으면 바뀔 키로 고르고 까닭을 보인다
    var changing = RefreshService.changingKeys(snapshots);
    var suggested = RefreshService.Mode.suggest(snapshots);
    model.addAttribute("mode", mode == null ? suggested : mode);
    model.addAttribute("suggestedMode", suggested);
    model.addAttribute(
        "modeReason", mode != null || changing.isEmpty() ? null : modeReason(changing));
    return "refresh";
  }

  private static String modeReason(java.util.SortedSet<String> changing) {
    var outside =
        changing.stream().filter(key -> !key.startsWith(RefreshService.BLUESKY_PREFIX)).toList();
    return outside.isEmpty()
        ? "바뀔 값이 모두 bluesky-boot 모듈 설정이라 blueskyRefresh 를 골랐습니다."
        : "bluesky-boot 모듈 설정 밖의 키 "
            + outside.size()
            + "개("
            + String.join(", ", outside.subList(0, Math.min(3, outside.size())))
            + (outside.size() > 3 ? " …" : "")
            + ")가 바뀌어 refresh 를 골랐습니다.";
  }

  private String editView(ConfigTarget target, String text, String error, Model model) {
    model.addAttribute("target", target);
    model.addAttribute("text", text);
    // 편집기가 이 운영 값과 다른 줄(새로 쓰거나 고친 줄)을 칠한다(js/editor-lines.js)
    model.addAttribute("original", ConfigEditService.lines(service.live(target)));
    model.addAttribute("opened", ConfigEditService.fingerprint(service.text(target)));
    model.addAttribute("error", error);
    model.addAttribute("changeCount", service.changes(target).size());
    model.addAttribute("configServerUrl", configServerUrl);
    model.addAttribute("bundles", bundleService.bundles(target.application()));
    model.addAttribute("layers", previewService.layers(target));
    model.addAttribute("bundleHistory", bundleService.history(target.application()));
    model.addAttribute("directory", directory.load());
    // 지금 대상은 아직 저장 전인 새 profile · label 이어도 고르기 목록에 있어야 한다
    var targets =
        Stream.concat(service.targets().stream().map(TargetSummary::target), Stream.of(target))
            .toList();
    model.addAttribute(
        "profiles",
        targets.stream()
            .map(ConfigTarget::profile)
            .filter(p -> p != null)
            .distinct()
            .sorted()
            .toList());
    model.addAttribute(
        "labels", targets.stream().map(ConfigTarget::label).distinct().sorted().toList());
    model.addAttribute("decrypted", null);
    return "edit";
  }

  private String propertiesView(String error, Model model) {
    model.addAttribute("directory", directory.load());
    model.addAttribute("error", error);
    return "properties";
  }

  private static String redirect(String path, ConfigTarget target) {
    return "redirect:" + path + "?" + target.query();
  }
}
