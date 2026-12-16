@import io.github.luversof.cloud.config.admin.ConfigTarget
@import io.github.luversof.cloud.config.admin.RefreshService.Instance
@import io.github.luversof.cloud.config.admin.RefreshService.Mode
@import io.github.luversof.cloud.config.admin.RefreshService.Result
@import io.github.luversof.cloud.config.admin.RefreshService.Snapshot
@import io.github.luversof.cloud.config.admin.RefreshService.Status
@import java.util.List
@param List<Instance> instances
@param List<Result> results
@param List<Snapshot> snapshots
@param java.util.Map<String, Status> statuses = java.util.Map.of()
@param Mode mode
@param String modeReason = null
@param Mode suggestedMode = Mode.BLUESKY
@param List<String> chosen = java.util.List.of()
@param String notice = null
@param org.springframework.security.web.csrf.CsrfToken csrf
@template._components.ui.layout(title = "Pod", content = @`
	@template._components.ui.flow(step = 2)
	@template._components.pageHeader(title = "Pod", description = "k8s 에 떠 있는 앱 Pod 입니다. 반영한 설정은 앱이 refresh 해야 실제로 쓰입니다. 여기서 refresh 를 요청하면 앱이 재시작 없이 새 설정을 읽어 들입니다.", actions = @`
		<a class="btn btn-sm" href="/services">@template._components.btnIcon(name = "table")서비스 현황</a>
		<a class="btn btn-sm" href="/refresh/history">@template._components.btnIcon(name = "history")refresh 이력</a>
	`)
	@template._components.alert(message = notice, tone = "info", hook = "refresh-notice")
	<%-- 설정을 저절로 읽다 실패하면 js/refresh.js 가 이것을 복제해 설정 조회 자리에 넣는다 --%>
	<template data-read-failed>@template._components.alert(message = "설정을 읽지 못했습니다. 설정 다시 조회를 눌러 주세요.", cssClass = "")</template>
	!{var picked = snapshots != null ? snapshots.stream().map(Snapshot::instance) : results != null ? results.stream().map(Result::instance) : null;}
	!{var selected = picked == null ? new java.util.HashSet<String>(chosen) : picked.map(Instance::key).collect(java.util.stream.Collectors.toSet());}
	!{var labels = instances.stream().collect(java.util.stream.Collectors.toMap(Instance::key, instance -> instance.serviceId() + " " + instance.uri().replaceFirst("^http://", "") + (instance.ready() ? "" : " · NotReady")));}
	!{var readKeys = snapshots == null ? "" : String.join("\n", snapshots.stream().map(snapshot -> snapshot.instance().key()).toList());}
	<%-- 단계 순서대로 위에서 아래로만 흐른다: 고르기 → 조회 → 요청 → 결과 --%>
	<div class="flex flex-col gap-4">
	@template._components.card(title = "1. 인스턴스 고르기", cssClass = "min-w-0", help = "지금 k8s 에 떠 있는 앱 Pod 입니다. 서비스 이름이나 주소로 찾아 여러 개 고를 수 있습니다. 고르면 아래에 그 인스턴스들의 지금 설정이 바로 나오고, 거기서 refresh 를 요청합니다. 설정 조회 단추는 같은 인스턴스를 다시 읽을 때 씁니다.", body = @`
		<form method="post" action="/refresh" id="refresh-form" autocomplete="off" data-instance-picker data-read-keys="${readKeys}">
			@template._components.ui.csrf(csrf = csrf)
			<%-- 고른 칩은 검색칸 아래(흐름이 거꾸로 가지 않게), 많이 골라도 칩 줄만 스크롤한다 --%>
			<div class="max-w-3xl [&_[data-picklist-items]]:order-last [&_[data-picklist-items]]:mt-1.5 [&_[data-picklist-items]]:max-h-[30vh] [&_[data-picklist-items]]:overflow-y-auto">
			@template._components.multiPick(id = "instance-pick", name = "instance", keys = instances.stream().map(Instance::key).toList(), labelOf = labels::get,
				selected = instances.stream().map(Instance::key).filter(selected::contains).toList(), placeholder = "서비스 이름 · 주소로 찾기")
			</div>
			@if(instances.isEmpty())<p class="hint mt-2">등록된 인스턴스가 없습니다.</p>@endif
			<div class="flex items-center gap-3 mt-3">
				<button type="submit" class="btn btn-sm" name="action" value="read" data-read title="refresh 하지 않고 앱의 지금 설정을 다시 읽습니다">@template._components.btnIcon(name = "reset")설정 다시 조회</button>
				<span class="hint">등록된 인스턴스 ${instances.size()}개</span>
			</div>
		</form>
	`)
	<%-- 칩을 바꾸면 js/refresh.js 가 이 칸만 새로 받아 바꾼다 --%>
	<div class="min-w-0" data-read-area>
	@if(snapshots != null)
		!{var changing = snapshots.stream().mapToInt(snapshot -> snapshot.pending().size()).sum();}
		!{var unknown = snapshots.stream().filter(snapshot -> !snapshot.ok() || snapshot.pendingError() != null).count();}
		@template._components.card(title = "2. 설정 조회", cssClass = "min-w-0", help = "refresh 요청은 체크한 서비스에만 갑니다. 설정을 읽은 곳은 처음부터 체크되어 있고, 읽지 못한 곳은 빠져 있습니다.", body = @`<div data-snapshots>
			<div class="flex items-start gap-2 mb-3">@if(snapshots.size() > 1)@template._components.allToggle(scope = "[data-snapshots]", items = "[data-snapshot]", what = "서비스")@if(results == null && changing > 0)<button type="button" class="btn btn-xs whitespace-nowrap" data-pick-pending title="바뀔 값이 있는 곳만 refresh 요청에 넣습니다">@template._components.btnIcon(name = "check")바뀔 값 있는 곳만 체크</button>@endif@endif<p class="hint">${snapshots.size() + (results != null ? "곳의 설정을 refresh 뒤에 다시 읽었습니다. refresh 했는데도 config server 와 다른 값이 있으면 아래 바뀔 값에 남아 있습니다." : "곳의 지금 설정입니다(refresh 는 하지 않았습니다). " + (changing == 0 && unknown == 0 ? "지금 refresh 를 요청해도 바뀌는 config server 값이 없습니다" : "지금 refresh 를 요청하면 바뀔 값은 모두 " + changing + "개입니다") + (unknown > 0 ? "(바뀔 값을 확인하지 못한 곳 " + unknown + "곳)" : "") + ".")}</p></div>
			@for(int index = 0; index < snapshots.size(); index++)
				!{var snapshot = snapshots.get(index);}
				!{var serviceId = snapshot.instance().serviceId();}
				@if(index == 0 || !snapshots.get(index - 1).instance().serviceId().equals(serviceId))
					<%-- 서비스마다 머리줄: 등록된 인스턴스 수와 그중 고른 수, 빌드가 섞였는지(배포 중) --%>
					!{var registered = instances.stream().filter(instance -> instance.serviceId().equals(serviceId)).count();}
					!{var pickedCount = snapshots.stream().filter(other -> other.instance().serviceId().equals(serviceId)).count();}
					!{var builds = snapshots.stream().filter(other -> other.instance().serviceId().equals(serviceId)).map(other -> statuses.get(other.instance().key())).filter(java.util.Objects::nonNull).map(Status::build).filter(java.util.Objects::nonNull).distinct().count();}
					<div class="flex flex-wrap items-center gap-2 mt-3 mb-1 text-sm" data-service-head="${serviceId}">
						<span class="font-medium">${serviceId}</span>
						<span class="hint">등록 인스턴스 ${registered}개@if(pickedCount < registered) 중 ${pickedCount}개를 골랐습니다@endif</span>
						@if(builds > 1)<span class="badge badge-sm badge-warning" title="같은 서비스인데 인스턴스마다 빌드가 다릅니다. 배포가 끝나지 않았을 수 있습니다">빌드 ${builds}가지 섞임</span>@endif
					</div>
				@endif
				!{var status = statuses.get(snapshot.instance().key());}
				<details class="border border-base-300 rounded-box p-2 mb-2" open="${snapshots.size() == 1 || !snapshot.pending().isEmpty()}" data-snapshot>
					<summary class="text-sm cursor-pointer">@if(results == null)<input type="checkbox" class="checkbox checkbox-sm mr-2 align-middle" aria-label="refresh 요청에 넣기" title="refresh 요청에 넣기" name="send" value="${snapshot.instance().key()}" form="refresh-form" data-send-pick data-pending="${snapshot.ok() && snapshot.pendingError() == null ? snapshot.pending().size() : -1}" checked="${snapshot.ok()}">@endif<span class="text-xs font-medium">${snapshot.instance().serviceId()}</span> <span class="hint mono">${snapshot.instance().uri().replaceFirst("^http://", "")}</span>
						@if(snapshot.ok())<span class="hint whitespace-nowrap">키 ${snapshot.properties().size()}개</span>
							@if(!snapshot.pending().isEmpty())<span class="badge badge-sm badge-warning">refresh 하면 바뀔 값 ${snapshot.pending().size()}개</span>@endif
						@else<span class="text-error">${snapshot.error()}</span>@endif
						@if(snapshot.request() != null)
							!{var request = snapshot.request();}
							<span class="hint flex flex-wrap gap-x-3 mt-1 ml-10" title="이 앱이 config server 에 묻는 설정">
								<span>application <span class="mono text-base-content">${request.application()}</span></span>
								<span>profile <span class="mono text-base-content">${request.profile()}</span></span>
								<span>label <span class="mono text-base-content">${request.label() == null ? ConfigTarget.DEFAULT_LABEL : request.label()}</span>@if(request.label() == null) (기본값)@endif</span>
							</span>
						@elseif(snapshot.ok() && snapshot.pendingError() == null)
							<span class="hint block mt-1 ml-10">config server 를 쓰지 않음</span>
						@endif
						<%-- 인스턴스 상황: Pod Ready · health · 빌드 · 떠 있는 시간 · pod --%>
						<span class="hint flex flex-wrap items-center gap-x-3 gap-y-1 mt-1 ml-10" data-instance-status>
							<span title="Pod 의 readinessProbe 를 통과했는지">Pod <span class="badge badge-xs ${snapshot.instance().ready() ? "badge-success" : "badge-warning"}">${snapshot.instance().ready() ? "Ready" : "NotReady"}</span></span>
							@if(status != null && status.error() == null)
								@if(status.health() != null)<span title="/actuator/health">health <span class="badge badge-xs ${status.health().equals("UP") ? "badge-success" : "badge-error"}">${status.health()}</span></span>@endif
								@if(status.build() != null)<span title="${status.buildTime() == null ? "/actuator/info 의 build" : "빌드 시각 " + status.buildTime()}">빌드 <span class="mono text-base-content">${status.build()}</span></span>@endif
								@if(status.uptime() != null)<span title="앱이 뜬 뒤 지난 시간. 설정을 바꾼 뒤에 뜬 인스턴스는 refresh 하지 않아도 새 설정을 읽었습니다">떠 있는 시간 <span class="text-base-content">${status.uptime()}</span></span>@endif
							@elseif(status != null)
								<span class="text-warning" title="${status.error()}">상황(health · info · uptime)을 읽지 못했습니다</span>
							@endif
							<span title="${snapshot.instance().node() == null ? "Pod 이름" : "노드 " + snapshot.instance().node()}">pod <span class="mono text-base-content">${snapshot.instance().instanceId()}</span></span>
						</span></summary>
					@if(snapshot.ok())
						<div class="flex flex-wrap items-center gap-3 my-2">
							<input type="search" class="input input-sm w-full max-w-sm" placeholder="키, 값 검색" autocomplete="off" aria-label="${snapshot.instance().uri()} 설정 검색" data-prop-filter>
							<label class="flex items-center gap-1.5 text-sm"><input type="checkbox" data-only-pending> 바뀔 값만 보기</label>
							!{var rawUrl = "/refresh/raw?instance=" + java.net.URLEncoder.encode(snapshot.instance().key(), java.nio.charset.StandardCharsets.UTF_8) + "&source=";}
							<span class="text-sm">원본 데이터 보기: <a class="link" href="${rawUrl + "ENV"}" target="_blank" title="앱의 /actuator/env 응답(새 탭)">앱 설정</a>@if(snapshot.configServer() != null) · <a class="link" href="${rawUrl + "CONFIG_SERVER"}" target="_blank" title="${snapshot.configServer()} 응답(새 탭)">config server</a>@endif</span>
						</div>
						<div class="mt-2 mb-3" data-pending>
							@if(snapshot.pendingError() != null)
								@template._components.alert(message = "refresh 하면 바뀔 값을 알아보지 못했습니다(" + (snapshot.configServer() == null ? "config server 주소 없음" : snapshot.configServer()) + "): " + snapshot.pendingError(), tone = "warning", cssClass = "")
							@elseif(snapshot.configServer() == null)
								<p class="text-sm">이 앱은 config server 를 쓰지 않습니다. refresh 해도 config server 의 값은 들어오지 않습니다.</p>
							@elseif(snapshot.pending().isEmpty())
								<p class="text-sm">refresh 해도 바뀌는 값이 없습니다. <span class="hint mono">${snapshot.configServer()}</span></p>
							@else
								<p class="text-sm font-medium mb-1">refresh 하면 바뀔 값 <span data-pending-count data-total="${snapshot.pending().size()}">${snapshot.pending().size()}개</span>
									@template._components.help(text = "앱이 예전에 config server 에서 받아 둔 값과, config server 가 지금 주는 값을 비교합니다. config server 에는 앱이 refresh 때 쓰는 주소(spring.cloud.config.uri · name · profile · label) 그대로 물어봅니다. 같은 키를 환경 변수나 실행 인자로도 주고 있으면, refresh 해도 앱은 그 값을 계속 씁니다.", label = "바뀔 값 도움말")
									<span class="hint mono font-normal">${snapshot.configServer()}</span></p>
								<p class="text-sm" data-pending-empty hidden>검색한 키 · 값 중에는 refresh 하면 바뀔 값이 없습니다.</p>
								<div class="overflow-x-auto" data-pending-table>
									<table class="table table-xs table-fixed min-w-[48rem]" aria-label="${snapshot.instance().uri()} refresh 하면 바뀔 값">
										<colgroup><col class="w-2/5"><col><col></colgroup>
										<thead><tr><th>키</th><th>지금(앱이 받아 둔 값)</th><th>refresh 뒤</th></tr></thead>
										<tbody>
										@for(var pending : snapshot.pending())
											<tr class="bg-warning/10" data-pending-key="${pending.key()}">
												<td class="mono align-top break-all">${pending.key()}
													@if(pending.overriddenBy() != null)<p class="hint font-sans">${pending.overriddenBy()} 에도 이 키가 있어, refresh 해도 앱은 그 값을 계속 씁니다</p>@endif</td>
												@if(pending.masked())<td class="hint" colspan="2">값 숨김 · 바뀜</td>
												@else<td class="align-top break-all">@template._components.ui.value(value = pending.before())</td><td class="align-top break-all">@template._components.ui.value(value = pending.after())</td>@endif
											</tr>
										@endfor
										</tbody>
									</table>
								</div>
							@endif
						</div>
						<div data-all-props>
						<p class="text-sm mb-1" data-props-empty hidden>검색한 키 · 값이 전체 설정에 없습니다.</p>
						<div class="flex items-start gap-2 mb-1">@template._components.allToggle(scope = "[data-snapshot]", items = "[data-source]", what = "출처")<p class="hint">출처(property source)는 우선순위가 높은 것부터 나열합니다. 같은 키가 여러 출처에 있으면 위쪽 출처의 값이 적용됩니다. 키 수는 그 출처 값이 실제로 쓰이는 키이고, 위쪽 출처에 가려 쓰이지 않는 키는 따로 셉니다.</p></div>
						@for(var group : snapshot.sources())
							<details class="border border-base-300 rounded-box mb-1" data-source="${group.name()}">
								<summary class="text-sm cursor-pointer px-2 py-1"><span class="mono break-all">${group.name()}</span> <span class="hint">키 ${group.used().size()}개@if(!group.shadowed().isEmpty()) · 가려진 키 ${group.shadowed().size()}개@endif</span></summary>
								<%-- 펼친 내용은 들여 써 접힌 줄과 나눈다 --%>
								<div class="ml-5 mr-2 mb-2 pl-3 border-l-2 border-base-300">
								@if(!group.used().isEmpty())
								<div class="overflow-x-auto">
									<table class="table table-xs table-fixed min-w-[40rem]" aria-label="${snapshot.instance().uri()} ${group.name()} 설정">
										<colgroup><col class="w-2/5"><col></colgroup>
										<thead><tr><th>키</th><th>값</th></tr></thead>
										<tbody>
										@for(var property : group.used())
											<tr data-prop>
												<td class="mono align-top break-all">${property.key()}</td>
												<td class="align-top break-all">@if(property.masked())<span class="hint">값 숨김</span>@else@template._components.ui.value(value = property.value())@endif</td>
											</tr>
										@endfor
										</tbody>
									</table>
								</div>
								@endif
								@if(!group.shadowed().isEmpty())
								<%-- 위쪽 출처가 같은 키를 가져 이 출처 값은 쓰이지 않는다 --%>
								<details class="mt-1 border border-dashed border-base-300 rounded-box" data-shadowed>
									<summary class="text-sm cursor-pointer px-2 py-1">가려진 키 ${group.shadowed().size()}개 <span class="hint">위쪽 출처 값이 대신 쓰입니다</span></summary>
									<div class="overflow-x-auto">
										<table class="table table-xs table-fixed min-w-[40rem]" aria-label="${snapshot.instance().uri()} ${group.name()} 가려진 설정">
											<colgroup><col class="w-2/5"><col class="w-1/4"><col></colgroup>
											<thead><tr><th>키</th><th>이 출처 값</th><th>대신 쓰는 출처</th></tr></thead>
											<tbody>
											@for(var hidden : group.shadowed())
												<tr data-prop>
													<td class="mono align-top break-all line-through decoration-base-content/40">${hidden.key()}</td>
													<td class="align-top break-all">@if(hidden.masked())<span class="hint">값 숨김</span>@else@template._components.ui.value(value = hidden.value())@endif</td>
													<td class="mono align-top break-all hint">${hidden.winner()}</td>
												</tr>
											@endfor
											</tbody>
										</table>
									</div>
								</details>
								@endif
								</div>
							</details>
						@endfor
						</div>
					@endif
				</details>
			@endfor
			@if(snapshots.isEmpty())<p class="hint">고른 인스턴스가 없습니다.</p>@endif</div>
		`)
	@else
		@template._components.card(title = "2. 설정 조회", cssClass = "min-w-0", body = @`<p class="hint">인스턴스를 고르면 여기에 지금 설정과 refresh 하면 바뀔 값이 나옵니다.</p>`)
	@endif
	</div>
	@template._components.card(title = "3. refresh 요청", cssClass = "min-w-0 sticky bottom-0 z-10 [&_.help-tip]:top-auto! [&_.help-tip]:bottom-full!", help = "설정 조회에서 바뀔 값이 모두 bluesky-boot 모듈 설정이면 blueskyRefresh, 그 밖의 키가 있으면 refresh 를 미리 고릅니다. blueskyRefresh: bluesky-boot.* 설정만 다시 읽고, 바뀐 키 목록을 알려 줍니다. refresh: 앱의 설정 전체를 다시 읽습니다. @ConfigurationProperties 와 @RefreshScope 빈도 새 값으로 바뀝니다. 둘 다 앱이 시작할 때 한 번만 읽는 설정(DB 연결 등)은 바꾸지 못합니다. 그런 설정은 앱을 재시작해야 합니다.", actions = @`
		@for(var option : new Mode[] {Mode.BLUESKY, Mode.REFRESH})
			<label class="flex items-center gap-1.5 text-sm" title="${option.label()}"><input type="radio" form="refresh-form" name="mode" value="${option.name()}" data-endpoint="${option.endpoint()}" checked="${option == mode}"> ${option.endpoint()}</label>
		@endfor
		<button type="submit" form="refresh-form" class="btn btn-sm btn-primary ml-1" name="action" value="send" data-send>@template._components.btnIcon(name = "send")refresh 요청<span data-send-count></span></button>
	`, body = @`<p class="flex flex-wrap gap-x-3 text-sm" data-mode-suggested="${suggestedMode.name()}"><span class="hint" data-chip-count></span>@if(modeReason != null)<span class="hint" data-mode-reason>${modeReason}</span>@endif<span class="text-warning" role="status" data-endpoint-note></span></p>`)
	@if(results != null)
		<div id="refresh-result" class="min-w-0" data-refresh-result>
		!{var failed = results.stream().filter(result -> !result.ok()).count();}
		@template._components.card(title = "4. refresh 결과", cssClass = "min-w-0", help = "refresh 요청 바로 전과 바로 뒤에 앱의 설정(/actuator/env)을 읽어 비교했습니다. 앱이 바뀌었다고 알려 준 키와 실제로 값이 달라진 키를 보여 주고, 값이 달라진 줄은 색으로 표시합니다. password · secret · token 같은 키는 값을 숨기고 바뀌었는지만 보여 줍니다. (없음)은 그 키가 아예 없다는 뜻입니다.", body = @`<p class="hint mb-3">${results.size() + "곳에 " + mode.endpoint() + " 를 요청했습니다. 실패 " + failed + "곳."}</p>
			<div class="overflow-x-auto">
			<table class="table table-sm" aria-label="refresh 결과">
				<thead><tr><th class="w-20">결과</th><th>서비스</th><th>인스턴스</th><th>바뀐 키 · 요청 전 → 후</th></tr></thead>
				<tbody>
				@for(var result : results)
					<tr>
						<td>@if(result.ok())<span class="badge badge-sm badge-success">성공</span>@else<span class="badge badge-sm badge-error">실패</span>@endif</td>
						<td class="whitespace-nowrap">${result.instance().serviceId()}</td>
						<td class="mono">${result.instance().uri()}</td>
						<td>
							@if(!result.ok())<span class="text-error text-sm">${result.error()}</span>
							@else
								@if(result.envError() != null)<p class="hint">전 · 후 값을 읽지 못했습니다: ${result.envError()}</p>@endif
								@if(result.changes().isEmpty())
									@if(result.changedKeys().isEmpty())<span class="hint">바뀐 키 없음</span>@else<code class="mono">${String.join(", ", result.changedKeys())}</code>@endif
								@else
									<table class="table table-xs" aria-label="${result.instance().uri()} 전 · 후 값">
										<thead><tr><th>키</th><th>요청 전</th><th>요청 뒤</th></tr></thead>
										<tbody>
										@for(var change : result.changes())
											<tr class="${change.changed() ? "bg-warning/10" : ""}">
												<td class="mono font-medium align-top">${change.key()}</td>
												@if(change.masked())<td class="hint" colspan="2">값 숨김 · ${change.changed() ? "바뀜" : "같음"}</td>
												@elseif(!change.changed())<td class="align-top" colspan="2">@template._components.ui.value(value = change.after()) <span class="hint">같음</span></td>
												@else<td class="align-top">@template._components.ui.value(value = change.before())</td><td class="align-top">@template._components.ui.value(value = change.after())</td>@endif
											</tr>
										@endfor
										</tbody>
									</table>
								@endif
							@endif
						</td>
					</tr>
				@endfor
				@if(results.isEmpty())
					@template._components.emptyState(message = "고른 인스턴스가 없습니다.", colspan = 4)
				@endif
				</tbody>
			</table></div>
		`)
		</div>
	@endif
	<%-- refresh 로 안 되는 것의 마지막 수단이라 맨 아래. 고른 인스턴스가 바뀌면 설정 조회 칸과 같이 새로 받는다 --%>
	<div class="min-w-0" data-restart-area>
	@template._components.card(title = "앱 재시작", cssClass = "min-w-0", help = "DB 연결처럼 앱이 뜰 때 한 번만 읽는 설정은 refresh 로 바뀌지 않아 재시작해야 합니다. 새 Pod 를 먼저 띄우고, 준비되면 옛 Pod 를 내립니다(kubectl rollout restart 와 같음). 서비스의 모든 인스턴스가 바뀝니다.", body = @`
		@if(snapshots == null || snapshots.isEmpty())
			<p class="hint">인스턴스를 고르면 여기에서 그 서비스를 재시작할 수 있습니다.</p>
		@else
			<p class="hint mb-2">refresh 로 바뀌지 않는 설정(DB 연결 등)이 있을 때만 씁니다. 새 Pod 로 바뀌는 동안 잠깐 호출이 실패할 수 있습니다.</p>
			@for(var serviceId : snapshots.stream().map(snapshot -> snapshot.instance().serviceId()).distinct().toList())
				!{var running = instances.stream().filter(instance -> instance.serviceId().equals(serviceId)).count();}
				<form method="post" action="/refresh/restart" class="flex flex-wrap items-center gap-3 py-1" data-restart="${serviceId}">
					@template._components.ui.csrf(csrf = csrf)
					<input type="hidden" name="service" value="${serviceId}">
					<button type="submit" class="btn btn-sm" data-confirm="${serviceId} 의 인스턴스 ${running}개를 모두 재시작할까요?" aria-label="${serviceId} 재시작">@template._components.btnIcon(name = "reset")재시작</button>
					<span class="text-sm font-medium">${serviceId}</span>
					<span class="hint">인스턴스 ${running}개</span>
					<span class="text-sm" role="status" data-restart-status></span>
				</form>
			@endfor
		@endif
	`)
	</div>
	</div>
	<script src="/js/refresh.js"></script>
`)
