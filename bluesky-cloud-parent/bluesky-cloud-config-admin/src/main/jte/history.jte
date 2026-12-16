@import io.github.luversof.cloud.config.admin.ConfigTarget
@import io.github.luversof.cloud.config.admin.HistoryEntry
@import java.util.List
@param ConfigTarget target
@param List<HistoryEntry> history
@param int limit
@template._components.ui.layout(title = "반영 이력 · " + target.displayName(), content = @`
	@template._components.breadcrumb(items = io.github.luversof.cloud.config.admin.Crumb.of(target, "반영 이력"))
	@template._components.pageHeader(title = "반영 이력", description = "반영한 키의 반영 전 · 후 값입니다. 최근 것이 위에 오고, 최근 반영 " + limit + "번까지 보여 줍니다(한 번에 바꾼 키는 묶어서).", actions = @`
		<a class="btn btn-sm" href="/refresh?${target.query()}">@template._components.btnIcon(name = "send")refresh 요청</a>
		<a class="btn btn-sm" href="/edit?${target.query()}">@template._components.btnIcon(name = "edit")편집으로</a>
	`)
	@template._components.card(cssClass = "mb-4", body = @`
	@template._components.ui.rowFilter(table = "#publish-history", label = "반영 이력 검색", placeholder = "반영한 사람, 키, 전 · 후 값 검색")
	<div class="overflow-x-auto">
		<table class="table table-sm" aria-label="반영 이력" id="publish-history">
			<thead><tr><th class="w-40">반영 시각</th><th class="w-32">반영한 사람</th><th>키</th><th>전</th><th>후</th></tr></thead>
			<tbody>
			@for(var loop : gg.jte.support.ForSupport.of(history))
				!{var entry = loop.get();}
				<tr data-row data-publish-cont="${loop.getIndex() > 0 && entry.samePublish(history.get(loop.getIndex() - 1))}">
					<td class="whitespace-nowrap tabular-nums" data-publish-meta>${entry.publishedAtText()}</td>
					<td data-published-by data-publish-meta>@if(entry.publishedBy() == null)<span class="hint">(없음)</span>@else${entry.publishedBy()}@endif</td>
					<td><code class="mono font-medium">${entry.key()}</code></td>
					<td>@template._components.ui.value(value = entry.beforeValue())</td>
					<td>@template._components.ui.value(value = entry.afterValue())</td>
				</tr>
			@endfor
			<tr data-row-empty hidden><td colspan="5" class="hint">검색한 글자가 들어간 이력이 없습니다.</td></tr>
			@if(history.isEmpty())
				@template._components.emptyState(message = "반영 이력이 없습니다.", colspan = 5)
			@endif
			</tbody>
		</table>
	</div>`)
`)
