@import io.github.luversof.cloud.config.admin.ConfigTarget
@import io.github.luversof.cloud.config.admin.PreviewService.Runner
@import java.util.List
@param String source
@param String text
@param String error
@param List<Runner> runners
@param List<String> services
@param List<ConfigTarget> targets
@param org.springframework.security.web.csrf.CsrfToken csrf
<%-- Pod Properties 편집: 떠 있는 서비스가 실제로 쓰는 bluesky-boot 설정(앱 jar · 공통 설정 포함)을 불러와 고치고 모듈 구성을 본다.
     저장하면 그 서비스 전용 config 대상({앱 이름} / profile / label)의 초안이 되고 바뀐 점 → 반영 → Pod refresh 로 이어진다.
     Config Properties 대상을 불러오거나 직접 쓰면 보기만 한다 --%>
@template._components.ui.layout(title = "Pod Properties 편집", content = @`
	@template._components.ui.flow(step = 2)
	@template._components.pageHeader(title = "Pod Properties 편집", description = "떠 있는 서비스가 실제로 쓰는 bluesky-boot 설정(앱 안의 값 포함)을 불러와 고치고, 모듈마다 적용될 값을 바로 봅니다. 저장하면 그 서비스만 읽는 전용 대상에 바꾼 줄만 들어갑니다.", actions = @`
		<a class="btn btn-sm" href="/modules/history">@template._components.btnIcon(name = "history")반영 이력</a>
	`)
	@template._components.guide(title = "Config Properties 와 Pod Properties 의 차이", rememberKey = "properties-kinds", content = @`@template._components.propertiesKinds()`)
	@if(error != null)@template._components.alert(message = error)@endif
	<form data-module-form class="flex flex-col gap-4" method="post" action="/modules/stage">
		@template._components.ui.csrf(csrf = csrf)
		<input type="hidden" name="service" data-module-service>
		<div class="flex flex-wrap items-end gap-3">
			<label class="flex flex-col gap-1 text-sm">불러올 설정
				<select class="input input-sm w-80 max-w-full" data-module-source>
					<option value="">직접 쓰기 (보기만)</option>
					<optgroup label="떠 있는 서비스 (고쳐서 저장)">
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
			<a class="btn btn-sm" data-module-edit hidden>Config Properties 에서 고치기</a>
			<label class="flex flex-col gap-1 text-sm">profile
				<input class="input input-sm w-40" name="profiles" placeholder="없으면 기본값" autocomplete="off">
			</label>
			<label class="flex flex-col gap-1 text-sm">bluesky-boot 버전
				<select class="input input-sm w-44" name="runner">
				@for(var runner : runners)
					<option value="${runner.instanceId()}">${runner.version()}</option>
				@endfor
				</select>
			</label>
		</div>
		@template._components.alert(hook = "module-message", hidden = true, cssClass = "")
		@template._components.alert(hook = "module-notice", tone = "success", hidden = true, cssClass = "")
		<div class="grid gap-4 lg:grid-cols-[minmax(0,2fr)_minmax(0,3fr)] items-start">
			@template._components.card(title = "설정", cssClass = "min-w-0", help = "비어 있을 때 Tab 을 누르면 예시가 채워집니다. 한 줄에 key=value 하나. 키나 값을 치면 후보가 뜹니다. ↑ ↓ 로 고르고 Enter 나 Tab 으로 넣습니다. Ctrl+Space 로 언제든 후보를 엽니다. # 으로 시작하는 줄은 무시합니다.", body = @`<div class="relative" data-module-editor>
				<pre class="config-backdrop" aria-hidden="true"></pre>
				<textarea class="textarea mono w-full leading-relaxed relative" name="text" rows="22" wrap="off" spellcheck="false" autocapitalize="off" autocomplete="off" aria-label="bluesky-boot 설정" aria-autocomplete="list" aria-controls="module-suggest" placeholder="${"bluesky-boot.core.module-names=board,blog\nbluesky-boot.web.domain.modules.board.web=https://board.example.com"}" data-module-text>${text}</textarea>
				<ul id="module-suggest" class="combobox-list module-suggest" role="listbox" aria-label="후보" data-module-suggest hidden></ul>
			</div>
			<p class="hint mt-2"><span class="config-edited">초록 띠</span>는 불러온 설정과 다르게 새로 쓰거나 고친 줄입니다.</p>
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
		<%-- 쓰고 결과를 본 다음 단계: 저장하면 바뀐 점 확인 → 반영 → Pod refresh 로 이어진다. 저장할 수 있는 서비스를 불러왔을 때만 보인다 --%>
		<div class="sticky bottom-0 z-10" data-module-save-bar hidden>
			@template._components.card(body = @`<div class="flex flex-wrap items-center gap-3">
				<span class="text-sm min-w-0 flex-1">저장 대상 <b class="mono" data-module-target></b> - 불러온 값과 다른 줄만 넣고, 지운 줄은 원래 출처의 값으로 돌아갑니다. 반영하고 Pod 에서 refresh 해야 앱이 씁니다.</span>
				<button type="submit" class="btn btn-sm btn-primary" data-module-save>@template._components.btnIcon(name = "check")저장하고 바뀐 점 보기</button>
			</div>`)
		</div>
	</form>
	<script src="/js/editor-lines.js" defer></script>
	<script src="/js/modules.js" defer></script>
`)
