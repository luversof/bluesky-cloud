@import io.github.luversof.cloud.config.admin.ConfigTarget
@param ConfigTarget target
@param String text
@param String original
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
@param java.util.List<io.github.luversof.cloud.config.admin.PreviewService.Runner> runners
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
			@template._components.help(text = "application · profile · label 을 골라 편집할 대상을 정합니다. 앱은 spring.cloud.config.name(bluesky 앱은 bluesky-project), spring.profiles.active, label(기본 master) 에 맞는 값을 받습니다. (profile 없음)은 모든 profile 이 함께 쓰는 값입니다.", label = "대상 고르기 도움말", alignEnd = true)
			!{var callPath = "/" + target.application() + "/" + (target.profile() == null ? "default" : target.profile()) + "/" + target.label();}
			<a class="link mono text-xs font-normal ml-1 whitespace-nowrap" href="${configServerUrl + callPath}" target="_blank" rel="noopener" title="${configServerUrl + callPath} - Config Server 가 이 대상에 내려주는 값(JSON)을 새 탭에서 엽니다" data-call-url>${callPath} ↗</a>
			<noscript><button type="submit" class="btn btn-sm">열기</button></noscript>
		</form>
		@template._components.ui.nameDialog(id = "new-name")
	`, description = "한 줄에 key=value 하나씩 씁니다. 줄을 지우면 그 키가 삭제됩니다. 바뀐 점을 확인한 뒤 반영하세요.",
		actions = @`
		@if(changeCount > 0)<a class="btn btn-sm" href="/diff?${target.query()}">반영 안 한 변경 (${changeCount})</a>@endif
		@if(decrypted == null)<a class="btn btn-sm" href="/edit?${target.query()}&decrypt=true">복호화해서 보기</a>@else<a class="btn btn-sm" href="/edit?${target.query()}">암호문만 보기</a>@endif
		<a class="btn btn-sm" href="/history?${target.query()}">반영 이력</a>
	`)
	@if(error != null)
		@template._components.alert(message = error)
	@endif
	@if(bundlesSaved)
		@template._components.alert(message = "Bundle 을 바꿨습니다. 앱이 바로 쓰려면 refresh 를 요청하세요.", tone = "info", action = @`<a class="btn btn-sm" href="/refresh?${target.query()}">refresh 요청</a>`)
	@endif
	@if(!target.application().equals(directory.common().name()) && !directory.isBundle(target.application()))
		<form method="post" action="/bundles" class="flex flex-wrap items-center gap-2 mb-4" aria-label="함께 받는 Bundle" data-bundle-tags>
			@template._components.ui.targetFields(target = target)
			@template._components.ui.csrf(csrf = csrf)
			<input type="hidden" name="text">
			<span class="text-sm font-semibold">Bundle @template._components.help(text = "이 앱이 함께 받는 Bundle 입니다. 같은 키가 여러 Bundle 에 있으면 뒤쪽 Bundle 의 값이 적용되고, 앱 자신의 값은 모든 Bundle 보다 우선합니다. profile · label 과 상관없이 앱 전체에 적용되며, 저장하면 바로 쓰입니다(실행 중인 앱은 refresh 해야 반영).", label = "Bundle 도움말")</span>
			@for(var item : gg.jte.support.ForSupport.of(bundles))
				!{var name = item.get();}
				<span class="badge gap-0.5 pr-0.5" data-bundle="${name}">
					<button type="button" class="icon-btn" data-move="-1" aria-label="${name} 앞으로" disabled="${item.isFirst()}">‹</button>
					<span class="mono">${name}</span>
					<button type="button" class="icon-btn" data-move="1" aria-label="${name} 뒤로" disabled="${item.isLast()}">›</button>
					<button type="button" class="icon-btn" data-remove aria-label="${name} 빼기">×</button>
				</span>
			@endfor
			!{var addable = directory.bundles().stream().map(entry -> entry.name()).filter(name -> !bundles.contains(name)).toList();}
			@if(!addable.isEmpty())
				<select class="input mono w-auto h-7 py-0 pr-8 text-sm" aria-label="Bundle 추가" data-add>
					<option value="">+ Bundle 추가</option>
					@for(var name : addable)<option value="${name}">${name}</option>@endfor
				</select>
			@elseif(bundles.isEmpty())
				<span class="hint">정의한 Bundle 이 없습니다. <a class="link" href="/">Properties 목록</a>의 "+ Bundle" 로 먼저 만드세요.</span>
			@endif
			<span class="hint">같은 키는 뒤쪽 Bundle 값이 적용됩니다. 모든 profile · label 에 함께 적용되고, 바꾸면 바로 저장됩니다.</span>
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
							<td class="mono">@if(change.before().isEmpty())<span class="hint">없음</span>@else${String.join(" → ", change.before())}@endif</td>
							<td class="mono">@if(change.after().isEmpty())<span class="hint">없음</span>@else${String.join(" → ", change.after())}@endif</td>
							<td class="text-right">
								@if(!change.before().equals(bundles))
									<form method="post" action="/bundles">
										@template._components.ui.targetFields(target = target)
										@template._components.ui.csrf(csrf = csrf)
										<input type="hidden" name="text" value="${String.join("\n", change.before())}">
										<button type="submit" class="btn btn-xs">전으로 되돌리기</button>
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
			<li>아래 카드들은 앱이 값을 받는 순서입니다: 공통 설정 → Bundle → 앱, 그다음 같은 순서로 profile 붙은 값. 같은 키는 아래 카드의 값이 적용됩니다.</li>
			<li>위 카드(점선)는 읽기 전용입니다. 이름을 누르면 그 출처를 편집합니다. 편집 대상 카드에서 위 값을 덮는 줄은 색으로 칠합니다.</li>
			<li>"바뀐 점 미리보기" 는 초안 저장입니다. 바뀐 점 화면에서 <b>반영</b>해야 운영 값이 되고, 떠 있는 앱은 refresh 를 받아야 씁니다.</li>
			<li>맨 아래 <b>최종 값</b> 이 이 대상으로 앱이 받을 값입니다. 자세한 것은 <a class="link" href="/guide">가이드</a>.</li>
		</ul>
	`)
	<p class="hint mb-2">아래 순서대로 읽어 합칩니다. 같은 키가 여러 출처에 있으면 아래쪽 출처의 값이 적용됩니다. 위쪽 출처는 이 화면에서 고칠 수 없고, 이름을 누르면 그 출처의 편집 화면이 열립니다.</p>
	<div class="grid gap-2 mb-3" data-layers>
		@for(var item : gg.jte.support.ForSupport.of(layers))
			!{var layer = item.get(); var source = layer.source();}
			<details class="config-layer config-readonly card" data-layer="${source.application() + (source.profile() == null ? "" : "-" + source.profile())}" data-remember-open="layer.${source.application() + (source.profile() == null ? "" : "-" + source.profile())}">
				<summary class="cursor-pointer px-3 py-2 text-sm flex flex-wrap items-center gap-2">
					<span class="hint">${item.getIndex() + 1}</span>
					<a class="mono link" href="/edit?${source.query()}">${source.application()}@if(source.profile() != null)<span>-${source.profile()}</span>@endif</a>
					<span class="hint">키 ${layer.values().size()}</span>
					<span class="badge badge-sm badge-ghost empty:hidden" data-hidden-count></span>
					<span class="badge badge-sm badge-outline ml-auto">읽기 전용 · 편집 대상 아님</span>
				</summary>
				<pre class="config-lines mono px-3 pb-3" aria-label="${source.displayName()} 운영 값">@for(var entry : new java.util.TreeMap<>(layer.values()).entrySet())<span data-key="${entry.getKey()}">${entry.getKey()}=${entry.getValue()}</span>@endfor@if(layer.values().isEmpty())<span class="hint">값 없음</span>@endif</pre>
			</details>
		@endfor
	</div>
	<details class="config-layer config-target card mb-4" open data-remember-open="edit-target">
		<summary class="cursor-pointer px-3 py-2 text-sm flex flex-wrap items-center gap-2">
			<span class="hint">${layers.size() + 1}</span>
			<span class="mono font-semibold">${target.application()}${target.profile() == null ? "" : "-" + target.profile()}</span>
			<span class="hint">- 이 화면에서 고치는 출처입니다. 위의 모든 출처보다 우선하며, 위 값을 덮어쓰는 줄은 색으로 표시합니다.</span>
			<span class="badge badge-sm badge-primary ml-auto">편집 중</span>
		</summary>
		<%-- 편집기 옆 모듈 구성 판(_components/ui/modulePanel, js/modules.js): 글의 bluesky-boot 설정에 공통 설정 · Bundle 을 깔아 모듈마다 적용될 값.
		     bluesky-boot 키 자동완성 · 모듈 복사도 이 편집기에서 한다 --%>
		<form method="post" action="/stage" class="flex flex-col gap-3 px-3 pb-3" data-module-form>
			@template._components.ui.targetFields(target = target)
			@template._components.ui.csrf(csrf = csrf)
			<input type="hidden" name="profiles" value="${target.profileKey()}">
			@template._components.alert(hook = "module-message", hidden = true, cssClass = "")
			@template._components.alert(hook = "module-notice", tone = "success", hidden = true, cssClass = "")
			<div class="grid gap-4 xl:grid-cols-[minmax(0,1fr)_minmax(0,1fr)] items-start">
				<div class="flex flex-col gap-3 min-w-0">
					<div class="relative" data-module-editor>
						<pre class="config-backdrop" aria-hidden="true" data-target-backdrop></pre>
						<textarea class="textarea mono w-full leading-relaxed relative" name="text" rows="${Math.min(Math.max(lineCount + 2, 12), 40)}"
							spellcheck="false" autocapitalize="off" autocomplete="off" wrap="off" aria-label="${target.displayName()} 설정" aria-autocomplete="list" aria-controls="module-suggest" data-original="${original}" data-target-text="${target.application()}${target.profile() == null ? "" : "-" + target.profile()}" data-module-text>${text}</textarea>
						<ul id="module-suggest" class="combobox-list module-suggest" role="listbox" aria-label="후보" data-module-suggest hidden></ul>
					</div>
					<div class="flex flex-wrap items-center gap-2">
						<span class="hint">빈 줄과 # 으로 시작하는 줄은 무시합니다. {cipher} 값은 건드리지 않습니다. bluesky-boot 키 · 값은 치면 후보가 뜹니다(Ctrl+Space). <span class="config-edited">초록 띠</span>는 운영 값과 다르게 새로 쓰거나 고친 줄입니다.</span>
						<button type="button" class="btn btn-sm ml-auto" data-sort-lines title="키 알파벳순으로 줄을 정렬합니다. 주석 줄은 바로 아래 키와 함께 움직입니다.">알파벳순 정렬</button>
						<button type="submit" class="btn btn-sm btn-primary" data-module-save>바뀐 점 미리보기</button>
					</div>
				</div>
				@template._components.ui.modulePanel(runners = runners)
			</div>
		</form>
	</details>
	@template._components.card(title = "최종 값", cssClass = "mt-4", help = "출처 칸은 그 값이 어디서 왔는지, 덮어쓴 값 칸은 같은 키를 가졌지만 적용되지 않은 출처와 그 값입니다. Bundle 이나 공통 설정을 열었다면 그 출처까지만 합친 값이므로, 앱이 실제로 받는 값은 앱을 열어서 보세요. {cipher} · {text} 값은 암호문 그대로 보입니다.", body = @`<p class="hint mb-3">${"위 출처들과 이 화면의 글을 적용 순서대로 합친 값, 곧 앱이 실제로 받는 값입니다. 글을 고치면 바로 바뀝니다(저장 전 글 포함). 같은 키가 여러 곳에 있으면 덮어쓴 출처와 값도 함께 보여 줍니다."}</p><div class="overflow-x-auto">
		<input type="search" class="input input-sm w-72 mb-3" placeholder="키나 값으로 찾기" aria-label="최종 값에서 찾기" data-final-filter>
		<table class="table table-sm table-fixed min-w-[48rem]" aria-label="최종 값">
			<colgroup><col class="w-[28%]"><col class="w-[34%]"><col class="w-[14%]"><col class="w-[24%]"></colgroup>
			<thead><tr><th>키</th><th>값</th><th>출처</th><th>덮어쓴 값</th></tr></thead>
			<tbody data-final></tbody>
		</table>
	</div>`)
	<script src="/js/editor-lines.js" defer></script>
	<script src="/js/config-layers.js" defer></script>
	<script src="/js/modules.js" defer></script>
	@template._components.card(title = "값 암호화", cssClass = "mt-4", help = "{cipher} 값은 config server 가 복호화해 평문으로 내려줍니다(예전 방식). {text} 값은 암호문 그대로 내려가고 앱의 bluesky-boot-crypto 가 복호화합니다. 새 비밀값은 {text} 로 넣으세요.", body = @`<p class="hint mb-3">${"비밀값은 앱이 직접 복호화하는 {text} 형식으로 넣습니다. 평문을 입력하면 위 글에 붙여 넣을 암호문을 만들어 줍니다. 평문은 저장하지 않습니다. 앱과 같은 BLUESKY_BOOT_CRYPTO_PASSWORD · SALT 를 써야 앱이 복호화할 수 있습니다."}</p>
		<form method="post" action="/encrypt" class="flex flex-wrap items-center gap-2">
			@template._components.ui.targetFields(target = target)
			@template._components.ui.csrf(csrf = csrf)
			<input type="password" class="input input-sm mono w-72" name="plain" required autocomplete="off" aria-label="암호화할 평문">
			<button type="submit" class="btn btn-sm">암호화</button>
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
