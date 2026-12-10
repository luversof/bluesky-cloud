package io.github.luversof.cloud.config.admin;

import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;

/**
 * 설정 이름을 공통 설정(application) · Application · Bundle 로 나눠 묶는다. 첫 화면 · Bundle 화면 · 왼쪽 메뉴가 쓴다.
 *
 * <p>Bundle 은 정의한 이름이고, 나머지 이름(값 · 초안 · Bundle 포함 중 하나라도 있는 것)이 Application 이다.
 */
@Service
public class ConfigDirectory {

  public static final String COMMON = "application";

  private final ConfigEditService editService;

  private final BundleService bundleService;

  public ConfigDirectory(ConfigEditService editService, BundleService bundleService) {
    this.editService = editService;
    this.bundleService = bundleService;
  }

  /**
   * 한 이름.
   *
   * @param targets profile · label 별 키 수
   * @param bundles 이 앱이 포함하는 Bundle, 적용 순서(Application 만)
   * @param usedBy 이 Bundle 을 포함하는 앱(Bundle 만)
   */
  public record Entry(
      String name, List<TargetSummary> targets, List<String> bundles, List<String> usedBy) {

    public int liveCount() {
      return targets.stream().mapToInt(TargetSummary::liveCount).sum();
    }

    public int draftCount() {
      return targets.stream().mapToInt(TargetSummary::draftCount).sum();
    }
  }

  public record View(Entry common, List<Entry> applications, List<Entry> bundles) {

    public boolean isBundle(String name) {
      return bundles.stream().anyMatch(entry -> entry.name().equals(name));
    }

    /** 고르기 목록에 붙이는 " · 키 N · 초안 M", 그 대상에 값도 초안도 없으면 빈 글. */
    public String counts(ConfigTarget target) {
      return Stream.concat(
              Stream.of(common), Stream.concat(bundles.stream(), applications.stream()))
          .flatMap(entry -> entry.targets().stream())
          .filter(summary -> summary.target().equals(target))
          .findFirst()
          .map(summary ->
              " · 키 "
                  + summary.liveCount()
                  + (summary.draftCount() > 0 ? " · 초안 " + summary.draftCount() : ""))
          .orElse("");
    }
  }

  public View load() {
    var targets =
        editService.targets().stream()
            .collect(
                Collectors.groupingBy(
                    summary -> summary.target().application(), TreeMap::new, Collectors.toList()));
    var assignments = bundleService.assignments();
    var definitions = bundleService.definitions();

    var names = new TreeSet<>(targets.keySet());
    names.addAll(assignments.keySet());
    names.remove(COMMON);
    names.removeAll(definitions);

    var applications =
        names.stream()
            .map(name ->
                new Entry(
                    name,
                    targets.getOrDefault(name, List.of()),
                    assignments.getOrDefault(name, List.of()),
                    List.of()))
            .toList();
    var bundles =
        definitions.stream()
            .map(name ->
                new Entry(
                    name,
                    targets.getOrDefault(name, List.of()),
                    List.of(),
                    assignments.entrySet().stream()
                        .filter(assignment -> assignment.getValue().contains(name))
                        .map(assignment -> assignment.getKey())
                        .toList()))
            .toList();
    var common = new Entry(COMMON, targets.getOrDefault(COMMON, List.of()), List.of(), List.of());
    return new View(common, applications, bundles);
  }
}
