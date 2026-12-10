@import io.github.luversof.cloud.config.admin.ConfigTarget
@param ConfigTarget target
@param String text
@param String error
@param int changeCount
@param java.util.List<String> bundles
@param java.util.List<io.github.luversof.cloud.config.admin.PreviewService.Layer> layers
@param io.github.luversof.cloud.config.admin.ConfigDirectory.View directory
@param java.util.List<String> profiles
@param boolean bundlesSaved = false
@param String encrypted = null
@param java.util.List<io.github.luversof.cloud.config.admin.BundleService.Change> bundleHistory
@param java.util.List<String> labels
@param java.util.List<io.github.luversof.cloud.config.admin.CipherService.Decrypted> decrypted
@param org.springframework.security.web.csrf.CsrfToken csrf
!{var lineCount = text.isEmpty() ? 0 : text.split("\n").length;}
@template._components.ui.layout(title = target.displayName(), content = @`
	@template._components.ui.pageHeader(title = target.displayName(), heading = @`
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
			<noscript><button type="submit" class="btn btn-sm">열기</button></noscript>
		</form>
		<dialog class="card p-4 w-80" aria-labelledby="new-name-title" data-new-dialog>
			<form method="dialog" class="flex flex-col gap-3">
				<h2 class="font-semibold" id="new-name-title" data-new-title></h2>
				<input class="input mono w-full" name="name" required maxlength="50" pattern="[A-Za-z0-9._\-]+" autocomplete="off" aria-describedby="new-name-hint">
				<p class="hint" id="new-name-hint" data-new-hint>영문 · 숫자 · . _ - 만 씁니다. 값을 저장하기 전엔 DB 에 생기지 않습니다.</p>
				<div class="flex justify-end gap-2">
					<button type="button" class="btn btn-sm btn-ghost" value="cancel" data-new-cancel>취소</button>
					<button type="submit" class="btn btn-sm btn-primary" value="ok">열기</button>
				</div>
			</form>
		</dialog>
	`, description = "한 줄에 key=value 하나씩 고칩니다. 줄을 지우면 그 키를 삭제합니다. 미리보기에서 바뀐 점을 확인한 뒤 반영합니다.",
		actions = @`
		@if(changeCount > 0)<a class="btn btn-sm" href="/diff?${target.query()}">반영 안 한 변경 (${changeCount})</a>@endif
		@if(decrypted == null)<a class="btn btn-sm btn-ghost" href="/edit?${target.query()}&decrypt=true">복호화해서 보기</a>@else<a class="btn btn-sm btn-ghost" href="/edit?${target.query()}">암호문만 보기</a>@endif
		<a class="btn btn-sm btn-ghost" href="/history?${target.query()}">반영 이력</a>
	`)
	@if(error != null)
		<div class="alert alert-error mb-4" role="alert"><span class="min-w-0 flex-1">${error}</span></div>
	@endif
	@if(bundlesSaved)
		<div class="alert alert-info mb-4" role="status"><span class="min-w-0 flex-1">Bundle 을 바꿨습니다. 앱이 바로 쓰려면 refresh 를 보내세요.</span><a class="btn btn-sm" href="/refresh?${target.query()}">refresh 보내기</a></div>
	@endif
	@if(!target.application().equals(directory.common().name()) && !directory.isBundle(target.application()))
		<form method="post" action="/bundles" class="flex flex-wrap items-center gap-2 mb-4" aria-label="함께 받는 Bundle" data-bundle-tags>
			@template._components.ui.targetFields(target = target)
			@template._components.ui.csrf(csrf = csrf)
			<input type="hidden" name="text">
			<span class="text-sm font-semibold">Bundle</span>
			@for(var item : gg.jte.support.ForSupport.of(bundles))
				!{var name = item.get();}
				<span class="badge gap-0.5 pr-0.5" data-bundle="${name}">
					<button type="button" class="btn btn-xs btn-ghost px-1" data-move="-1" aria-label="${name} 앞으로" disabled="${item.isFirst()}">‹</button>
					<span class="mono">${name}</span>
					<button type="button" class="btn btn-xs btn-ghost px-1" data-move="1" aria-label="${name} 뒤로" disabled="${item.isLast()}">›</button>
					<button type="button" class="btn btn-xs btn-ghost px-1" data-remove aria-label="${name} 빼기">×</button>
				</span>
			@endfor
			!{var addable = directory.bundles().stream().map(entry -> entry.name()).filter(name -> !bundles.contains(name)).toList();}
			@if(!addable.isEmpty())
				<select class="input mono w-auto h-7 py-0 pr-8 text-sm" aria-label="Bundle 추가" data-add>
					<option value="">+ Bundle 추가</option>
					@for(var name : addable)<option value="${name}">${name}</option>@endfor
				</select>
			@elseif(bundles.isEmpty())
				<span class="hint">정의한 Bundle 이 없습니다. <a class="link" href="/bundle-list">Bundle 메뉴</a>에서 먼저 만드세요.</span>
			@endif
			<span class="hint">뒤가 이깁니다. 모든 profile · label 에 함께 적용되고, 바꾸면 바로 저장됩니다.</span>
		</form>
		@if(!bundleHistory.isEmpty())
			<details class="mb-4 text-sm" data-bundle-history>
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
	<p class="hint mb-2">아래 순서로 읽어 합칩니다. 같은 키는 아래쪽 값이 이깁니다. 위 출처는 이 화면에서 고치지 않습니다 - 이름을 누르면 그 출처를 엽니다.</p>
	<div class="grid gap-2 mb-3" data-layers>
		@for(var item : gg.jte.support.ForSupport.of(layers))
			!{var layer = item.get(); var source = layer.source();}
			<details class="config-layer config-readonly card" data-layer="${source.application() + (source.profile() == null ? "" : "-" + source.profile())}">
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
	<details class="config-layer config-target card mb-4" open>
		<summary class="cursor-pointer px-3 py-2 text-sm flex flex-wrap items-center gap-2">
			<span class="hint">${layers.size() + 1}</span>
			<span class="mono font-semibold">${target.application()}${target.profile() == null ? "" : "-" + target.profile()}</span>
			<span class="hint">- 이 화면에서 고치는 출처, 위 출처를 모두 이깁니다. 위 값을 덮어쓰는 줄은 색으로 표시합니다.</span>
			<span class="badge badge-sm badge-primary ml-auto">편집 중</span>
		</summary>
		<form method="post" action="/stage" class="flex flex-col gap-3 px-3 pb-3">
			@template._components.ui.targetFields(target = target)
			@template._components.ui.csrf(csrf = csrf)
			<div class="relative">
				<pre class="config-backdrop" aria-hidden="true" data-target-backdrop></pre>
				<textarea class="textarea mono w-full leading-relaxed relative" name="text" rows="${Math.min(Math.max(lineCount + 2, 12), 40)}"
					spellcheck="false" autocapitalize="off" wrap="off" aria-label="${target.displayName()} 설정" data-target-text="${target.application()}${target.profile() == null ? "" : "-" + target.profile()}">${text}</textarea>
			</div>
			<div class="flex flex-wrap items-center gap-2">
				<span class="hint">빈 줄과 # 으로 시작하는 줄은 건너뜁니다. {cipher} 값은 그대로 둡니다.</span>
				<button type="button" class="btn btn-sm btn-ghost ml-auto" data-sort-lines title="키 알파벳순으로 줄을 정렬합니다. 주석 줄은 바로 아래 키와 함께 움직입니다.">알파벳순 정렬</button>
				<button type="submit" class="btn btn-sm btn-primary">바뀐 점 미리보기</button>
			</div>
		</form>
	</details>
	@template._components.ui.card(title = "최종 값", description = "위 출처와 이 화면의 글을 받는 순서대로 합친, 앱이 실제로 받는 값입니다. 고치는 대로 바뀝니다(저장 전 글 포함). 같은 키가 여러 곳에 있으면 덮어쓴 출처와 값을 함께 보입니다.", cssClass = "mt-4 overflow-x-auto", content = @`
		<input type="search" class="input input-sm w-72 mb-3" placeholder="키나 값으로 찾기" aria-label="최종 값에서 찾기" data-final-filter>
		<table class="table table-sm table-fixed min-w-[48rem]" aria-label="최종 값">
			<colgroup><col class="w-[28%]"><col class="w-[34%]"><col class="w-[14%]"><col class="w-[24%]"></colgroup>
			<thead><tr><th>키</th><th>값</th><th>출처</th><th>덮어쓴 값</th></tr></thead>
			<tbody data-final></tbody>
		</table>
	`)
	<script src="/js/config-layers.js"></script>
	@template._components.ui.card(title = "값 암호화", description = "비밀값은 config server 가 풀지 않고 앱이 직접 푸는 {text} 형식으로 넣습니다. 평문을 넣으면 위 글에 붙여 넣을 key=값의 값을 만들어 줍니다. 평문은 저장하지 않습니다. 앱과 같은 BLUESKY_BOOT_CRYPTO_PASSWORD · SALT 를 써야 앱이 풉니다.", cssClass = "mt-4", content = @`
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
		@template._components.ui.card(title = "복호화한 값", description = "{cipher} 값(config server 가 keystore 로 푼다)과 {text} 같은 bluesky-boot-crypto 값(앱이 직접 푼다)을 푼 값입니다. 읽기만 합니다 - 위 글에는 암호문 그대로 둡니다.", cssClass = "mt-4 overflow-x-auto", content = @`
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
					@template._components.ui.emptyState(message = "{cipher} 값이 없습니다.", colspan = 2)
				@endif
				</tbody>
			</table>
		`)
	@endif
`)
