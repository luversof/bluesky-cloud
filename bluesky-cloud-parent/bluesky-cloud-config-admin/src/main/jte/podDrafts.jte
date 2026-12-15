@import io.github.luversof.cloud.config.admin.ModuleController.DraftTarget
@import java.util.List
@param String service
@param String editHref
@param List<DraftTarget> targets
@param int sourceCount
@param String refreshHref
@param String error
<%-- 이 Pod 반영 목록(1 Config Properties 변경의 끝): Pod 모듈 편집에서 초안에 담은 뒤 오는 곳. 서비스가 받는 출처 가운데 반영 안 한 초안이 있는 대상을
     우선순위 순으로 보이고, 대상마다 바뀐 점에서 반영 · 버리면 여기로 돌아온다. 다 반영하면 2 Pod refresh 로 --%>
@template._components.ui.layout(title = "반영 목록 · " + service, content = @`
	@template._components.ui.flow(step = 1)
	@template._components.pageHeader(title = "반영 목록 · " + service, description = "이 서비스가 config server 에서 받는 출처 " + sourceCount + "곳 가운데 반영 안 한 초안이 있는 대상입니다(위가 우선). 초안은 대상마다 따로 반영합니다: 바뀐 점을 보고 반영하거나 버리면 여기로 돌아옵니다.", actions = @`
		<a class="btn btn-sm" href="${editHref}">@template._components.btnIcon(name = "edit")Pod 모듈 편집으로</a>
	`)
	@if(error != null)@template._components.alert(message = error)@endif
	@template._components.card(body = @`<div class="overflow-x-auto">
		<table class="table table-sm" aria-label="반영할 대상">
			<thead><tr><th class="w-14">순서</th><th>대상</th><th class="w-24">초안 변경</th><th class="w-36"></th></tr></thead>
			<tbody>
			@for(var item : gg.jte.support.ForSupport.of(targets))
				<tr data-draft-target="${item.get().name()}">
					<td class="hint">${item.getIndex() + 1}</td>
					<td><span class="mono">${item.get().name()}</span></td>
					<td>${item.get().count()}</td>
					<td><a class="btn btn-sm" href="${item.get().href()}">@template._components.btnIcon(name = "diff")바뀐 점 · 반영</a></td>
				</tr>
			@endfor
			@if(targets.isEmpty())
				@template._components.emptyState(message = "반영할 초안이 없습니다.", colspan = 4)
			@endif
			</tbody>
		</table>
	</div>`)
	@if(error == null)
		@if(targets.isEmpty())
			@template._components.alert(tone = "success", message = "이 서비스가 받는 초안을 모두 반영했습니다. Pod 가 새 값을 읽게 refresh 하세요.", action = @`<a class="btn btn-sm btn-primary" href="${refreshHref}">@template._components.btnIcon(name = "send")Pod refresh 로</a>`)
		@else
			<p class="hint">남은 초안을 모두 반영한 뒤 <a class="link" href="${refreshHref}">Pod refresh</a> 로 넘어갑니다. 반영하지 않은 초안은 refresh 해도 Pod 에 들어가지 않습니다.</p>
		@endif
	@endif
`)
