@import io.github.luversof.cloud.config.admin.RefreshService.ServiceSummary
@import java.util.List
<%-- summaries: 우리 앱의 namespace 일 때, pods: 그 밖의 namespace 일 때. 나머지 하나는 null --%>
@param List<ServiceSummary> summaries
@param List<io.github.luversof.cloud.config.admin.PodRow> pods
@param List<String> namespaces
@param String namespace
@param org.springframework.security.web.csrf.CsrfToken csrf
<%-- 서비스 현황: 서비스마다 한 줄. 서비스 이름을 누르면 그 서비스 인스턴스를 모두 고르고 설정까지 조회한 Pod 화면으로 간다 --%>
@template._components.ui.layout(title = "서비스 현황", content = @`
	@template._components.pageHeader(title = "서비스 현황", description = "k8s 에 떠 있는 서비스(Pod 라벨 app)마다 인스턴스 수, 상태, 빌드, refresh 하면 바뀔 값이 있는 곳을 보여 줍니다. 서비스를 누르면 그 서비스의 인스턴스를 모두 고른 Pod 화면으로 갑니다. DB 연결처럼 앱이 뜰 때 한 번만 읽는 설정은 refresh 로 바뀌지 않아 재시작해야 합니다.", actions = @`
		<a class="btn btn-sm" href="/refresh/history">@template._components.btnIcon(name = "history")재시작 이력</a>
		<a class="btn btn-sm" href="/services?namespace=${namespace}">@template._components.btnIcon(name = "reset")다시 읽기</a>
	`)
	@template._components.card(cssClass = "mb-4", body = @`
	<form method="get" action="/services" class="mb-3">
		<label class="flex items-center gap-2 text-sm">네임스페이스
			<select class="input input-sm w-auto h-8 py-0 pr-8" name="namespace" autocomplete="off" data-namespace>
				@for(var each : namespaces)<option value="${each}" selected="${each.equals(namespace)}">${each}</option>@endfor
			</select></label>
	</form>
	@if(summaries != null)
	!{var needRefresh = summaries.stream().filter(summary -> summary.pending() > 0).count();}
	!{var instanceCount = summaries.stream().mapToInt(summary -> summary.keys().size()).sum();}
	<p class="text-sm mb-3">서비스 ${summaries.size()}개 · 인스턴스 ${instanceCount}개 · @if(needRefresh == 0)refresh 할 서비스 없음@else<span class="text-warning font-medium">refresh 할 서비스 ${needRefresh}개</span>@endif</p>
	@template._components.ui.rowFilter(table = "#service-summary", label = "서비스 검색", placeholder = "서비스 이름, 빌드 검색")
	<div class="overflow-x-auto">
		<table class="table table-sm" aria-label="서비스 현황" id="service-summary">
			<thead class="whitespace-nowrap"><tr><th>서비스</th><th class="text-right">인스턴스</th><th>상태</th><th>빌드</th><th title="가장 최근에 뜬 인스턴스가 떠 있는 시간">최근 시작</th><th>refresh</th><th title="새 Pod 를 먼저 띄우고 준비되면 옛 Pod 를 내립니다(kubectl rollout restart 와 같음)">재시작</th></tr></thead>
			<tbody>
			@for(var summary : summaries)
				!{var podUrl = "/refresh?" + String.join("&", summary.keys().stream().map(key -> "instance=" + java.net.URLEncoder.encode(key, java.nio.charset.StandardCharsets.UTF_8)).toList()) + "&read=true";}
				<tr data-row data-service-row="${summary.serviceId()}">
					<td class="align-top whitespace-nowrap"><a class="link link-hover font-medium" href="${podUrl}" title="이 서비스의 인스턴스를 모두 고른 Pod 화면으로">${summary.serviceId()}</a></td>
					<td class="align-top text-right tabular-nums">${summary.keys().size()}</td>
					<td class="align-top whitespace-nowrap">@if(summary.notUp() == 0)<span class="badge badge-sm badge-success"><span>모두 UP</span></span>@else<span class="badge badge-sm badge-error" title="Pod 가 Ready 가 아니거나 health 가 UP 이 아니거나 상황을 읽지 못한 인스턴스"><span>${summary.notUp()}곳 이상</span></span>@endif</td>
					<td class="align-top">
						@if(summary.builds().isEmpty())<span class="hint">(모름)</span>
						@else<span class="mono text-xs whitespace-nowrap">${String.join(", ", summary.builds())}</span>@if(summary.builds().size() > 1) <span class="badge badge-sm badge-warning" title="같은 서비스인데 인스턴스마다 빌드가 다릅니다. 배포가 끝나지 않았을 수 있습니다"><span>${summary.builds().size()}가지 섞임</span></span>@endif@endif
					</td>
					<td class="align-top whitespace-nowrap">@if(summary.youngest() == null)<span class="hint">(모름)</span>@else${summary.youngest()}@endif</td>
					<td class="align-top whitespace-nowrap">
						@if(summary.pending() > 0)<span class="badge badge-sm badge-warning"><span>바뀔 값 있음 ${summary.pending()}곳</span></span>@endif
						@if(summary.unknown() > 0)<span class="hint" title="설정이나 config server 를 읽지 못한 인스턴스">확인 못 함 ${summary.unknown()}곳</span>@endif
						@if(summary.noConfigServer() == summary.keys().size())<span class="hint" title="config server 를 쓰지 않는 서비스라 refresh 해도 config server 값은 들어오지 않습니다">안 씀</span>
						@elseif(summary.pending() == 0 && summary.unknown() == 0)<span class="hint">최신</span>@endif
					</td>
					<td class="align-top">
						<form method="post" action="/services/restart">
							@template._components.ui.csrf(csrf = csrf)
							<input type="hidden" name="service" value="${summary.serviceId()}">
							<button type="submit" class="btn btn-xs whitespace-nowrap" data-confirm="${summary.serviceId()} 의 인스턴스 ${summary.keys().size()}개를 모두 재시작할까요? 새 Pod 로 바뀌는 동안 잠깐 호출이 실패할 수 있습니다." aria-label="${summary.serviceId()} 재시작">재시작</button>
						</form>
					</td>
				</tr>
				<%-- 재시작 진행 상태(js/services.js). 누른 단추 바로 아래로 눈이 가게 오른쪽에 붙인다 --%>
				<tr hidden><td colspan="7" class="text-right" role="status" data-restart-status></td></tr>
			@endfor
			<tr data-row-empty hidden><td colspan="7" class="hint">검색한 글자가 들어간 서비스가 없습니다.</td></tr>
			@if(summaries.isEmpty())
				@template._components.emptyState(message = "k8s 에 떠 있는 서비스가 없습니다.", colspan = 7)
			@endif
			</tbody>
		</table>
	</div>
	@else
	!{var notReady = pods.stream().filter(pod -> !pod.ready()).count();}
	<p class="text-sm mb-3">Pod ${pods.size()}개 · @if(notReady == 0)모두 Ready@else<span class="text-warning font-medium">준비 안 됨 ${notReady}개</span>@endif <span class="hint">· 우리 앱이 아니라 보기만 합니다</span></p>
	@template._components.ui.rowFilter(table = "#service-summary", label = "Pod 검색", placeholder = "이름, 이미지 검색")
	<div class="overflow-x-auto">
		<table class="table table-sm" aria-label="${namespace} Pod 현황" id="service-summary">
			<thead class="whitespace-nowrap"><tr><th>이름</th><th>상태</th><th>이미지</th><th title="컨테이너가 떠 있는 시간">최근 시작</th></tr></thead>
			<tbody>
			@for(var pod : pods)
				<tr data-row>
					<td class="align-top whitespace-nowrap font-medium" title="${pod.pod()}">${pod.name()}</td>
					<td class="align-top whitespace-nowrap"><span class="badge badge-sm ${pod.ready() ? "badge-success" : "badge-error"}"><span>${pod.state()}</span></span></td>
					<td class="align-top mono text-xs break-all">${pod.image()}</td>
					<td class="align-top whitespace-nowrap">@if(pod.uptime() == null)<span class="hint">(모름)</span>@else${pod.uptime()}@endif</td>
				</tr>
			@endfor
			<tr data-row-empty hidden><td colspan="4" class="hint">검색한 글자가 들어간 Pod 가 없습니다.</td></tr>
			</tbody>
		</table>
	</div>
	@endif`)
	<script src="/js/services.js"></script>
`)
