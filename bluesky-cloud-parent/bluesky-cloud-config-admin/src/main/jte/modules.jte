@import io.github.luversof.cloud.config.admin.ConfigTarget
@import io.github.luversof.cloud.config.admin.PreviewService.Runner
@import java.util.List
@param String source
@param List<Runner> runners
@param List<String> services
@param List<ConfigTarget> targets
@param org.springframework.security.web.csrf.CsrfToken csrf
<%-- 모듈 미리보기: 저장 없이 bluesky-boot 설정을 써 보거나 떠 있는 서비스 · Properties 대상의 설정을 불러와 모듈 구성을 본다.
     대상의 설정을 고쳐 저장하는 일은 Properties 편집(edit.jte)이 같은 모듈 구성 판으로 한다 --%>
@template._components.ui.layout(title = "모듈 미리보기", content = @`
	@template._components.pageHeader(title = "모듈 미리보기", description = "bluesky-boot 설정을 쓰거나 불러오면 모듈이 어떻게 구성되는지 보여 줍니다. 여기서 쓴 글은 저장되지 않습니다. 대상의 설정을 고치려면 Properties 에서 그 대상을 여세요.")
	<%-- 저장하지 않지만 모듈 구성 계산(POST /modules/preview)이 폼을 그대로 보내므로 CSRF 토큰이 있어야 한다 --%>
	<form data-module-form class="flex flex-col gap-4">
		@template._components.ui.csrf(csrf = csrf)
		<div class="flex flex-wrap items-end gap-3">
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
			<a class="btn btn-sm btn-primary" data-module-edit hidden>Properties 에서 고치기</a>
			<label class="flex flex-col gap-1 text-sm">profile
				<input class="input input-sm w-40" name="profiles" placeholder="없으면 기본값" autocomplete="off">
			</label>
		</div>
		@template._components.alert(hook = "module-message", hidden = true, cssClass = "")
		@template._components.alert(hook = "module-notice", tone = "success", hidden = true, cssClass = "")
		<div class="grid gap-4 lg:grid-cols-[minmax(0,2fr)_minmax(0,3fr)] items-start">
			@template._components.card(title = "설정", cssClass = "min-w-0", help = "비어 있을 때 Tab 을 누르면 예시가 채워집니다. 한 줄에 key=value 하나. 키나 값을 치면 후보가 뜹니다. ↑ ↓ 로 고르고 Enter 나 Tab 으로 넣습니다. Ctrl+Space 로 언제든 후보를 엽니다. # 으로 시작하는 줄은 무시합니다.", body = @`<div class="relative" data-module-editor>
				<pre class="config-backdrop" aria-hidden="true"></pre>
				<textarea class="textarea mono w-full leading-relaxed relative" name="text" rows="22" wrap="off" spellcheck="false" autocapitalize="off" autocomplete="off" aria-label="bluesky-boot 설정" aria-autocomplete="list" aria-controls="module-suggest" placeholder="${"bluesky-boot.core.module-names=board,blog\nbluesky-boot.web.domain.modules.board.web=https://board.example.com"}" data-module-text></textarea>
				<ul id="module-suggest" class="combobox-list module-suggest" role="listbox" aria-label="후보" data-module-suggest hidden></ul>
			</div>
			<p class="hint mt-2"><span class="config-edited">초록 띠</span>는 불러온 설정과 다르게 새로 쓰거나 고친 줄입니다.</p>
			`)
			@template._components.ui.modulePanel(runners = runners)
		</div>
	</form>
	<script src="/js/editor-lines.js" defer></script>
	<script src="/js/modules.js" defer></script>
`)
