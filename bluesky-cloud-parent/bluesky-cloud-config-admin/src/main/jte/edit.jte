@import io.github.luversof.cloud.config.admin.ConfigTarget
@param ConfigTarget target
@param String text
@param String original
@param String opened
@param String error
@param int changeCount
@param java.util.List<String> bundles
@param java.util.List<io.github.luversof.cloud.config.admin.PreviewService.Layer> layers
@param io.github.luversof.cloud.config.admin.ConfigDirectory.View directory
@param java.util.List<String> profiles
@param boolean bundlesSaved = false
@param String encrypted = null
@param String configServerUrl
@param java.util.List<io.github.luversof.cloud.config.admin.BundleService.Change> bundleHistory
@param java.util.List<String> labels
@param java.util.List<io.github.luversof.cloud.config.admin.CipherService.Decrypted> decrypted
@param org.springframework.security.web.csrf.CsrfToken csrf
!{var lineCount = text.isEmpty() ? 0 : text.split("\n").length;}
@template._components.ui.layout(title = target.displayName(), content = @`
	@template._components.ui.flow(step = 1, target = target)
	@template._components.pageHeader(title = target.displayName(), heading = @`
		<form method="get" action="/edit" class="flex flex-wrap items-center gap-x-1.5 gap-y-1" data-target-picker>
			!{var app = target.application(); var known = app.equals(directory.common().name()) || directory.isBundle(app) || directory.applications().stream().anyMatch(entry -> entry.name().equals(app));}
			<select class="input mono w-auto h-8 py-0 pr-8 font-semibold" name="application" aria-label="application" data-new-prompt="새 application 이름">
				<optgroup label="공통 설정"><option value="${directory.common().name()}" selected="${app.equals(directory.common().name())}">${directory.common().name()}</option></optgroup>
				<optgroup label="Bundle">@for(var entry : directory.bundles())<option value="${entry.name()}" selected="${app.equals(entry.name())}">${entry.name()}</option>@endfor</optgroup>
				<optgroup label="Application">
					@for(var entry : directory.applications())<option value="${entry.name()}" selected="${app.equals(entry.name())}">${entry.name()}</option>@endfor
					@if(!known)<option value="${app}" selected>${app}</option>@endif
				</optgroup>
				<option value="" data-new>+ 새 application…</option>
			</select>
			<span class="hint text-base">/</span>
			<select class="input mono w-auto h-8 py-0 pr-8 font-semibold" name="profile" aria-label="profile" data-new-prompt="새 profile 이름">
				<option value="" selected="${target.profile() == null}">(profile 없음)${directory.counts(new ConfigTarget(app, null, target.label()))}</option>
				@for(var profile : profiles)<option value="${profile}" selected="${profile.equals(target.profile())}">${profile}${directory.counts(new ConfigTarget(app, profile, target.label()))}</option>@endfor
				<option value="" data-new>+ 새 profile…</option>
			</select>
			<span class="hint text-base">/</span>
			<select class="input mono w-auto h-8 py-0 pr-8 font-semibold" name="label" aria-label="label" data-new-prompt="새 label 이름">
				@for(var label : labels)<option value="${label}" selected="${label.equals(target.label())}">${label}${directory.counts(new ConfigTarget(app, target.profile(), label))}</option>@endfor
				<option value="" data-new>+ 새 label…</option>
			</select>
			@template._components.help(text = "application · profile · label 을 골라 편집할 대상을 정합니다. 앱은 spring.cloud.config.name(bluesky 앱은 bluesky-project 와 자기 이름), spring.profiles.active, label(기본 master) 에 맞는 값을 받습니다. (profile 없음)은 모든 profile 이 함께 쓰는 값입니다.", label = "대상 고르기 도움말", alignEnd = true)
			!{var callPath = "/" + target.application() + "/" + (target.profile() == null ? "default" : target.profile()) + "/" + target.label();}
			<a class="link mono text-xs font-normal ml-1 whitespace-nowrap" href="${configServerUrl + callPath}" target="_blank" rel="noopener" title="${configServerUrl + callPath} - Config Server 가 이 대상에 내려주는 값(JSON)을 새 탭에서 엽니다" data-call-url>${callPath} ↗</a>
			<noscript><button type="submit" class="btn btn-sm">@template._components.btnIcon(name = "arrow-right")열기</button></noscript>
		</form>
		@template._components.ui.nameDialog(id = "new-name")
	`, description = "한 줄에 key=value 하나씩 씁니다. 줄을 지우면 그 키가 삭제됩니다. 바뀐 점을 확인한 뒤 반영하세요.",
		actions = @`
		@if(changeCount > 0)<a class="btn btn-sm" href="/diff?${target.query()}">@template._components.btnIcon(name = "diff")반영 안 한 변경 (${changeCount})</a>@endif
		@if(decrypted == null)<a class="btn btn-sm" href="/edit?${target.query()}&decrypt=true">@template._components.btnIcon(name = "unlock")복호화해서 보기</a>@else<a class="btn btn-sm" href="/edit?${target.query()}">@template._components.btnIcon(name = "lock")암호문만 보기</a>@endif
		<a class="btn btn-sm" href="/history?${target.query()}">@template._components.btnIcon(name = "history")반영 이력</a>
	`)
	@if(error != null)
		@template._components.alert(message = error, action = @`<a class="btn btn-sm" href="/edit?${target.query()}" target="_blank" rel="noopener">지금 값을 새 탭에서 열기</a>`)
	@endif
	@if(bundlesSaved)
		@template._components.alert(message = "Bundle 을 바꿨습니다. 앱이 바로 쓰려면 refresh 를 요청하세요.", tone = "info", action = @`<a class="btn btn-sm" href="/refresh?${target.query()}">@template._components.btnIcon(name = "send")refresh 요청</a>`)
	@endif
	@if(!target.application().equals(directory.common().name()) && !directory.isBundle(target.application()))
		<form method="post" action="/bundles" class="flex flex-wrap items-center gap-2 mb-4" aria-label="함께 받는 Bundle" data-bundle-tags>
			@template._components.ui.targetFields(target = target)
			@template._components.ui.csrf(csrf = csrf)
			<input type="hidden" name="text">
			<span class="text-sm font-semibold">Bundle @template._components.help(text = "이 앱이 함께 받는 Bundle 입니다. 우선순위가 높은 Bundle 부터 놓이며, 같은 키가 여러 Bundle 에 있으면 앞쪽 Bundle 의 값이 적용됩니다. ⠿ 를 끌거나, ⠿ 에 초점을 두고 화살표 키로 순서를 바꿉니다. 앱 자신의 값은 모든 Bundle 보다 우선합니다. profile · label 과 상관없이 앱 전체에 적용되며, 저장하면 바로 쓰입니다(실행 중인 앱은 refresh 해야 반영).", label = "Bundle 도움말")</span>
			<%-- 저장 순서는 받는 순서(뒤가 이김)이고, 화면은 출처 카드처럼 우선순위가 높은 것부터 놓는다 --%>
			<%-- 순서 바꾸기는 dynamiccrud2 와 같은 공용 손잡이(_components/dragHandle, js/reorder.js). 주소를 비워 두면 reorder 이벤트만 나고 js/config-layers.js 가 폼으로 저장한다 --%>
			<span class="flex flex-wrap items-center gap-x-3 gap-y-1" data-reorder-url="">
				@for(var name : bundles.reversed())
					<span class="inline-flex items-center gap-0.5 text-sm" data-id="${name}">
						@if(bundles.size() > 1)@template._components.dragHandle(name = name)@endif
						<span class="mono">${name}</span>
						<button type="button" class="icon-btn" data-remove aria-label="${name} 빼기" data-tip="${name} 빼기">×</button>
					</span>
				@endfor
			</span>
			!{var addable = directory.bundles().stream().map(entry -> entry.name()).filter(name -> !bundles.contains(name)).toList();}
			@if(!addable.isEmpty())
				<select class="input mono w-auto h-7 py-0 pr-8 text-sm" aria-label="Bundle 추가" data-add>
					<option value="">+ Bundle 추가</option>
					@for(var name : addable)<option value="${name}">${name}</option>@endfor
				</select>
			@elseif(bundles.isEmpty())
				<span class="hint">정의한 Bundle 이 없습니다. <a class="link" href="/">Properties 목록</a>의 "+ Bundle" 로 먼저 만드세요.</span>
			@endif
			<span class="hint">우선순위가 높은 Bundle 부터 놓입니다(같은 키는 앞쪽 값 적용, ⠿ 를 끌어 순서 변경). 모든 profile · label 에 함께 적용되고, 바꾸면 바로 저장됩니다.</span>
		</form>
		@if(!bundleHistory.isEmpty())
			<details class="mb-4 text-sm" data-bundle-history data-remember-open="bundle-history">
				<summary class="cursor-pointer hint">Bundle 변경 이력 (${bundleHistory.size()})</summary>
				<table class="table table-sm mt-2" aria-label="Bundle 변경 이력">
					<thead><tr><th>시각</th><th>바꾼 사람</th><th>전</th><th>후</th><th></th></tr></thead>
					<tbody>
					@for(var change : bundleHistory)
						<tr>
							<td class="whitespace-nowrap tabular-nums">${change.changedAtText()}</td>
							<td>${change.changedBy()}</td>
							<td class="mono">@if(change.before().isEmpty())<span class="hint">없음</span>@else${String.join(" > ", change.before().reversed())}@endif</td>
							<td class="mono">@if(change.after().isEmpty())<span class="hint">없음</span>@else${String.join(" > ", change.after().reversed())}@endif</td>
							<td class="text-right">
								@if(!change.before().equals(bundles))
									<form method="post" action="/bundles">
										@template._components.ui.targetFields(target = target)
										@template._components.ui.csrf(csrf = csrf)
										<input type="hidden" name="text" value="${String.join("\n", change.before())}">
										<button type="submit" class="btn btn-xs">@template._components.btnIcon(name = "undo")전으로 되돌리기</button>
									</form>
								@endif
							</td>
						</tr>
					@endfor
					</tbody>
				</table>
			</details>
		@endif
	@endif
	@template._components.guide(title = "이 화면의 값은 이렇게 쓰입니다", rememberKey = "edit", content = @`
		<ul>
			<li>아래 카드들은 우선순위가 높은 것부터 놓입니다: 맨 위가 이 화면에서 고치는 출처이고, 그 아래는 profile 붙은 값 → profile 없는 값, 각각 앱 → Bundle → 공통 설정 순. 같은 키는 위 카드의 값이 적용됩니다(가이드 우선순위 표 · Pod refresh 설정 조회와 같은 순서).</li>
			<li>편집 대상 아래 카드(점선)는 읽기 전용입니다. 그 출처를 고치려면 카드 오른쪽 "편집하러 가기" 를 누릅니다. 편집 대상 카드에서 아래 값을 덮는 줄은 색으로 칠합니다.</li>
			<li>"바뀐 점 미리보기" 는 초안 저장입니다. 바뀐 점 화면에서 <b>반영</b>해야 운영 값이 되고, 떠 있는 앱은 refresh 를 받아야 씁니다.</li>
			<li>맨 아래 <b>최종 값</b> 은 이 application 이름 하나로 물었을 때의 값입니다. 앱은 <code>bluesky-project</code> 와 자기 이름을 함께 물으므로, 앱이 실제로 받는 값은 <a class="link" href="/refresh">Pod refresh</a> 의 설정 조회에서 봅니다. 자세한 것은 <a class="link" href="/guide">가이드</a>.</li>
		</ul>
	`)
	<p class="hint mb-2">우선순위가 높은 출처부터 놓습니다. 같은 키가 여러 출처에 있으면 위쪽 출처의 값이 적용됩니다. 편집 대상 아래 출처는 이 화면에서 고칠 수 없고, 카드 오른쪽 "편집하러 가기" 로 그 출처의 편집 화면을 엽니다.</p>
	<details class="config-layer config-target card mb-2" open data-remember-open="edit-target">
		<summary class="cursor-pointer px-3 py-2 text-sm flex flex-wrap items-center gap-2">
			<span class="hint">1</span>
			<span class="mono font-semibold">${target.application()}${target.profile() == null ? "" : "-" + target.profile()}</span>
			<span class="hint">- 이 화면에서 고치는 출처입니다. 아래 모든 출처보다 우선하며, 아래 값을 덮어쓰는 줄은 색으로 표시합니다.</span>
			<span class="badge badge-sm badge-primary ml-auto">편집 중</span>
		</summary>
		<%-- autocomplete=off: 뒤로 왔을 때 브라우저가 옛 글을 새 지문(opened) 옆에 되살리면 바뀐 값을 알아채지 못한다 --%>
		<form method="post" action="/stage" class="flex flex-col gap-3 px-3 pb-3" autocomplete="off" data-keep-text>
			@template._components.ui.targetFields(target = target)
			@template._components.ui.csrf(csrf = csrf)
			<input type="hidden" name="opened" value="${opened}">
			<div class="relative">
				<pre class="config-backdrop" aria-hidden="true" data-target-backdrop></pre>
				<textarea class="textarea mono w-full leading-relaxed relative" name="text" rows="${Math.min(Math.max(lineCount + 2, 12), 40)}"
					spellcheck="false" autocapitalize="off" wrap="off" aria-label="${target.displayName()} 설정" data-original="${original}" data-target-text="${target.application()}${target.profile() == null ? "" : "-" + target.profile()}">${text}</textarea>
			</div>
			<div class="flex flex-wrap items-center gap-2">
				<span class="hint">빈 줄과 # 으로 시작하는 줄은 무시합니다. {cipher} 값은 건드리지 않습니다. <span class="config-edited">초록 띠</span>는 운영 값과 다르게 새로 쓰거나 고친 줄입니다.</span>
				<button type="button" class="btn btn-sm ml-auto" data-sort-lines title="키 알파벳순으로 줄을 정렬합니다. 주석 줄은 바로 아래 키와 함께 움직입니다.">@template._components.btnIcon(name = "sort")알파벳순 정렬</button>
				<button type="submit" class="btn btn-sm btn-primary">@template._components.btnIcon(name = "check")바뀐 점 미리보기</button>
			</div>
			@template._components.alert(hook = "login-lost", hidden = true, cssClass = "", message = "로그인이 풀렸거나 서버에 닿지 않아 보내지 않았습니다. 쓰던 글은 그대로 있습니다. 새 탭에서 로그인한 뒤 다시 누르세요.", action = @`<a class="btn btn-sm" href="/" target="_blank" rel="noopener">새 탭에서 로그인</a>`)
		</form>
	</details>
	<div class="grid gap-2 mb-4" data-layers>
		@for(var item : gg.jte.support.ForSupport.of(layers.reversed()))
			!{var layer = item.get(); var source = layer.source();}
			<details class="config-layer config-readonly card" data-layer="${source.application() + (source.profile() == null ? "" : "-" + source.profile())}" data-remember-open="layer.${source.application() + (source.profile() == null ? "" : "-" + source.profile())}">
				<summary class="cursor-pointer px-3 py-2 text-sm flex flex-wrap items-center gap-2">
					<span class="hint">${item.getIndex() + 2}</span>
					<%-- 이름은 링크가 아니다(누르다 편집 위치를 잃지 않게): 그 출처로 가는 길은 오른쪽 편집 단추 하나 --%>
					<span class="mono">${source.application()}@if(source.profile() != null)<span>-${source.profile()}</span>@endif</span>
					<span class="hint">키 ${layer.values().size()}</span>
					<span class="badge badge-sm badge-ghost empty:hidden" data-hidden-count></span>
					<span class="badge badge-sm badge-outline ml-auto">읽기 전용</span>
					<a class="btn btn-xs" href="/edit?${source.query()}" aria-label="${source.displayName()} 편집하러 가기">@template._components.btnIcon(name = "edit")편집하러 가기</a>
				</summary>
				<pre class="config-lines mono px-3 pb-3" aria-label="${source.displayName()} 운영 값">@for(var entry : new java.util.TreeMap<>(layer.values()).entrySet())<span data-key="${entry.getKey()}">${entry.getKey()}=${entry.getValue()}</span>@endfor@if(layer.values().isEmpty())<span class="hint">값 없음</span>@endif</pre>
			</details>
		@endfor
	</div>
	@template._components.card(title = "최종 값", cssClass = "mt-4", help = "출처 칸은 그 값이 어디서 왔는지, 덮어쓴 값 칸은 같은 키를 가졌지만 적용되지 않은 출처와 그 값입니다. 앱은 bluesky-project 와 자기 이름을 함께 물으므로, 앱이 실제로 받는 값은 Pod refresh 의 설정 조회에서 보세요. {cipher} · {text} 값은 암호문 그대로 보입니다.", body = @`<p class="hint mb-3">${"위 출처들과 이 화면의 글을 적용 순서대로 합친 값입니다. 이 application 이름 하나로 물었을 때의 값이라, 여러 이름을 함께 묻는 앱은 더 많은 값을 받습니다. 글을 고치면 바로 바뀝니다(저장 전 글 포함). 같은 키가 여러 곳에 있으면 덮어쓴 출처와 값도 함께 보여 줍니다."}</p><div class="overflow-x-auto">
		<input type="search" class="input input-sm w-72 mb-3" placeholder="키나 값으로 찾기" aria-label="최종 값에서 찾기" data-final-filter>
		<table class="table table-sm table-fixed min-w-[48rem]" aria-label="최종 값">
			<colgroup><col class="w-[28%]"><col class="w-[34%]"><col class="w-[14%]"><col class="w-[24%]"></colgroup>
			<thead><tr><th>키</th><th>값</th><th>출처</th><th>덮어쓴 값</th></tr></thead>
			<tbody data-final></tbody>
		</table>
	</div>`)
	<script src="/js/editor-lines.js" defer></script>
	<script src="/js/reorder.js" defer></script>
	<script src="/js/config-layers.js" defer></script>
	<script src="/js/keep-text.js" defer></script>
	@template._components.card(title = "값 암호화", cssClass = "mt-4", help = "{cipher} 값은 config server 가 복호화해 평문으로 내려줍니다(예전 방식). {text} 값은 암호문 그대로 내려가고 앱의 bluesky-boot-crypto 가 복호화합니다. 새 비밀값은 {text} 로 넣으세요.", body = @`<p class="hint mb-3">${"비밀값은 앱이 직접 복호화하는 {text} 형식으로 넣습니다. 평문을 입력하면 위 글에 붙여 넣을 암호문을 만들어 줍니다. 평문은 저장하지 않습니다. BLUESKY_BOOT_CRYPTO_CONFIG 가 앱과 같은 키 설정을 가리켜야 앱이 복호화할 수 있습니다."}</p>
		<form method="post" action="/encrypt" class="flex flex-wrap items-center gap-2">
			@template._components.ui.targetFields(target = target)
			@template._components.ui.csrf(csrf = csrf)
			<input type="password" class="input input-sm mono w-72" name="plain" required autocomplete="off" aria-label="암호화할 평문">
			<button type="submit" class="btn btn-sm">@template._components.btnIcon(name = "lock")암호화</button>
		</form>
		@if(encrypted != null)
			<p class="mt-3 text-sm">붙여 넣을 값:</p>
			<code class="mono block break-all select-all" data-encrypted>${encrypted}</code>
		@endif
	`)
	@if(decrypted != null)
		@template._components.card(title = "복호화한 값", cssClass = "mt-4", body = @`<p class="hint mb-3">${"{cipher} 값(config server 가 keystore 로 복호화)과 {text} 같은 bluesky-boot-crypto 값(앱이 직접 복호화)을 복호화해 보여 줍니다. 보기만 할 뿐, 위 글에는 암호문이 그대로 남습니다."}</p><div class="overflow-x-auto">
			<table class="table table-sm" aria-label="복호화한 값">
				<thead><tr><th>키</th><th>값</th></tr></thead>
				<tbody>
				@for(var entry : decrypted)
					<tr>
						<td><code class="mono">${entry.key()}</code></td>
						<td>@if(entry.error() == null)<code class="mono" data-decrypted>${entry.value()}</code>@else<span class="text-error text-sm">풀 수 없음: ${entry.error()}</span>@endif</td>
					</tr>
				@endfor
				@if(decrypted.isEmpty())
					@template._components.emptyState(message = "{cipher} 값이 없습니다.", colspan = 2)
				@endif
				</tbody>
			</table>
		</div>`)
	@endif
`)
