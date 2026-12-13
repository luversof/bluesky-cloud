@import io.github.luversof.cloud.config.admin.ConfigTarget
@import io.github.luversof.cloud.config.admin.PreviewService.Runner
@import java.util.List
@param String source
@param ConfigTarget target
@param String text
@param String original
@param String error
@param List<String> targetProfiles
@param List<Runner> runners
@param List<String> services
@param List<ConfigTarget> targets
@param org.springframework.security.web.csrf.CsrfToken csrf
@template._components.ui.layout(title = target == null ? "모듈 편집" : "모듈 편집 · " + target.displayName(), content = @`
	@template._components.ui.flow(step = 2, target = target)
	@if(target == null)
		@template._components.pageHeader(title = "모듈 편집", description = "bluesky-boot 설정을 쓰면 모듈이 어떻게 구성되는지 바로 보여 줍니다. 저장하려면 Properties 대상을 불러와 '이 대상 편집'을 누르세요. 여기서 쓴 글은 그 전까지 저장되지 않습니다.")
	@else
		@template._components.breadcrumb(items = io.github.luversof.cloud.config.admin.Crumb.of(target, "모듈 편집"))
		@template._components.pageHeader(title = "모듈 편집", description = "이 대상의 bluesky-boot 설정만 고칩니다. 아래 결과는 공통 설정 · Bundle 값을 깐 모습입니다. 저장하면 반영 안 한 변경이 되고, 바뀐 점을 확인한 뒤 반영합니다. 그 밖의 설정은 그대로 둡니다.")
	@endif
	@if(error != null)@template._components.alert(message = error)@endif
	<form data-module-form class="flex flex-col gap-4" method="post" action="/modules/stage">
		@template._components.ui.csrf(csrf = csrf)
		@if(target != null)@template._components.ui.targetFields(target = target)@endif
		<div class="flex flex-wrap items-end gap-3">
			@if(target != null)<select hidden data-module-source><option value=""></option></select>@else
			<label class="flex flex-col gap-1 text-sm">기존 설정 불러오기
				<select class="input input-sm w-72 max-w-full" data-module-source>
					<option value="">직접 쓰기</option>
					<optgroup label="떠 있는 서비스 (실제로 쓰는 값)">
					@for(var service : services)
						!{var id = "service:" + service;}
						<option value="${id}" selected="${id.equals(source)}">${service}</option>
					@endfor
					</optgroup>
					<optgroup label="Properties (config server 값)">
					@for(var target : targets)
						!{var id = "properties:" + target.query();}
						<option value="${id}" selected="${id.equals(source)}">${target.displayName()}</option>
					@endfor
					</optgroup>
				</select>
			</label>
			<a class="btn btn-sm btn-primary" data-module-edit hidden>이 대상 편집</a>
			@endif
			@if(target == null)
			<label class="flex flex-col gap-1 text-sm">profile
				<input class="input input-sm w-40" name="profiles" placeholder="없으면 기본값" autocomplete="off">
			</label>
			@else
			<%-- 대상의 profile 을 바꾸면 그 profile 의 설정을 연다 --%>
			<label class="flex flex-col gap-1 text-sm">profile
				<select class="input input-sm w-44" data-module-target-profile>
					<option value="" selected="${target.profile() == null}">(profile 없음)</option>
					@for(var profile : targetProfiles)<option value="${profile}" selected="${profile.equals(target.profile())}">${profile}</option>@endfor
				</select>
			</label>
			<input type="hidden" name="profiles" value="${target.profileKey()}">
			@endif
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
				<textarea class="textarea mono w-full leading-relaxed relative" data-original="${original}" name="text" rows="22" wrap="off" spellcheck="false" autocapitalize="off" autocomplete="off" aria-label="bluesky-boot 설정" aria-autocomplete="list" aria-controls="module-suggest" placeholder="${"bluesky-boot.core.module-names=board,blog\nbluesky-boot.web.domain.modules.board.web=https://board.example.com"}" data-module-text>${text}</textarea>
				<ul id="module-suggest" class="combobox-list module-suggest" role="listbox" aria-label="후보" data-module-suggest hidden></ul>
			</div>
			<p class="hint mt-2"><span class="config-edited">초록 띠</span>는 ${original == null ? "불러온 설정" : "운영 값"}과 다르게 새로 쓰거나 고친 줄입니다.</p>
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
		@if(target != null)
			<%-- 쓰고 결과를 본 다음 단계: 저장하면 바뀐 점 확인 → 반영 → Pod 로 이어진다 --%>
			@template._components.card(cssClass = "sticky bottom-0 z-10", body = @`<div class="flex flex-wrap items-center gap-3">
				<span class="text-sm min-w-0 flex-1">저장하면 반영 안 한 변경이 됩니다. 앱은 반영하고 Pod 에서 refresh 한 뒤에야 바뀐 값을 씁니다.</span>
				<button type="submit" class="btn btn-sm btn-primary" data-module-save>저장하고 바뀐 점 보기</button>
			</div>`)
		@endif
	</form>
	<script src="/js/editor-lines.js" defer></script>
	<script src="/js/modules.js" defer></script>
`)
