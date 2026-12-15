@import io.github.luversof.cloud.config.admin.ConfigDirectory.View
@import io.github.luversof.cloud.config.admin.ConfigTarget
@import java.util.List
@param View directory
@param String error = null
@param org.springframework.security.web.csrf.CsrfToken csrf
@template._components.ui.layout(title = "Config Properties", content = @`
	@template._components.ui.flow(step = 1)
	@template._components.pageHeader(title = "Config Properties", description = "편집할 대상을 고르세요. 이름을 누르면 모든 profile 이 함께 쓰는 값을, profile 을 누르면 그 profile 의 값을 엽니다. Bundle 은 여러 앱이 같이 쓰는 설정 묶음입니다. 앱에 Bundle 을 넣으려면 그 앱의 편집 화면에서 Bundle 태그를 씁니다.", actions = @`
		<button type="button" class="btn btn-sm" data-open-dialog="new-application">@template._components.btnIcon(name = "plus")Application</button>
		<button type="button" class="btn btn-sm" data-open-dialog="new-bundle">@template._components.btnIcon(name = "plus")Bundle</button>
		<a class="btn btn-sm" href="/history/all">@template._components.btnIcon(name = "history")반영 이력</a>
	`)
	@template._components.ui.nameDialog(id = "new-application", title = "새 application", method = "get", action = "/edit", inputName = "application")
	@template._components.ui.nameDialog(id = "new-bundle", title = "새 Bundle", method = "post", action = "/bundle-definitions", submitLabel = "만들기", submitIcon = "plus", csrf = csrf,
		hint = "영문 · 숫자 · . _ - 만 씁니다. 만들면 그 Bundle 편집 화면으로 가서 값을 넣습니다. Bundle 은 다른 Bundle 을 포함하지 못합니다.")
	@if(error != null)
		@template._components.alert(message = error)
	@endif
	@template._components.guide(title = "Config Properties 와 Pod 모듈 편집의 차이", rememberKey = "properties-kinds", content = @`@template._components.propertiesKinds()`)
	@template._components.guide(title = "값은 이렇게 쓰입니다", rememberKey = "properties", content = @`
		<ul>
			<li>앱은 뜰 때 <b>공통 설정</b> → 포함한 <b>Bundle</b>(우선순위 낮은 것부터) → <b>앱 자신</b> 순으로 값을 받고, 같은 키는 나중에 받은 값이 적용됩니다. profile 이 붙은 값은 profile 없는 값보다 항상 우선합니다.</li>
			<li>편집은 초안으로 저장되고, <b>반영</b>해야 운영 값이 됩니다. 떠 있는 앱은 왼쪽 <b>Pod</b> 에서 refresh 를 요청해야 새 값을 씁니다.</li>
			<li>자세한 우선순위 표와 refresh 종류는 <a class="link" href="/guide">가이드</a>를 봅니다.</li>
		</ul>
	`)
	@template._components.card(cssClass = "mb-4", body = @`<div class="overflow-x-auto">
		<div class="flex flex-wrap items-center gap-2 mb-3">
			<select class="input input-sm w-auto h-8 py-0 pr-8" aria-label="구분" data-list-kind>
				<option value="">전체</option>
				<option value="common">공통 설정</option>
				<option value="bundle">Bundle</option>
				<option value="application">Application</option>
			</select>
			<input type="search" class="input input-sm w-56 h-8" placeholder="이름 찾기" aria-label="이름 찾기" data-list-filter>
			<span class="hint" data-list-count></span>
		</div>
		<table class="table table-sm" aria-label="Properties">
			<thead><tr><th>이름</th><th>profile · 키 @template._components.help(text = "profile 별로 지금 쓰이는 키 개수입니다. (없음)은 모든 profile 이 함께 쓰는 기본값입니다. 누르면 그 profile 을 엽니다. 옆의 노란 숫자는 아직 반영하지 않은 초안 개수입니다.", label = "profile 도움말")</th><th>Bundle 관계 @template._components.help(text = "Application 줄은 '받는 Bundle'(채운 태그)을 우선순위가 높은 것부터 보여 줍니다(같은 키는 앞쪽 Bundle 값이 적용). Bundle 줄은 '쓰는 앱'(테두리 태그), 곧 이 Bundle 을 받는 앱을 보여 줍니다. Bundle 을 넣고 빼는 것은 앱 편집 화면의 Bundle 태그에서 합니다.", label = "Bundle 도움말")</th><th class="text-right">키</th><th class="text-right">초안 @template._components.help(text = "편집했지만 아직 반영하지 않은 키 개수입니다. 초안은 반영하기 전까지 앱에 전달되지 않습니다.", label = "초안 도움말", alignEnd = true)</th><th></th></tr></thead>
			<tbody>
				<%-- 편집 화면 application 셀렉트(optgroup)처럼 구분 제목 줄 아래 이름을 들여 쓴다. 받는 순서(우선순위 낮은 것부터) --%>
				@for(var kind : List.of("common", "bundle", "application"))
				!{var entries = switch (kind) { case "common" -> List.of(directory.common()); case "bundle" -> directory.bundles(); default -> directory.applications(); };}
				!{var label = switch (kind) { case "common" -> "공통 설정"; case "bundle" -> "Bundle"; default -> "Application"; };}
				!{var about = switch (kind) { case "common" -> "모든 앱이 받는 값(application)입니다. 우선순위가 가장 낮습니다."; case "bundle" -> "여러 앱이 같이 쓰는 설정 묶음입니다. 공통 설정보다 우선하고 앱 자신의 값보다 낮습니다."; default -> "앱 하나만의 값입니다. 우선순위가 가장 높습니다."; };}
				@if(!entries.isEmpty())
					<tr class="bg-base-200/50" data-group="${kind}">
						<th colspan="6" scope="colgroup" class="font-semibold">
							${label} <span class="hint font-normal tabular-nums ml-1">${entries.size()}</span>
							@template._components.help(text = about, label = label + " 도움말")
						</th>
					</tr>
				@endif
				@for(var entry : entries)
					!{var common = "common".equals(kind); var bundle = "bundle".equals(kind); var links = common ? List.<String>of() : bundle ? entry.usedBy() : entry.bundles().reversed();}
					<tr data-entry="${entry.name()}" data-kind="${kind}">
						<td class="pl-8 whitespace-nowrap"><a class="link font-medium" data-entry-name href="/edit?${new ConfigTarget(entry.name(), null, ConfigTarget.DEFAULT_LABEL).query()}">${entry.name()}</a></td>
						<td>@template._components.ui.profileLinks(entry = entry)</td>
						<td>
							<%-- 같은 칸에 두 방향이 섞이지 않게: 앱 줄은 받는 Bundle(채운 태그), Bundle 줄은 쓰는 앱(테두리 태그) --%>
							@if(!links.isEmpty())
								<span class="flex flex-wrap items-center gap-1">
									<span class="hint text-xs whitespace-nowrap">${bundle ? "쓰는 앱" : "받는 Bundle"}</span>
									@for(var name : links)
										<a class="badge badge-sm hover:underline ${bundle ? "badge-outline" : ""}" href="/edit?${new ConfigTarget(name, null, ConfigTarget.DEFAULT_LABEL).query()}" title="${name} 편집">${name}</a>
									@endfor
								</span>
							@elseif(!common)
								<span class="hint text-xs">${bundle ? "쓰는 앱 없음" : "받는 Bundle 없음"}</span>
							@endif
						</td>
						<td class="text-right tabular-nums">${entry.liveCount()}</td>
						<td class="text-right tabular-nums">@if(entry.draftCount() > 0)<span class="badge badge-sm badge-warning">${entry.draftCount()}</span>@else<span class="hint">0</span>@endif</td>
						<td class="text-right">
							@if(bundle && entry.usedBy().isEmpty() && entry.liveCount() == 0 && entry.draftCount() == 0)
								<form method="post" action="/bundle-definitions/remove">
									@template._components.ui.csrf(csrf = csrf)
									<input type="hidden" name="name" value="${entry.name()}">
									<button type="submit" class="btn btn-sm btn-error-outline" aria-label="${entry.name()} 지우기" title="쓰는 앱이 없고 값이 없는 Bundle 정의를 지웁니다">@template._components.btnIcon(name = "trash")지우기</button>
								</form>
							@endif
						</td>
					</tr>
				@endfor
				@endfor
				<tr data-list-empty hidden><td colspan="6" class="hint">맞는 이름이 없습니다.</td></tr>
			</tbody>
		</table>
	</div>`)
	<script src="/js/properties.js" defer></script>
`)
