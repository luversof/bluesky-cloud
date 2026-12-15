<%-- 바뀐 점(diff.jte): 대상 아래에 깔리는 출처(공통 · Bundle · profile 없는 값) 가운데 반영 안 한 초안이 있는 것.
     미리보기 · 바뀐 점은 그 출처를 운영 값으로만 계산하므로 따로 반영해야 하고, 반영하면 결과가 달라질 수 있다.
     Pod 모듈 편집(modules.js)은 같은 글을 스크립트로 그린다 --%>
@import io.github.luversof.cloud.config.admin.TargetSummary
@import java.util.List
@param List<TargetSummary> pending

@if(!pending.isEmpty())
	@template._components.alert(tone = "warning", content = @`
		<span>깔리는 출처에 반영 안 한 초안이 있습니다. 여기 계산은 그 출처의 운영 값 기준이라, 그 초안을 반영하면 결과가 달라질 수 있습니다:
		@for(var item : pending)
			<a class="link mono ml-1" href="/diff?${item.target().query()}" title="${item.target().displayName()} 의 바뀐 점">${item.target().displayName()} (${item.draftCount()})</a>
		@endfor
		</span>
	`)
@endif
