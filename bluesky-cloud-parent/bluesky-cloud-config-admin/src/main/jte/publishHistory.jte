@import io.github.luversof.cloud.config.admin.HistoryEntry
@import java.util.List
@param String title
@param String description
@param String backHref
@param String backLabel
@param List<HistoryEntry> history
@param int limit
<%-- 여러 대상을 모은 반영 이력(Config Properties 전체 · Pod 모듈 편집 의 bluesky-boot 설정). 대상 하나의 이력은 history.jte --%>
@template._components.ui.layout(title = title, content = @`
	@template._components.pageHeader(title = title, description = description + " 최근 반영 " + limit + "번까지 보여 줍니다(한 번에 바꾼 키는 묶어서). 대상을 누르면 그 대상의 이력만 볼 수 있습니다.", actions = @`
		<a class="btn btn-sm" href="${backHref}">@template._components.btnIcon(name = "arrow-left")${backLabel}</a>
	`)
	@template._components.card(cssClass = "mb-4", body = @`
	@template._components.ui.rowFilter(table = "#publish-history", label = title + " 검색", placeholder = "반영한 사람, 대상, 키, 전 · 후 값 검색")
	<div class="overflow-x-auto">
		<table class="table table-sm table-fixed min-w-[64rem]" aria-label="${title}" id="publish-history">
			<colgroup><col class="w-40"><col class="w-28"><col class="w-96"><col class="w-1/5"><col><col></colgroup>
			<thead><tr><th>반영 시각</th><th>반영한 사람</th><th>대상</th><th>키</th><th>전</th><th>후</th></tr></thead>
			<tbody>
			@for(var loop : gg.jte.support.ForSupport.of(history))
				!{var entry = loop.get();}
				<tr data-row data-publish-cont="${loop.getIndex() > 0 && entry.samePublish(history.get(loop.getIndex() - 1))}">
					<td class="whitespace-nowrap tabular-nums" data-publish-meta>${entry.publishedAtText()}</td>
					<td data-publish-meta>@if(entry.publishedBy() == null)<span class="hint">(없음)</span>@else${entry.publishedBy()}@endif</td>
					<td class="whitespace-nowrap" data-publish-meta><a class="link mono" href="/history?${entry.target().query()}">${entry.target().displayName()}</a></td>
					<td><code class="mono font-medium">${entry.key()}</code></td>
					<td>@template._components.ui.value(value = entry.beforeValue())</td>
					<td>@template._components.ui.value(value = entry.afterValue())</td>
				</tr>
			@endfor
			<tr data-row-empty hidden><td colspan="6" class="hint">검색한 글자가 들어간 이력이 없습니다.</td></tr>
			@if(history.isEmpty())
				@template._components.emptyState(message = "반영 이력이 없습니다.", colspan = 6)
			@endif
			</tbody>
		</table>
	</div>`)
`)
