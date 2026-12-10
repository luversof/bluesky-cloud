@import io.github.luversof.cloud.config.admin.ConfigTarget
@import io.github.luversof.cloud.config.admin.RefreshService.Instance
@import io.github.luversof.cloud.config.admin.RefreshService.Mode
@import io.github.luversof.cloud.config.admin.RefreshService.Result
@import java.util.List
@param ConfigTarget target
@param List<Instance> instances
@param List<Result> results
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
		@template._components.ui.card(title = "보낸 결과", description = results.size() + "곳에 " + mode.endpoint() + " 를 보냈습니다. 실패 " + failed + "곳.", cssClass = "mb-4 overflow-x-auto", content = @`
			<table class="table table-sm" aria-label="보낸 결과">
				<thead><tr><th class="w-20">결과</th><th>서비스</th><th>인스턴스</th><th>바뀐 키 · 오류</th></tr></thead>
				<tbody>
				@for(var result : results)
					<tr>
						<td>@if(result.ok())<span class="badge badge-sm badge-success">성공</span>@else<span class="badge badge-sm badge-error">실패</span>@endif</td>
						<td class="whitespace-nowrap">${result.instance().serviceId()}</td>
						<td class="mono">${result.instance().uri()}</td>
						<td>
							@if(!result.ok())<span class="text-error text-sm">${result.error()}</span>
							@elseif(result.changedKeys().isEmpty())<span class="hint">바뀐 키 없음</span>
							@else<code class="mono">${String.join(", ", result.changedKeys())}</code>@endif
						</td>
					</tr>
				@endfor
				@if(results.isEmpty())
					@template._components.ui.emptyState(message = "고른 인스턴스가 없습니다.", colspan = 4)
				@endif
				</tbody>
			</table>
		`)
	@endif
	@template._components.ui.card(title = "인스턴스", description = "Eureka 에 지금 올라와 있는 인스턴스입니다. 어느 앱이 이 대상의 설정을 받는지는 알 수 없어 처음엔 전부 골라 둡니다.", content = @`
		<form method="post" action="/refresh" class="flex flex-col gap-3">
			@if(target != null)@template._components.ui.targetFields(target = target)@endif
			@template._components.ui.csrf(csrf = csrf)
			<div class="overflow-x-auto">
				<table class="table table-sm" aria-label="인스턴스">
					<thead><tr><th class="w-10"><input type="checkbox" class="checkbox" aria-label="전체 고르기" checked data-check-all></th><th>서비스</th><th>인스턴스</th></tr></thead>
					<tbody>
					@for(var instance : instances)
						<tr>
							<td><input type="checkbox" class="checkbox" name="instance" value="${instance.key()}" aria-label="${instance.serviceId()} ${instance.uri()}" checked></td>
							<td class="whitespace-nowrap">${instance.serviceId()}</td>
							<td class="mono">${instance.uri()}</td>
						</tr>
					@endfor
					@if(instances.isEmpty())
						@template._components.ui.emptyState(message = "등록된 인스턴스가 없습니다.", colspan = 3)
					@endif
					</tbody>
				</table>
			</div>
			<div class="flex flex-wrap items-center gap-3">
				@template._components.ui.help(text = "refresh: 설정 전체를 다시 읽습니다. Environment · @ConfigurationProperties · @RefreshScope 빈이 새 값을 씁니다. blueskyRefresh: bluesky-boot.* 설정만 다시 읽고 바뀐 키를 돌려줍니다. 뜰 때 한 번만 읽는 값(DB 연결 등)은 둘 다로 바뀌지 않아 재시작이 필요합니다.", label = "refresh 종류 도움말")
				@for(var option : Mode.values())
					<label class="flex items-center gap-1.5 text-sm"><input type="radio" name="mode" value="${option.name()}" checked="${option == mode}"> ${option.label()}</label>
				@endfor
				<button type="submit" class="btn btn-sm btn-primary ml-auto" disabled="${instances.isEmpty()}">보내기</button>
			</div>
		</form>
		<script>
			document.querySelector('[data-check-all]')?.addEventListener('change', (event) => {
				document.querySelectorAll('input[name="instance"]').forEach((box) => { box.checked = event.target.checked; });
			});
		</script>
	`)
`)
