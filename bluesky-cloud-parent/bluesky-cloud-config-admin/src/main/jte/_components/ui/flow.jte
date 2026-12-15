@import io.github.luversof.cloud.config.admin.ConfigTarget
@param int step
@param ConfigTarget target = null
<%-- 설정을 바꿔 앱에 쓰이게 하는 흐름에서 지금 단계. 좌측 메뉴의 번호와 같다:
     1 Config Properties 변경(편집 · 바뀐 점 · 반영, 또는 그 아래 Pod 모듈 편집에서 초안을 만들어 반영 목록에서 반영) → 2 Pod refresh.
     대상이 있으면 대상을 달고 다른 단계로 간다 --%>
!{var query = target == null ? null : target.query();}
<ol class="flow-steps" aria-label="설정 반영 단계">
	<li aria-current="${step == 1 ? "step" : null}"><a href="${query == null ? "/" : "/edit?" + query}" title="Config Properties(또는 그 아래 Pod 모듈 편집)에서 고쳐 초안을 만들고, 바뀐 점을 보고 대상마다 반영합니다"><b>1</b>Config Properties 변경 <span class="font-normal">(또는 Pod 모듈 편집)</span></a></li>
	<li aria-current="${step == 2 ? "step" : null}"><a href="${query == null ? "/refresh" : "/refresh?" + query}" title="반영한 값을 Pod 가 다시 읽게 합니다"><b>2</b>Pod refresh</a></li>
</ol>
