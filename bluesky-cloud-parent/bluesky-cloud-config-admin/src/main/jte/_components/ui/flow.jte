@import io.github.luversof.cloud.config.admin.ConfigTarget
@param int step
@param ConfigTarget target = null
<%-- 설정을 바꿔 앱에 쓰이게 하는 흐름(Properties → 모듈 편집 → Pod)에서 지금 단계. 대상이 있으면 대상을 달고 다른 단계로 간다 --%>
!{var query = target == null ? null : target.query();}
<ol class="flow-steps" aria-label="설정 반영 단계">
	<li aria-current="${step == 1 ? "step" : null}"><a href="${query == null ? "/" : "/edit?" + query}"><b>1</b>Properties</a></li>
	<li aria-current="${step == 2 ? "step" : null}"><a href="${query == null ? "/modules" : "/modules?" + query}"><b>2</b>모듈 편집 · 반영</a></li>
	<li aria-current="${step == 3 ? "step" : null}"><a href="${query == null ? "/refresh" : "/refresh?" + query}"><b>3</b>Pod 에 refresh</a></li>
</ol>
