@import io.github.luversof.cloud.config.admin.ConfigDirectory.View
@import io.github.luversof.cloud.config.admin.ConfigTarget
@param View directory
@param String name
@param String error
@param org.springframework.security.web.csrf.CsrfToken csrf
@template._components.ui.layout(title = "Bundle", content = @`
	@template._components.ui.pageHeader(title = "Bundle", description = "여러 앱이 함께 쓰는 설정 묶음입니다. 값은 Bundle 이름으로 열어 편집하고, 앱에는 그 앱 편집 화면의 Bundle 태그로 넣습니다. 쓰는 앱이 없고 값이 없는 Bundle 만 지울 수 있습니다.")
	@if(error != null)
		<div class="alert alert-error mb-4" role="alert"><span class="min-w-0 flex-1">${error}</span></div>
	@endif
	@template._components.ui.card(cssClass = "mb-4 overflow-x-auto", content = @`
		<table class="table table-sm" aria-label="Bundle">
			<thead><tr><th>Bundle</th><th>profile · 키</th><th>포함한 앱</th><th class="text-right">키</th><th class="text-right">초안</th><th></th></tr></thead>
			<tbody>
				@for(var entry : directory.bundles())
					<tr data-bundle="${entry.name()}">
						<td><a class="link font-medium" href="/edit?${new ConfigTarget(entry.name(), null, ConfigTarget.DEFAULT_LABEL).query()}">${entry.name()}</a></td>
						<td>@template._components.ui.profileLinks(entry = entry)</td>
						<td>
							@if(entry.usedBy().isEmpty())
								<span class="hint">아직 없음</span>
							@else
								<span class="flex flex-wrap gap-1">
									@for(var application : entry.usedBy())
										<a class="badge badge-sm hover:underline" href="/edit?${new ConfigTarget(application, null, ConfigTarget.DEFAULT_LABEL).query()}" title="${application} 편집">${application}</a>
									@endfor
								</span>
							@endif
						</td>
						<td class="text-right tabular-nums">${entry.liveCount()}</td>
						<td class="text-right tabular-nums">@if(entry.draftCount() > 0)<span class="badge badge-sm badge-warning">${entry.draftCount()}</span>@else<span class="hint">0</span>@endif</td>
						<td class="text-right">
							@if(entry.usedBy().isEmpty() && entry.liveCount() == 0 && entry.draftCount() == 0)
								<form method="post" action="/bundle-list/remove">
									@template._components.ui.csrf(csrf = csrf)
									<input type="hidden" name="name" value="${entry.name()}">
									<button type="submit" class="btn btn-xs btn-ghost" aria-label="${entry.name()} 지우기">지우기</button>
								</form>
							@else
								<span class="hint" title="쓰는 앱이 없고 값이 없어야 지울 수 있습니다">-</span>
							@endif
						</td>
					</tr>
				@endfor
				@if(directory.bundles().isEmpty())
					@template._components.ui.emptyState(message = "Bundle 이 없습니다. 아래에서 추가하세요.", colspan = 6)
				@endif
			</tbody>
		</table>
	`)
	@template._components.ui.card(title = "Bundle 추가", description = "이름만 정합니다. 값은 추가한 뒤 이름을 눌러 넣습니다. Bundle 은 다른 Bundle 을 포함하지 못합니다.", content = @`
		<form method="post" action="/bundle-list" class="flex flex-wrap items-end gap-3">
			@template._components.ui.csrf(csrf = csrf)
			<label class="form-control">
				<span class="label-text">Bundle 이름</span>
				<input class="input input-sm w-56" name="name" required maxlength="50" value="${name}">
			</label>
			<button type="submit" class="btn btn-sm btn-primary">추가</button>
		</form>
	`)
`)
