@import io.github.luversof.cloud.config.admin.ConfigTarget
@import io.github.luversof.cloud.config.admin.PreviewService.Runner
@import java.util.List
@param String source
@param String text
@param String error
@param List<Runner> runners
@param List<String> services
@param List<ConfigTarget> targets
@param String saveTarget = null
@param String opened = null
@param org.springframework.security.web.csrf.CsrfToken csrf
<%-- Pod 모듈 편집(1 Config Properties 변경의 다른 입구): 떠 있는 서비스가 실제로 쓰는 bluesky-boot 설정(앱 jar · 공통 설정 포함)에 그 서비스가 받는 출처의
     반영 안 한 초안을 모두 얹어 불러와 고치고 모듈 구성을 본다. 저장소가 아니다: 고친 줄은 고른 곳(서비스가 묻는 application 가운데,
     기본은 전용 대상 {앱 이름} / profile / label)의 초안에 담기고, 이 Pod 반영 목록(2)에서 대상마다 반영한 뒤 Pod refresh(3).
     Config Properties 대상을 불러오거나 직접 쓰면 보기만 한다 --%>
@template._components.ui.layout(title = "Pod 모듈 편집", content = @`
	@template._components.ui.flow(step = 1)
	@template._components.pageHeader(title = "Pod 모듈 편집", description = "떠 있는 Pod 의 bluesky-boot 모듈 설정만 고치는 화면입니다. 그 Pod 가 지금 쓰는 값(앱 안의 값 포함)에 그 Pod 가 받는 출처(application · Bundle)의 반영 안 한 초안을 얹어 불러오고, 모듈마다 적용될 값을 바로 봅니다. 이 화면은 저장소가 아닙니다: 고친 줄을 고른 Config Properties 대상의 초안에 담고, 반영 목록에서 대상마다 반영합니다.", actions = @`
		<a class="btn btn-sm" href="/modules/history">@template._components.btnIcon(name = "history")반영 이력</a>
	`)
	@template._components.alert(tone = "info", message = "bluesky-boot 모듈 설정(core · web · locale 같은 bluesky-boot 모듈 키)만 고칩니다. connection-info · dev-check 같은 별도 라이브러리 키, DB 연결 · 서버 · 앱 고유 설정은 여기서 고치지 못하니 Config Properties 에서 고치세요.", action = @`<a class="btn btn-sm" href="/">@template._components.btnIcon(name = "edit")Config Properties 로</a>`)
	@template._components.guide(title = "Config Properties 와 Pod 모듈 편집의 차이", rememberKey = "properties-kinds", content = @`@template._components.propertiesKinds()`)
	@if(error != null)@template._components.alert(message = error, action = @`<a class="btn btn-sm" href="/modules?source=${java.net.URLEncoder.encode(source, java.nio.charset.StandardCharsets.UTF_8)}" target="_blank" rel="noopener">지금 값을 새 탭에서 열기</a>`)@endif
	<%-- autocomplete=off · opened: 편집 화면(edit.jte)과 같은 까닭 --%>
	<form data-module-form class="flex flex-col gap-4" method="post" action="/modules/stage" autocomplete="off" data-keep-text>
		@template._components.ui.csrf(csrf = csrf)
		<input type="hidden" name="service" data-module-service>
		<input type="hidden" name="opened" value="${opened}">
		<div class="flex flex-wrap items-end gap-3">
			<label class="flex flex-col gap-1 text-sm"><span>편집 기준 @template._components.help(text = "무엇을 기준으로 고칠지 고릅니다. 떠 있는 Pod 는 그 서비스가 지금 쓰는 값(앱 jar · 공통 설정 포함)에 반영 안 한 초안을 얹어 불러오고, 고친 줄을 초안에 담을 수 있습니다. Config Properties 대상은 그 대상의 값을 보기만 합니다. 직접 쓰기는 빈 편집기에서 계산만 해 봅니다.", label = "편집 기준 도움말")</span>
				<select class="input input-sm w-80 max-w-full" data-module-source>
					<option value="">직접 쓰기 (보기만)</option>
					<optgroup label="떠 있는 Pod (고쳐서 초안에 담기)">
					@for(var service : services)
						!{var id = "service:" + service;}
						<option value="${id}" selected="${id.equals(source)}">${service}</option>
					@endfor
					</optgroup>
					<optgroup label="Config Properties (보기만)">
					@for(var target : targets)
						!{var id = "properties:" + target.query();}
						<option value="${id}" selected="${id.equals(source)}">${target.displayName()}</option>
					@endfor
					</optgroup>
				</select>
			</label>
			<a class="btn btn-sm" data-module-edit hidden>@template._components.btnIcon(name = "edit")Config Properties 에서 고치기</a>
			<label class="flex flex-col gap-1 text-sm">profile
				<input class="input input-sm w-40 read-only:opacity-60 read-only:cursor-not-allowed" name="profiles" placeholder="없으면 기본값" autocomplete="off">
			</label>
			<label class="flex flex-col gap-1 text-sm"><span>계산할 bluesky-boot 버전 @template._components.help(text = "모듈 구성을 계산할 Preview Runner 의 bluesky-boot 버전입니다. 불러온 Pod 의 버전을 읽어 오지 못해 직접 고릅니다. 그 서비스가 쓰는 버전과 같은 것을 고르세요.", label = "계산할 bluesky-boot 버전 도움말")</span>
				<select class="input input-sm w-44" name="runner">
				@for(var runner : runners)
					<option value="${runner.instanceId()}">${runner.version()}</option>
				@endfor
				</select>
			</label>
		</div>
		<%-- 떠 있는 서비스를 불러오면 그 서비스가 config server 에 묻는 요청과 그 응답으로 받아 둔 출처(js/modules.js 가 채운다) --%>
		<div class="text-sm rounded-box border border-base-300 px-3 py-2" data-module-request hidden>
			<div class="flex flex-wrap items-center gap-x-2 gap-y-1">
				<span class="font-medium">config 요청 @template._components.help(text = "이 서비스가 뜰 때와 refresh 때 config server 에 보내는 요청입니다. 앱 설정(spring.cloud.config.name · profile · label, 없으면 spring.application.name · 켠 profile · 기본 label)에서 구하고, 주소는 앱의 spring.cloud.config.uri 기준입니다. k8s 안 주소라 브라우저로 바로 열 수 없어, 주소를 누르면 Config Admin 이 같은 요청을 대신 보내 받은 응답을 새 탭에 보입니다(비밀값은 가림). application 이름을 누르면 이 Config Admin 에서 그 이름의 Config Properties(config server 가 주는 값)를 엽니다.", label = "config 요청 도움말")</span>
				<span class="badge badge-sm">GET</span>
				<a class="link mono break-all" target="_blank" rel="noopener" title="config server 응답 보기(새 탭) - k8s 안 주소라 Config Admin 이 대신 읽어 보입니다. 비밀값은 가립니다" data-request-url></a>
			</div>
			<div class="hint flex flex-wrap gap-x-3 gap-y-1 mt-1">
				<span>application <span class="inline-flex flex-wrap gap-1" data-request-application></span></span>
				<span>profile <span class="mono text-base-content" data-request-profile></span></span>
				<span>label <span class="mono text-base-content" data-request-label></span></span>
			</div>
			<details class="mt-1" data-remember-open="module-request-sources">
				<summary class="hint cursor-pointer" data-request-sources-title></summary>
				<ol class="mono text-xs mt-1 grid gap-0.5 list-decimal pl-6" data-request-sources></ol>
			</details>
		</div>
		@template._components.alert(hook = "module-message", hidden = true, cssClass = "")
		@template._components.alert(hook = "module-notice", tone = "success", hidden = true, cssClass = "")
		<div class="grid gap-4 lg:grid-cols-[minmax(0,2fr)_minmax(0,3fr)] items-start">
			<%-- 보기 범위: 모듈 설정만(고쳐서 저장 · 오른쪽 모듈 구성 계산) / 전체 설정(불러온 대상이 쓰는 모든 값, 보기만). 전체 설정은 편집기를 바꾸지 않고 옆 목록으로 보인다(js/modules.js) --%>
			@template._components.card(title = "bluesky-boot 모듈 설정", cssClass = "min-w-0", help = "비어 있을 때 Tab 을 누르면 예시가 채워집니다. 한 줄에 key=value 하나. 키나 값을 치면 후보가 뜹니다. ↑ ↓ 로 고르고 Enter 나 Tab 으로 넣습니다. Ctrl+Space 로 언제든 후보를 엽니다. # 으로 시작하는 줄은 무시합니다. 전체 설정은 불러온 대상이 쓰는 모든 값을 보기만 합니다.", actions = @`<div class="tabs tabs-box" role="tablist" aria-label="설정 보기 범위"><button type="button" class="tab" role="tab" aria-selected="true" data-module-scope="module">모듈 설정만<span class="badge badge-sm badge-success ml-1.5" data-scope-count="module" hidden></span></button><button type="button" class="tab" role="tab" aria-selected="false" data-module-scope="all">전체 설정<span class="badge badge-sm badge-success ml-1.5" data-scope-count="all" hidden></span></button></div>`, body = @`<div data-scope-view="module">
				<div class="relative" data-module-editor>
					<pre class="config-backdrop" aria-hidden="true"></pre>
					<textarea class="textarea mono w-full leading-relaxed relative" name="text" rows="22" wrap="off" spellcheck="false" autocapitalize="off" autocomplete="off" aria-label="bluesky-boot 설정" aria-autocomplete="list" aria-controls="module-suggest" placeholder="${"bluesky-boot.core.module-names=board,blog\nbluesky-boot.web.domain.modules.board.web=https://board.example.com"}" data-module-text>${text}</textarea>
					<ul id="module-suggest" class="combobox-list module-suggest" role="listbox" aria-label="후보" data-module-suggest hidden></ul>
				</div>
				<p class="hint mt-2"><span class="config-edited">초록 띠</span>는 서비스가 지금 쓰는 값과 다른 줄입니다(반영 안 한 초안 · 여기서 고친 줄). 줄 앞 표식이 어느 초안인지 알려 주고, 같은 키는 우선순위가 가장 높은 초안만 보입니다. 초안에 담기는 여기서 고친 줄(✎)만 담습니다.</p>
			</div>
			<div data-scope-view="all" hidden>
				<div class="relative">
					<pre class="relative mono text-sm leading-relaxed rounded-box border border-base-300 p-3 h-[34rem] overflow-auto" tabindex="0" aria-label="전체 설정" data-module-all></pre>
				</div>
				<p class="hint mt-2">불러온 대상이 쓰는 모든 값입니다(보기만). 떠 있는 서비스는 값이 이긴 출처(# 줄, 위가 우선)마다 묶고 비밀값은 숨깁니다. 반영 안 한 초안(모듈 설정이 아닌 키 포함) · 모듈 설정에서 고친 값은 맨 위 묶음에 <span class="config-edited">초록</span>으로 그 초안 위치를 달고, 그래서 바뀌는 지금 값은 <span class="config-removed">빨강</span>으로 칠합니다. 여기서는 고치지 않습니다: bluesky-boot 모듈 설정은 모듈 설정만에서, 그 밖의 키는 그 값이 든 Config Properties 대상(아래 범례 링크)에서 고칩니다.</p>
			</div>
			<%-- 줄 앞 표식 풀이(js/modules.js): 초안 위치 번호(우선순위 높은 곳이 1, 같은 키는 가장 높은 것만) · ✎ 여기서 고친 줄 · ! 앞선 출처가 쥔 키. 두 보기 범위가 함께 쓴다. 서비스를 불러왔을 때만 --%>
			<div class="hint mt-2" data-module-draft-legend hidden><ul class="grid gap-1"></ul></div>
			`)
			@template._components.card(title = "모듈 구성", cssClass = "min-w-0", actions = @`<div class="tabs tabs-box" role="tablist" aria-label="모듈 구성 보기 방식"><button type="button" class="tab" role="tab" aria-selected="true" data-module-by="module">모듈별</button><button type="button" class="tab" role="tab" aria-selected="false" data-module-by="property">Properties별</button></div><label class="flex items-center gap-1.5 text-sm"><input type="checkbox" data-module-own> 모듈마다 다른 값만</label>`, body = @`<div class="flex items-center gap-3 mb-3">
					@template._components.allToggle(scope = ".card", items = "[data-by='module'] [data-module-view='module'] .module-item, [data-by='property'] [data-module-view='property'] .module-item", what = "모듈 구성")
					<input type="search" class="input input-sm flex-1 min-w-0 max-w-sm" placeholder="모듈, 키, 값 검색" autocomplete="off" aria-label="모듈 구성 검색" data-module-filter>
					<span class="hint whitespace-nowrap" role="status" data-module-found></span>
				</div>
				<div data-module-result data-by="module" aria-live="polite">
				@template._components.emptyState(message = "왼쪽에 설정을 쓰거나 기존 설정을 불러오면 여기에 모듈마다 적용될 값이 나옵니다.")
			</div>`)
		</div>
		<%-- 초안에 담기: 여기서 고친 줄만 고른 곳의 초안에 넣고 이 Pod 반영 목록(2)으로 간다. 담을 수 있는 서비스를 불러왔을 때만 보인다 --%>
		<div class="sticky bottom-0 z-10" data-module-save-bar hidden>
			@template._components.card(body = @`<div class="flex flex-wrap items-center gap-3">
				<label class="flex items-center gap-2 text-sm">담을 곳 @template._components.help(text = "여기서 고친 줄을 넣을 Config Properties 대상입니다. 이 서비스가 config server 에 묻는 application 가운데 고릅니다(위가 우선). 전용 대상은 이 서비스만, 함께 묻는 application(예: bluesky-project)은 그것을 묻는 모든 서비스에 적용됩니다. 위 대상에 같은 키가 있으면 아래 대상에 넣어도 가려지므로 막습니다.", label = "담을 곳 도움말")
					<select class="select select-sm mono w-auto" name="target" aria-label="담을 곳" data-module-target data-initial="${saveTarget}"></select></label>
				<span class="hint basis-full order-last">여기서 고친 줄만 담고(다른 대상의 초안은 그대로), 지운 줄은 원래 출처의 값으로 돌아갑니다. 담은 뒤 반영 목록에서 초안이 있는 대상마다 반영하고 Pod refresh 해야 앱이 씁니다.</span>
				<button type="submit" class="btn btn-sm btn-primary" data-module-save>@template._components.btnIcon(name = "check")초안에 담기</button>
				<a class="btn btn-sm" data-module-drafts-link>@template._components.btnIcon(name = "arrow-right")반영 목록</a>
			</div>
			@template._components.alert(hook = "login-lost", hidden = true, cssClass = "mt-3", message = "로그인이 풀렸거나 서버에 닿지 않아 보내지 않았습니다. 쓰던 글은 그대로 있습니다. 새 탭에서 로그인한 뒤 다시 누르세요.", action = @`<a class="btn btn-sm" href="/" target="_blank" rel="noopener">새 탭에서 로그인</a>`)`)
		</div>
	</form>
	<script src="/js/editor-lines.js" defer></script>
	<script src="/js/modules.js" defer></script>
	<script src="/js/keep-text.js" defer></script>
`)
