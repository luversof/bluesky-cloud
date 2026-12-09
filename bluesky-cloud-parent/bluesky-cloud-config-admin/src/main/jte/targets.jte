@import io.github.luversof.cloud.config.admin.TargetSummary
@import java.util.List
@param List<TargetSummary> targets
@param java.util.Set<String> bundleNames
@template._components.ui.layout(title = "설정 대상", content = @`
	@template._components.ui.pageHeader(title = "설정 대상", description = "config server 가 내려주는 application · profile · label 묶음입니다.")
	@template._components.ui.card(cssClass = "mb-4 overflow-x-auto", content = @`
		<table class="table table-sm" aria-label="설정 대상">
			<thead><tr><th>application</th><th>profile</th><th>label</th><th class="text-right">키</th><th class="text-right">초안 변경</th></tr></thead>
			<tbody>
			@for(var summary : targets)
				<tr>
					<td><a class="link font-medium" href="/edit?${summary.target().query()}">${summary.target().application()}</a>@if(bundleNames.contains(summary.target().application())) <span class="badge badge-sm badge-ghost">Bundle</span>@endif</td>
					<td>@if(summary.target().profile() == null)<span class="hint">(없음)</span>@else<span class="badge badge-sm badge-outline">${summary.target().profile()}</span>@endif</td>
					<td class="mono">${summary.target().label()}</td>
					<td class="text-right tabular-nums">${summary.liveCount()}</td>
					<td class="text-right tabular-nums">@if(summary.draftCount() > 0)<span class="badge badge-sm badge-warning">${summary.draftCount()}</span>@else<span class="hint">0</span>@endif</td>
				</tr>
			@endfor
			@if(targets.isEmpty())
				@template._components.ui.emptyState(message = "저장된 설정이 없습니다.", colspan = 5)
			@endif
			</tbody>
		</table>
	`)
	@template._components.ui.card(title = "대상 열기", description = "목록에 없는 대상도 열어 새 키를 추가할 수 있습니다.", content = @`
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
