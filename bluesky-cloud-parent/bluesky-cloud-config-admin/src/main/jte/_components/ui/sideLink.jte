@import io.github.luversof.cloud.config.admin.ConfigTarget
@param String name
@param String current
<%-- 왼쪽 메뉴 한 줄: 그 이름의 profile 없는 설정 편집으로 --%>
<a class="side-link" href="/edit?${new ConfigTarget(name, null, ConfigTarget.DEFAULT_LABEL).query()}" aria-current="${name.equals(current) ? "page" : null}">${name}</a>
