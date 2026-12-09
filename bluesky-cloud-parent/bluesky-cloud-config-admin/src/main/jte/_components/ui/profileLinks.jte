@import io.github.luversof.cloud.config.admin.ConfigDirectory.Entry
@param Entry entry
<%-- 이름의 profile(· label)마다 편집 링크와 키 수. 초안이 있으면 표시 --%>
<span class="flex flex-wrap gap-1">
	@for(var summary : entry.targets())
		!{var target = summary.target();}
		<a class="badge badge-sm badge-outline hover:underline" href="/edit?${target.query()}" title="${target.displayName()} · 키 ${summary.liveCount()}개">
			${target.profile() == null ? "(없음)" : target.profile()}@if(!target.label().equals("master"))<span class="hint">&#64;${target.label()}</span>@endif
			<span class="hint tabular-nums">${summary.liveCount()}</span>
			@if(summary.draftCount() > 0)<span class="badge badge-xs badge-warning" title="초안 변경 ${summary.draftCount()}개">${summary.draftCount()}</span>@endif
		</a>
	@endfor
	@if(entry.targets().isEmpty())<span class="hint">값 없음</span>@endif
</span>
