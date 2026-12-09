@import io.github.luversof.cloud.config.admin.ConfigDirectory.View
@import io.github.luversof.cloud.config.admin.ConfigTarget
@param View directory
@template._components.ui.layout(title = "Application", content = @`
	@template._components.ui.pageHeader(title = "Application", description = "config server 에 설정을 요청하는 앱입니다. 앱은 공통 설정(application) 위에 포함한 Bundle 을 순서대로, 그 위에 자기 값을 얹어 받습니다(뒤가 이김).")
	@template._components.ui.card(cssClass = "mb-4 overflow-x-auto", content = @`
		<table class="table table-sm" aria-label="Application">
			<thead><tr><th>application</th><th>profile · 키</th><th>Bundle (적용 순서)</th><th class="text-right">키</th><th class="text-right">초안</th><th><span class="sr-only">동작</span></th></tr></thead>
			<tbody>
				<tr>
					<td><span class="font-medium">${directory.common().name()}</span> <span class="badge badge-sm badge-ghost">공통</span></td>
					<td>@template._components.ui.profileLinks(entry = directory.common())</td>
					<td class="hint">모든 앱이 맨 아래에 받습니다.</td>
					<td class="text-right tabular-nums">${directory.common().liveCount()}</td>
					<td class="text-right tabular-nums">${directory.common().draftCount()}</td>
					<td></td>
				</tr>
				@for(var entry : directory.applications())
					!{var target = new ConfigTarget(entry.name(), null, ConfigTarget.DEFAULT_LABEL);}
					<tr data-application="${entry.name()}">
						<td><a class="link font-medium" href="/edit?${target.query()}">${entry.name()}</a></td>
						<td>@template._components.ui.profileLinks(entry = entry)</td>
						<td>
							@if(entry.bundles().isEmpty())
								<span class="hint">없음</span>
							@else
								<span class="flex flex-wrap items-center gap-1">
									@for(var i = 0; i < entry.bundles().size(); i++)
										@if(i > 0)<span class="hint" aria-hidden="true">→</span>@endif
										<a class="badge badge-sm hover:underline" href="/edit?${new ConfigTarget(entry.bundles().get(i), null, ConfigTarget.DEFAULT_LABEL).query()}">${entry.bundles().get(i)}</a>
									@endfor
								</span>
							@endif
						</td>
						<td class="text-right tabular-nums">${entry.liveCount()}</td>
						<td class="text-right tabular-nums">@if(entry.draftCount() > 0)<span class="badge badge-sm badge-warning">${entry.draftCount()}</span>@else<span class="hint">0</span>@endif</td>
						<td class="text-right"><a class="btn btn-xs btn-ghost" href="/bundles?${target.query()}">Bundle 설정</a></td>
					</tr>
				@endfor
				@if(directory.applications().isEmpty())
					@template._components.ui.emptyState(message = "Application 이 없습니다.", colspan = 6)
				@endif
			</tbody>
		</table>
	`)
	@template._components.ui.card(title = "Application 추가 · 열기", description = "이름과 profile 을 적어 열면 새 키를 추가할 수 있습니다. 저장한 값이 생기면 목록에 나옵니다.", content = @`
		<form method="get" action="/edit" class="flex flex-wrap items-end gap-3">
			<label class="form-control">
				<span class="label-text">application</span>
				<input class="input input-sm w-56" name="application" required maxlength="50">
			</label>
			<label class="form-control">
				<span class="label-text">profile</span>
				<input class="input input-sm w-44" name="profile" maxlength="50" placeholder="비우면 profile 없음">
			</label>
			<label class="form-control">
				<span class="label-text">label</span>
				<input class="input input-sm w-32" name="label" maxlength="50" value="master">
			</label>
			<button type="submit" class="btn btn-sm btn-primary">열기</button>
		</form>
	`)
`)
