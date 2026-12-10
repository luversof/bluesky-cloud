@import io.github.luversof.cloud.config.admin.ConfigDirectory.View
@import io.github.luversof.cloud.config.admin.ConfigDirectory.Entry
@import io.github.luversof.cloud.config.admin.ConfigTarget
@import io.github.luversof.cloud.config.admin.HistoryEntry
@import java.util.ArrayList
@import java.util.List
@param View directory
@param List<HistoryEntry> history
!{var groups = new ArrayList<Entry>(); groups.add(directory.common()); groups.addAll(directory.bundles()); groups.addAll(directory.applications());}
@template._components.ui.layout(title = "Properties", content = @`
	@template._components.ui.pageHeader(title = "Properties", description = "편집할 대상을 고릅니다. 이름을 누르면 profile 없는 값, profile 을 누르면 그 profile 값을 엽니다. 새 이름은 편집 화면 제목의 셀렉트에서 만듭니다.")
	@template._components.ui.card(cssClass = "mb-4 overflow-x-auto", content = @`
		<table class="table table-sm" aria-label="Properties">
			<thead><tr><th>구분</th><th>이름</th><th>profile · 키</th><th class="text-right">키</th><th class="text-right">초안</th></tr></thead>
			<tbody>
				@for(var entry : groups)
					<tr data-entry="${entry.name()}">
						<td class="hint whitespace-nowrap">${entry == directory.common() ? "공통 설정" : directory.isBundle(entry.name()) ? "Bundle" : "Application"}</td>
						<td><a class="link font-medium" href="/edit?${new ConfigTarget(entry.name(), null, ConfigTarget.DEFAULT_LABEL).query()}">${entry.name()}</a></td>
						<td>@template._components.ui.profileLinks(entry = entry)</td>
						<td class="text-right tabular-nums">${entry.liveCount()}</td>
						<td class="text-right tabular-nums">@if(entry.draftCount() > 0)<span class="badge badge-sm badge-warning">${entry.draftCount()}</span>@else<span class="hint">0</span>@endif</td>
					</tr>
				@endfor
			</tbody>
		</table>
	`)
	@template._components.ui.card(title = "전체 반영 이력", description = "모든 대상의 반영 이력입니다. 최근 " + history.size() + "건까지 보입니다. 대상을 누르면 그 대상의 이력만 봅니다.", cssClass = "mb-4 overflow-x-auto", content = @`
		<table class="table table-sm table-fixed min-w-[56rem]" aria-label="전체 반영 이력">
			<colgroup><col class="w-40"><col class="w-28"><col class="w-64"><col class="w-1/5"><col><col></colgroup>
			<thead><tr><th>반영 시각</th><th>반영한 사람</th><th>대상</th><th>키</th><th>전</th><th>후</th></tr></thead>
			<tbody>
			@for(var entry : history)
				<tr>
					<td class="whitespace-nowrap tabular-nums">${entry.publishedAtText()}</td>
					<td>@if(entry.publishedBy() == null)<span class="hint">(없음)</span>@else${entry.publishedBy()}@endif</td>
					<td><a class="link mono" href="/history?${entry.target().query()}">${entry.target().displayName()}</a></td>
					<td><code class="mono font-medium">${entry.key()}</code></td>
					<td>@template._components.ui.value(value = entry.beforeValue())</td>
					<td>@template._components.ui.value(value = entry.afterValue())</td>
				</tr>
			@endfor
			@if(history.isEmpty())
				@template._components.ui.emptyState(message = "반영 이력이 없습니다.", colspan = 6)
			@endif
			</tbody>
		</table>
	`)
`)
