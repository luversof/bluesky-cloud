@import io.github.luversof.cloud.config.admin.ConfigTarget
@import io.github.luversof.cloud.config.admin.RefreshService.Instance
@import io.github.luversof.cloud.config.admin.RefreshService.Mode
@import io.github.luversof.cloud.config.admin.RefreshService.Result
@import io.github.luversof.cloud.config.admin.RefreshService.Snapshot
@import java.util.List
@param ConfigTarget target
@param List<Instance> instances
@param List<Result> results
@param List<Snapshot> snapshots
@param Mode mode
@param org.springframework.security.web.csrf.CsrfToken csrf
@template._components.ui.layout(title = target == null ? "Pod" : "refresh · " + target.displayName(), content = @`
	@if(target == null)
		@template._components.ui.pageHeader(title = "Pod", description = "Eureka 에 올라와 있는 인스턴스입니다. 골라서 refresh(blueskyRefresh 등)를 보내면 앱이 반영된 설정을 다시 읽습니다.")
	@else
		@template._components.ui.pageHeader(title = "refresh 보내기", description = "반영한 값은 앱이 refresh 를 받아야 바로 쓰입니다. 설정을 받는 인스턴스를 골라 보냅니다.",
			breadcrumb = @`@template._components.ui.breadcrumb(target = target, current = "refresh")`, actions = @`
			<a class="btn btn-sm btn-ghost" href="/history?${target.query()}">반영 이력</a>
		`)
	@endif
	@if(results != null)
		!{var failed = results.stream().filter(result -> !result.ok()).count();}
		@template._components.ui.card(title = "보낸 결과", description = results.size() + "곳에 " + mode.endpoint() + " 를 보냈습니다. 실패 " + failed + "곳.", actions = @`@template._components.ui.help(text = "보내기 바로 전과 바로 뒤에 앱의 /actuator/env 를 읽어 견줍니다. 앱이 바뀌었다고 돌려준 키와 값이 달라진 키를 보이고, 달라진 줄은 칠합니다. 지금 값 전체는 설정 조회로 봅니다. password · secret · token 같은 키는 값을 가리고 바뀌었는지만 보입니다. (없음)은 그 키가 없다는 뜻입니다.", label = "전 · 후 값 도움말", alignEnd = true)`, content = @`
			<div class="overflow-x-auto">
			<table class="table table-sm" aria-label="보낸 결과">
				<thead><tr><th class="w-20">결과</th><th>서비스</th><th>인스턴스</th><th>바뀐 키 · 보내기 전 → 후</th></tr></thead>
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
										<thead><tr><th>키</th><th>보내기 전</th><th>보낸 뒤</th></tr></thead>
										<tbody>
										@for(var change : result.changes())
											<tr class="${change.changed() ? "bg-warning/10" : ""}">
												<td class="mono font-medium align-top">${change.key()}</td>
												@if(change.masked())<td class="hint" colspan="2">값 가림 · ${change.changed() ? "바뀜" : "같음"}</td>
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
					@template._components.ui.emptyState(message = "고른 인스턴스가 없습니다.", colspan = 4)
				@endif
				</tbody>
			</table></div>
		`)
	@endif
	@if(snapshots != null)
		@template._components.ui.card(title = "설정 조회", description = snapshots.size() + "곳의 /actuator/env 를 읽었습니다(refresh 는 보내지 않음). 키마다 앱에서 이긴 값과 그 출처입니다.", content = @`
			@for(var snapshot : snapshots)
				<details class="border border-base-300 rounded-box p-2 mb-2" open="${snapshots.size() == 1}" data-snapshot>
					<summary class="text-sm cursor-pointer"><span class="font-medium">${snapshot.instance().serviceId()}</span> <span class="mono">${snapshot.instance().uri()}</span>
						@if(snapshot.ok())<span class="hint">키 ${snapshot.properties().size()}개</span>@else<span class="text-error">${snapshot.error()}</span>@endif</summary>
					@if(snapshot.ok())
						<input type="search" class="input input-sm w-full max-w-sm my-2" placeholder="키 · 값 · 출처로 거르기" autocomplete="off" aria-label="${snapshot.instance().uri()} 설정 거르기" data-prop-filter>
						<div class="overflow-x-auto">
							<table class="table table-xs table-fixed min-w-[48rem]" aria-label="${snapshot.instance().uri()} 설정">
								<colgroup><col class="w-2/5"><col><col class="w-1/4"></colgroup>
								<thead><tr><th>키</th><th>값</th><th>출처</th></tr></thead>
								<tbody>
								@for(var property : snapshot.properties())
									<tr data-prop>
										<td class="mono align-top break-all">${property.key()}</td>
										<td class="align-top break-all">@if(property.masked())<span class="hint">값 가림</span>@else@template._components.ui.value(value = property.value())@endif</td>
										<td class="hint align-top break-words">${property.source()}</td>
									</tr>
								@endfor
								</tbody>
							</table>
						</div>
					@endif
				</details>
			@endfor
			@if(snapshots.isEmpty())<p class="hint">고른 인스턴스가 없습니다.</p>@endif
		`)
	@endif
	!{var picked = results != null ? results.stream().map(Result::instance) : snapshots != null ? snapshots.stream().map(Snapshot::instance) : java.util.stream.Stream.<Instance>empty();}
	!{var selected = picked.map(Instance::key).collect(java.util.stream.Collectors.toSet());}
	!{var services = instances.stream().collect(java.util.stream.Collectors.groupingBy(Instance::serviceId, java.util.TreeMap::new, java.util.stream.Collectors.toList()));}
	@template._components.ui.card(title = "인스턴스", description = "Eureka 에 지금 올라와 있는 " + services.size() + "개 서비스 · " + instances.size() + "개 인스턴스입니다. 서비스 이름이나 주소로 찾아 고릅니다. 서비스 전체를 고르면 그 서비스의 인스턴스를 모두 넣습니다.", content = @`
		<form method="post" action="/refresh" class="flex flex-col gap-3" data-instance-picker>
			@if(target != null)@template._components.ui.targetFields(target = target)@endif
			@template._components.ui.csrf(csrf = csrf)
			<input type="search" class="input input-sm w-full max-w-xl" list="instance-options" placeholder="서비스 이름 · 주소로 찾기" autocomplete="off" aria-label="인스턴스 찾기" data-instance-search disabled="${instances.isEmpty()}">
			<datalist id="instance-options">
				@for(var service : services.entrySet())
					!{var keys = service.getValue().stream().map(Instance::key).toList();}
					<option value="${service.getKey()} (전체 ${keys.size()}개)" data-keys="${String.join(" ", keys)}"></option>
					@for(var instance : service.getValue())
						<option value="${instance.serviceId()} ${instance.uri()}" data-keys="${instance.key()}"></option>
					@endfor
				@endfor
			</datalist>
			<template data-chip-template>
				<span class="badge badge-outline gap-1 py-3" data-chip><input type="hidden" name="instance"><span class="mono text-xs" data-chip-label></span><button type="button" class="btn btn-xs btn-ghost px-1" aria-label="빼기" data-chip-remove>×</button></span>
			</template>
			<div class="flex flex-wrap gap-1" aria-label="고른 인스턴스" data-chips>
				@for(var instance : instances)
					@if(selected.contains(instance.key()))
						<span class="badge badge-outline gap-1 py-3" data-chip><input type="hidden" name="instance" value="${instance.key()}"><span class="mono text-xs" data-chip-label>${instance.serviceId()} ${instance.uri()}</span><button type="button" class="btn btn-xs btn-ghost px-1" aria-label="빼기" data-chip-remove>×</button></span>
					@endif
				@endfor
			</div>
			@if(instances.isEmpty())<p class="hint">등록된 인스턴스가 없습니다.</p>@endif
			<div class="flex flex-wrap items-center gap-3">
				@template._components.ui.help(text = "blueskyRefresh(기본): bluesky-boot.* 설정만 다시 읽고 바뀐 키를 돌려줍니다. refresh: 설정 전체를 다시 읽습니다. Environment · @ConfigurationProperties · @RefreshScope 빈이 새 값을 씁니다. 뜰 때 한 번만 읽는 값(DB 연결 등)은 둘 다로 바뀌지 않아 재시작이 필요합니다.", label = "refresh 종류 도움말")
				@for(var option : new Mode[] {Mode.BLUESKY, Mode.REFRESH})
					<label class="flex items-center gap-1.5 text-sm"><input type="radio" name="mode" value="${option.name()}" data-endpoint="${option.endpoint()}" checked="${option == mode}"> ${option.label()}</label>
				@endfor
				<span class="hint ml-auto" data-chip-count></span>
				<span class="text-warning text-sm" role="status" data-endpoint-note></span>
				<button type="submit" class="btn btn-sm" name="action" value="read" data-read title="refresh 없이 지금 설정 값만 읽습니다">설정 조회</button>
				<button type="submit" class="btn btn-sm btn-primary" data-send>보내기</button>
			</div>
		</form>
		<script src="/js/refresh.js"></script>
	`)
`)
