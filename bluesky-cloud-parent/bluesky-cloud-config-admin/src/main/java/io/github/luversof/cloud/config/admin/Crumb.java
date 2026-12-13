package io.github.luversof.cloud.config.admin;

import java.util.ArrayList;
import java.util.List;

/**
 * 위치 표시 한 칸(_components/breadcrumb, dynamiccrud2 와 같은 모양). href 가 없으면 글자만.
 *
 * @param label 보이는 글자
 * @param href 누르면 갈 주소, 없으면 null
 */
public record Crumb(String label, String href) {

  /** Properties › 대상 [› 지금 화면]. current 가 null 이면 대상 편집 화면이 마지막 칸. */
  public static List<Crumb> of(ConfigTarget target, String current) {
    var crumbs = new ArrayList<Crumb>();
    crumbs.add(new Crumb("Config Properties", "/"));
    crumbs.add(new Crumb(target.displayName(), "/edit?" + target.query()));
    if (current != null) {
      crumbs.add(new Crumb(current, null));
    }
    return crumbs;
  }
}
