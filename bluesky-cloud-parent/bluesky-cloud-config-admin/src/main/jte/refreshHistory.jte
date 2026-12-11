@import io.github.luversof.cloud.config.admin.RefreshHistoryEntry
@import java.util.List
@param List<RefreshHistoryEntry> history
@template._components.ui.layout(title = "refresh 이력", content = @`
	@template._components.ui.pageHeader(title = "refresh 이력", description = "Pod 화면에서 요청한 refresh 의 결과입니다. 인스턴스마다 한 줄이고, 최근 것이 위에 옵니다.", actions = @`
		<a class="btn btn-sm" href="/refresh">Pod 로</a>
	`)
	@template._components.card(cssClass = "mb-4", body = @`
	<div class="flex flex-wrap items-center gap-3 mb-3">
		<input type="search" class="input input-sm w-full max-w-sm" placeholder="서비스, 인스턴스, 요청한 사람, 바뀐 키 검색" autocomplete="off" aria-label="refresh 이력 검색" data-row-filter="#refresh-history" data-row-count-all="{n}건" data-row-count-some="{shown}건 (전체 {n}건 중)">
		<span class="hint" data-row-count="#refresh-history"></span>
	</div>
	<div class="overflow-x-auto">
		<table class="table table-sm" aria-label="refresh 이력" id="refresh-history">
			<thead><tr><th class="w-40">요청 시각</th><th class="w-32">요청한 사람</th><th>종류</th><th>서비스</th><th>인스턴스</th><th class="w-20">결과</th><th>바뀐 키</th></tr></thead>
			<tbody>
			@for(var entry : history)
				<tr data-refresh-history data-row>
					<td class="whitespace-nowrap tabular-nums align-top">${entry.requestedAtText()}</td>
					<td class="align-top">@if(entry.requestedBy() == null)<span class="hint">(없음)</span>@else${entry.requestedBy()}@endif</td>
					<td class="mono align-top">${entry.endpoint()}</td>
					<td class="whitespace-nowrap align-top">${entry.serviceId()}</td>
					<td class="mono align-top">${entry.instanceUri()}</td>
					<td class="align-top">@if(entry.ok())<span class="badge badge-sm badge-success"><span>성공</span></span>@else<span class="badge badge-sm badge-error"><span>실패</span></span>@endif</td>
					<td class="align-top">
						@if(!entry.ok())<span class="text-error text-sm break-all">${entry.error()}</span>
						@elseif(entry.changedKeys().isEmpty())<span class="hint">바뀐 키 없음</span>
						@else<details><summary class="cursor-pointer text-sm">${entry.changedKeys().size()}개</summary><code class="mono text-xs whitespace-pre-line break-all">${String.join("\n", entry.changedKeys())}</code></details>@endif
					</td>
				</tr>
			@endfor
			<tr data-row-empty hidden><td colspan="7" class="hint">검색한 글자가 들어간 이력이 없습니다.</td></tr>
			@if(history.isEmpty())
				@template._components.emptyState(message = "refresh 요청 이력이 없습니다.", colspan = 7)
			@endif
			</tbody>
		</table>
	</div>`)
`)
