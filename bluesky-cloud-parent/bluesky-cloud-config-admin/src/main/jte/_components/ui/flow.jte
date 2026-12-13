@import io.github.luversof.cloud.config.admin.ConfigTarget
@param int step
@param ConfigTarget target = null
<%-- step 0: 어느 단계도 칠하지 않는다(바뀐 점 화면). 설정을 바꿔 앱에 쓰이게 하는 흐름(Config Properties 편집 → Pod Properties 편집 → Pod refresh)에서 지금 단계. 대상이 있으면 대상을 달고 다른 단계로 간다 --%>
!{var query = target == null ? null : target.query();}
<ol class="flow-steps" aria-label="설정 반영 단계">
	<li aria-current="${step == 1 ? "step" : null}"><a href="${query == null ? "/" : "/edit?" + query}"><b>1</b>Config Properties 편집</a></li>
	<li aria-current="${step == 2 ? "step" : null}"><a href="/modules"><b>2</b>Pod Properties 편집</a></li>
	<li aria-current="${step == 3 ? "step" : null}"><a href="${query == null ? "/refresh" : "/refresh?" + query}"><b>3</b>Pod refresh</a></li>
</ol>
