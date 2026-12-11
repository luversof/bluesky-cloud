package io.github.luversof.boot.preview;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.boot.context.properties.ConfigurationPropertiesBean;
import org.springframework.boot.context.properties.bind.DataObjectPropertyName;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.github.luversof.boot.context.BlueskyApplicationContextInitializer;
import io.github.luversof.boot.context.BlueskyBootContextHolder;
import io.github.luversof.boot.core.BlueskyGroupProperties;
import io.github.luversof.boot.core.BlueskyModuleProperties;
import io.github.luversof.boot.core.BlueskyProperties;
import io.github.luversof.boot.core.CoreBaseProperties;
import io.github.luversof.boot.env.ProfileEnvironmentPostProcessor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 받은 설정으로 Spring Boot · bluesky-boot auto-configuration 을 올린 context 를 만들어 BlueskyProperties 빈을
 * 계산하고 버린다.
 *
 * <p>config server 를 부르지 않는다: Config Admin 이 그 앱이 받을 설정을 합쳐 보낸다. {@code {cipher}} 값은 풀지 않은 채 온다.
 */
@RestController
public class PreviewController {

  /** 앱이 받을 설정. properties 는 이미 우선순위대로 합친 값. */
  public record PreviewRequest(List<String> profiles, Map<String, String> properties) {}

  /**
   * @param error context 가 뜨지 못했으면 원인(바인딩 실패 등), 아니면 null
   * @param environment 받은 키마다 placeholder 를 푼 값
   * @param blueskyProperties 빈 이름 → BlueskyProperties · ModuleProperties · GroupProperties
   * @param modules 선언된 모듈마다 합쳐진 값(이름 순). 맨 앞은 모든 모듈이 물려받는 공통 값(이름 null)
   * @param warnings 선언되지 않아 무시되는 모듈 설정
   */
  public record PreviewResponse(
      String blueskyBootVersion,
      String error,
      Map<String, String> environment,
      Map<String, JsonNode> blueskyProperties,
      List<Module> modules,
      List<String> warnings) {}

  /** 모듈 하나(이름 null 이면 공통). groups 는 이 모듈이 든 그룹. */
  public record Module(String name, List<String> groups, List<Setting> values) {}

  /** 모듈이 실제로 쓰는 값 하나. own 은 공통 값과 다르면 true. */
  public record Setting(String prefix, String key, String value, boolean own) {}

  private static final Set<String> NOT_SETTINGS = Set.of("beanName", "parent", "modules", "groups");

  /**
   * 앱처럼 auto-configuration 전부(조건 평가 포함). Spring Cloud 것과 bluesky 의 refresh endpoint 는 뺀다 - 미리보기가
   * Eureka 에 등록되면 안 되고, refresh 는 계산과 상관없다.
   */
  @EnableAutoConfiguration
  static class PreviewApplication {}

  private static final String CLOUD_AUTO_CONFIGURATIONS =
      String.join(
          ",",
          ImportCandidates.load(AutoConfiguration.class, PreviewController.class.getClassLoader())
              .getCandidates()
              .stream()
              .filter(name ->
                  name.startsWith("org.springframework.cloud.")
                      || name.startsWith("io.github.luversof.cloud."))
              .toList());

  private static final String EXCLUDE = "spring.autoconfigure.exclude";

  private final JsonMapper jsonMapper;

  private final String blueskyBootVersion;

  public PreviewController(
      JsonMapper jsonMapper, @Value("${preview.bluesky-boot-version}") String blueskyBootVersion) {
    this.jsonMapper = jsonMapper;
    this.blueskyBootVersion = blueskyBootVersion;
  }

  // shortcut: bluesky-boot keeps the context in static holders (ApplicationContextUtil,
  // BlueskyContextHolder), so previews run one at a time; add runner replicas if this queues.
  @PostMapping("/preview")
  public synchronized PreviewResponse preview(@RequestBody PreviewRequest request) {
    var properties = new LinkedHashMap<String, Object>(request.properties());
    var exclude = properties.get(EXCLUDE);
    var excludes =
        Map.<String, Object>of(
            EXCLUDE,
            exclude == null
                ? CLOUD_AUTO_CONFIGURATIONS
                : exclude + "," + CLOUD_AUTO_CONFIGURATIONS);
    var result = new PreviewResponse[1];
    new WebApplicationContextRunner()
        .withUserConfiguration(PreviewApplication.class)
        .withInitializer(context -> {
          var environment = context.getEnvironment();
          environment.getPropertySources().addFirst(new MapPropertySource("preview", properties));
          environment
              .getPropertySources()
              .addFirst(new MapPropertySource("preview-exclude", excludes));
          if (request.profiles() != null) {
            environment.setActiveProfiles(request.profiles().toArray(String[]::new));
          }
          // what spring.factories does for a real app
          new ProfileEnvironmentPostProcessor()
              .postProcessEnvironment(environment, new SpringApplication());
        })
        .withInitializer(new BlueskyApplicationContextInitializer())
        .run(context -> {
          if (context.getStartupFailure() != null) {
            result[0] =
                new PreviewResponse(
                    blueskyBootVersion,
                    causes(context.getStartupFailure()),
                    Map.of(),
                    Map.of(),
                    List.of(),
                    List.of());
            return;
          }
          result[0] =
              new PreviewResponse(
                  blueskyBootVersion,
                  null,
                  resolved(context, properties),
                  blueskyProperties(context),
                  modules(context),
                  undeclared(context));
        });
    return result[0];
  }

