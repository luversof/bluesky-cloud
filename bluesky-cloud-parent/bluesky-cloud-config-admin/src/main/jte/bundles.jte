@import io.github.luversof.cloud.config.admin.ConfigTarget
@param ConfigTarget target
@param String text
@param String error
@param java.util.List<String> available
@param org.springframework.security.web.csrf.CsrfToken csrf
@template._components.ui.layout(title = "Bundle · " + target.application(), content = @`
	@template._components.ui.pageHeader(title = target.application() + " 의 Bundle", description = "이 앱이 함께 받는 Bundle 을 한 줄에 하나씩 적습니다. 뒤에 적은 Bundle 이 앞의 Bundle 을 이기고, 앱 자신의 값은 모든 Bundle 을 이깁니다. profile · label 은 앱 요청 그대로 따라갑니다.",
		breadcrumb = @`@template._components.ui.breadcrumb(target = target, current = "Bundle")`)
	@if(error != null)
		<div class="alert alert-error mb-4" role="alert"><span class="min-w-0 flex-1">${error}</span></div>
	@endif
	@template._components.ui.card(content = @`
		<form method="post" action="/bundles" class="flex flex-col gap-3">
			@template._components.ui.targetFields(target = target)
			@template._components.ui.csrf(csrf = csrf)
			<textarea class="textarea mono w-full leading-relaxed" name="text" rows="8"
				spellcheck="false" autocapitalize="off" aria-label="${target.application()} 의 Bundle">${text}</textarea>
			<p class="text-sm" data-available-bundles>
				넣을 수 있는 Bundle:
				@for(var bundle : available)
					<code class="mono">${bundle}</code>
				@endfor
				@if(available.isEmpty())<span class="hint">없음 - </span>@endif
				<a class="link" href="/bundle-list">Bundle 추가</a>
			</p>
			<div class="flex flex-wrap items-center gap-2">
				<span class="hint">Bundle 의 값은 그 이름을 application 으로 열어 편집합니다. 저장하면 곧바로 config server 가 씁니다.</span>
				<button type="submit" class="btn btn-sm btn-primary ml-auto">저장</button>
			</div>
		</form>
	`)
`)
