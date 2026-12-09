@import io.github.luversof.cloud.config.admin.ConfigTarget
@param ConfigTarget target
@param String text
@param String error
@param int changeCount
@param java.util.List<String> bundles
@param java.util.List<io.github.luversof.cloud.config.admin.CipherService.Decrypted> decrypted
@param org.springframework.security.web.csrf.CsrfToken csrf
!{var lineCount = text.isEmpty() ? 0 : text.split("\n").length;}
@template._components.ui.layout(title = target.displayName(), content = @`
	@template._components.ui.pageHeader(title = target.displayName(), description = "한 줄에 key=value 하나씩 고칩니다. 줄을 지우면 그 키를 삭제합니다. 미리보기에서 바뀐 점을 확인한 뒤 반영합니다.",
		breadcrumb = @`@template._components.ui.breadcrumb(target = target)`, actions = @`
		@if(changeCount > 0)<a class="btn btn-sm" href="/diff?${target.query()}">반영 안 한 변경 (${changeCount})</a>@endif
		@if(decrypted == null)<a class="btn btn-sm btn-ghost" href="/edit?${target.query()}&decrypt=true">복호화해서 보기</a>@else<a class="btn btn-sm btn-ghost" href="/edit?${target.query()}">암호문만 보기</a>@endif
		<a class="btn btn-sm btn-ghost" href="/bundles?${target.query()}">Bundle (${bundles.size()})</a>
		<a class="btn btn-sm btn-ghost" href="/history?${target.query()}">반영 이력</a>
	`)
	@if(!bundles.isEmpty())
		<p class="hint mb-3">함께 받는 Bundle(뒤가 이김): <span class="mono">${String.join(" → ", bundles)}</span>. 여기 값은 모든 Bundle 을 이깁니다.</p>
	@endif
	@if(error != null)
		<div class="alert alert-error mb-4" role="alert"><span class="min-w-0 flex-1">${error}</span></div>
	@endif
	@template._components.ui.card(content = @`
		<form method="post" action="/stage" class="flex flex-col gap-3">
			@template._components.ui.targetFields(target = target)
			@template._components.ui.csrf(csrf = csrf)
			<textarea class="textarea mono w-full leading-relaxed" name="text" rows="${Math.min(Math.max(lineCount + 2, 12), 40)}"
				spellcheck="false" autocapitalize="off" wrap="off" aria-label="${target.displayName()} 설정">${text}</textarea>
			<div class="flex flex-wrap items-center gap-2">
				<span class="hint">빈 줄과 # 으로 시작하는 줄은 건너뜁니다. {cipher} 값은 그대로 둡니다.</span>
				<button type="submit" class="btn btn-sm btn-primary ml-auto">바뀐 점 미리보기</button>
			</div>
		</form>
	`)
	@if(decrypted != null)
		@template._components.ui.card(title = "복호화한 값", description = "{cipher} 값을 config server 와 같은 keystore 로 푼 값입니다. 읽기만 합니다 - 위 글에는 암호문 그대로 둡니다.", cssClass = "mt-4 overflow-x-auto", content = @`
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