  private Map<String, String> resolved(ApplicationContext context, Map<String, Object> properties) {
    var resolved = new TreeMap<String, String>();
    for (var key : properties.keySet()) {
      try {
        resolved.put(key, context.getEnvironment().getProperty(key));
      } catch (RuntimeException exception) {
        resolved.put(key, "(풀 수 없음: " + exception.getMessage() + ")");
      }
    }
    return resolved;
  }

  private Map<String, JsonNode> blueskyProperties(ApplicationContext context) {
    var beans = new TreeMap<String, Object>();
    beans.putAll(context.getBeansOfType(BlueskyProperties.class));
    beans.putAll(context.getBeansOfType(BlueskyModuleProperties.class));
    beans.putAll(context.getBeansOfType(BlueskyGroupProperties.class));
    var trees = new LinkedHashMap<String, JsonNode>();
    beans.forEach((name, bean) -> trees.put(name, tree(bean)));
    return trees;
  }

  private JsonNode tree(Object bean) {
    try {
      return jsonMapper.valueToTree(bean);
    } catch (RuntimeException exception) {
      return jsonMapper.getNodeFactory().textNode("(JSON 으로 못 바꿈: " + exception.getMessage() + ")");
    }
  }

  /** prefix → 모듈별 properties 빈(prefix 순). */
  private static Map<String, BlueskyModuleProperties<?>> moduleProperties(
      ApplicationContext context) {
    var beans = new TreeMap<String, BlueskyModuleProperties<?>>();
    context
        .getBeansOfType(BlueskyModuleProperties.class)
        .forEach((name, bean) -> {
          var configuration = ConfigurationPropertiesBean.get(context, bean, name);
          beans.put(configuration == null ? name : configuration.getAnnotation().prefix(), bean);
        });
    return beans;
  }

  private List<Module> modules(ApplicationContext context) {
    var beans = moduleProperties(context);
    var common = new LinkedHashMap<String, Map<String, String>>();
    beans.forEach((prefix, bean) -> common.put(prefix, settings(bean.getParent())));
    var modules = new ArrayList<Module>();
    modules.add(new Module(null, List.of(), values(common, common)));
    var groups = context.getBean(CoreBaseProperties.class).getModuleGroups();
    for (var name : new TreeSet<>(BlueskyBootContextHolder.getContext().getModuleNames())) {
      var settings = new LinkedHashMap<String, Map<String, String>>();
      beans.forEach((prefix, bean) -> settings.put(prefix, settings(bean.getModules().get(name))));
      var memberOf =
          groups.entrySet().stream()
              .filter(group -> group.getValue().contains(name))
              .map(Map.Entry::getKey)
              .sorted()
              .toList();
      modules.add(new Module(name, memberOf, values(settings, common)));
    }
    return modules;
  }

  private static List<Setting> values(
      Map<String, Map<String, String>> settings, Map<String, Map<String, String>> common) {
    var values = new ArrayList<Setting>();
    settings.forEach((prefix, map) ->
        map.forEach((key, value) ->
            values.add(
                new Setting(prefix, key, value, !value.equals(common.get(prefix).get(key))))));
    return values;
  }

  /** 값이 정해진 설정만, 설정 파일에 쓰는 이름(kebab-case)으로. */
  private Map<String, String> settings(Object properties) {
    var settings = new TreeMap<String, String>();
    if (properties != null) {
      tree(properties)
          .properties()
          .forEach(field -> {
            if (!NOT_SETTINGS.contains(field.getKey()) && !field.getValue().isNull()) {
              settings.put(
                  DataObjectPropertyName.toDashedForm(field.getKey()), display(field.getValue()));
            }
          });
    }
    return settings;
  }

  private static String display(JsonNode value) {
    if (value.isArray()) {
      return value.valueStream().map(PreviewController::display).collect(Collectors.joining(","));
    }
    return value.isString() ? value.stringValue() : value.toString();
  }

  private static List<String> undeclared(ApplicationContext context) {
    var declared = BlueskyBootContextHolder.getContext().getModuleNames();
    var warnings = new ArrayList<String>();
    moduleProperties(context)
        .forEach((prefix, bean) ->
            bean.getModules().keySet().stream()
                .filter(name -> !declared.contains(name))
                .sorted()
                .forEach(name -> warnings.add(prefix + ".modules." + name)));
    return warnings;
  }

  /** 맨 바깥에서 근본 원인까지 메시지를 한 줄씩. */
  private static String causes(Throwable failure) {
    var lines = new StringBuilder();
    for (var cause = failure; cause != null; cause = cause.getCause()) {
      if (!lines.isEmpty()) {
        lines.append('\n');
      }
      lines.append(cause.getClass().getSimpleName()).append(": ").append(cause.getMessage());
    }
    return lines.toString();
  }
}
