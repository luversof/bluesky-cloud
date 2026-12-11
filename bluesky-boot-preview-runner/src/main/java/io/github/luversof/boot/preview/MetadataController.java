package io.github.luversof.boot.preview;

import java.io.IOException;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.springframework.boot.context.properties.bind.DataObjectPropertyName;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import tools.jackson.databind.json.JsonMapper;

/**
 * 이 Runner 의 bluesky-boot 버전이 아는 설정 키(자동완성용). spring-configuration-metadata.json 에서 읽고, metadata 가
 * 펼치지 않는 {@code modules} · {@code groups} 아래 키를 값 타입의 setter 로 펼친다. 모르는 이름 자리는 {@code *} 다.
 */
@RestController
public class MetadataController {

  /** values 는 고를 수 있는 값(enum · boolean), 없으면 빈 목록. */
  public record Property(String name, String type, String description, List<String> values) {}

  /** 설정으로 쓰지 않는 setter. */
  private static final Set<String> HIDDEN = Set.of("bean-name", "parent");

  private static final Pattern MAP =
      Pattern.compile("java\\.util\\.Map<java\\.lang\\.String,(.+)>");

  private final Collection<Property> properties;

  public MetadataController(JsonMapper jsonMapper) throws IOException {
    this.properties = load(jsonMapper);
  }

  @GetMapping("/metadata")
  public Collection<Property> metadata() {
    return properties;
  }

  private static Collection<Property> load(JsonMapper jsonMapper) throws IOException {
    var documented = new TreeMap<String, Property>();
    var deprecated = new HashSet<String>();
    for (var resource :
        new PathMatchingResourcePatternResolver()
            .getResources("classpath*:META-INF/spring-configuration-metadata.json")) {
      try (var stream = resource.getInputStream()) {
        for (var node : jsonMapper.readTree(stream).path("properties")) {
          var name = node.path("name").asString("");
          if (!name.startsWith("bluesky-boot.")) {
            continue;
          }
          if (node.has("deprecation") || node.path("deprecated").asBoolean(false)) {
            deprecated.add(name);
          } else if (!HIDDEN.contains(name.substring(name.lastIndexOf('.') + 1))) {
            var type = node.path("type").asString("");
            var property =
                new Property(name, type, node.path("description").asString(null), values(type));
            documented.merge(name, property, (a, b) -> a.description() == null ? b : a);
          }
        }
      }
    }
    documented.keySet().removeAll(deprecated);

    var result = new TreeMap<String, Property>();
    for (var property : documented.values()) {
      var map = MAP.matcher(property.type());
      if (!map.matches()) {
        result.put(property.name(), property);
        continue;
      }
      var name = property.name();
      var valueType = map.group(1).startsWith("io.github.luversof.") ? type(map.group(1)) : null;
      if (valueType == null) {
        result.put(
            name + ".*",
            new Property(name + ".*", map.group(1), property.description(), List.of()));
        continue;
      }
      var prefix = name.substring(0, name.lastIndexOf('.'));
      setters(valueType)
          .forEach((key, type) -> {
            var flat = documented.get(prefix + "." + key);
            var description = flat == null ? null : flat.description();
            var suffix = Map.class.isAssignableFrom(type) ? key + ".*" : key;
            for (var base : List.of(prefix, name + ".*")) {
              var full = base + "." + suffix;
              if (!deprecated.contains(full)) {
                result.putIfAbsent(
                    full, new Property(full, type.getTypeName(), description, values(type)));
              }
            }
          });
    }
    return List.copyOf(result.values());
  }

  /** 설정 이름(kebab-case) → setter 가 받는 타입. */
  private static Map<String, Class<?>> setters(Class<?> type) {
    var setters = new TreeMap<String, Class<?>>();
    for (var method : type.getMethods()) {
      if (method.getName().startsWith("set")
          && method.getName().length() > 3
          && method.getParameterCount() == 1
          && !Modifier.isStatic(method.getModifiers())
          && !method.isBridge()
          && !method.isAnnotationPresent(Deprecated.class)) {
        var name = DataObjectPropertyName.toDashedForm(method.getName().substring(3));
        name = name.startsWith("-") ? name.substring(1) : name;
        if (!HIDDEN.contains(name)) {
          setters.put(name, method.getParameterTypes()[0]);
        }
      }
    }
    return setters;
  }

  private static Class<?> type(String name) {
    try {
      return ClassUtils.forName(
          name.replaceAll("<.*", ""), MetadataController.class.getClassLoader());
    } catch (ClassNotFoundException | LinkageError exception) {
      return null;
    }
  }

  private static List<String> values(String typeName) {
    var type = typeName.isEmpty() ? null : type(typeName);
    return type == null ? List.of() : values(type);
  }

  private static List<String> values(Class<?> type) {
    if (type == Boolean.class || type == boolean.class) {
      return List.of("true", "false");
    }
    return type.isEnum()
        ? Stream.of(type.getEnumConstants())
            .map(value -> ((Enum<?>) value).name().toLowerCase(Locale.ROOT).replace('_', '-'))
            .toList()
        : List.of();
  }
}
