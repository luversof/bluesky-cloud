@import io.github.luversof.cloud.config.admin.ConfigTarget
@import io.github.luversof.cloud.config.admin.PropertyEntry
@import java.util.List
@param ConfigTarget target
@param List<PropertyEntry> changes
@param org.springframework.security.web.csrf.CsrfToken csrf
@template._components.ui.layout(title = "바뀐 점 · " + target.displayName(), content = @`
	<%-- 바뀐 점 · 반영은 1(Config Properties) · 2(Pod Properties) 어느 단계에서 저장해도 거치는 곳이라 지금 단계를 칠하지 않는다 --%>
	@template._components.ui.flow(step = 0, target = target)
	@template._components.breadcrumb(items = io.github.luversof.cloud.config.admin.Crumb.of(target, "바뀐 점"))
	@template._components.pageHeader(title = "바뀐 점", description = "초안과 운영 값이 다른 키입니다.", actions = @`
		<a class="btn btn-sm" href="/preview?${target.query()}">@template._components.btnIcon(name = "play")미리보기</a>
		<a class="btn btn-sm" href="/edit?${target.query()}">@template._components.btnIcon(name = "edit")편집으로</a>
	`)
	@template._components.card(cssClass = "mb-4", body = @`<div class="overflow-x-auto">
		<table class="table table-sm" aria-label="바뀐 점">
			<thead><tr><th class="w-20">상태</th><th>키</th><th>전</th><th>후</th></tr></thead>
			<tbody>
			@for(var change : changes)
				<tr>
					<td>@template._components.ui.changeBadge(change = change.change())</td>
					<td><code class="mono font-medium">${change.key()}</code></td>
					<td>@template._components.ui.value(value = change.liveValue(), cssClass = change.liveValue() != null && change.newValue() != null ? "text-error line-through" : "")</td>
					<td>@template._components.ui.value(value = change.newValue(), cssClass = "text-success")</td>
				</tr>
			@endfor
			@if(changes.isEmpty())
				@template._components.emptyState(message = "반영할 변경이 없습니다.", colspan = 4)
			@endif
			</tbody>
		</table>
	</div>`)
	@if(!changes.isEmpty())
		@template._components.card(title = "반영할까요?", body = @`<p class="hint mb-3">${changes.size() + "개 키를 운영 값에 반영합니다. 반영한 뒤에는 refresh 를 요청할 인스턴스를 고르는 화면으로 이동합니다."}</p>
			<form method="post" action="/publish" class="flex flex-wrap items-center gap-2">
				@template._components.ui.targetFields(target = target)
				@template._components.ui.csrf(csrf = csrf)
				<button type="submit" class="btn btn-sm btn-primary">반영</button>
				<button type="submit" class="btn btn-sm btn-error-outline" formaction="/discard">초안 버리기</button>
			</form>
		`)
	@endif
`)
