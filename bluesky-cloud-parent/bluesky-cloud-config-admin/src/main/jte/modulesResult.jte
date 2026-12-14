@import io.github.luversof.cloud.config.admin.PreviewService.Response
@param String error
@param Response response
<%-- 모듈 미리보기 화면의 오른쪽 결과 조각(js/modules.js 가 끼운다) --%>
@template._components.alert(message = error)
@if(response == null && error == null)
	@template._components.emptyState(message = "왼쪽에 설정을 쓰거나 기존 설정을 불러오면 여기에 모듈마다 적용될 값이 나옵니다.")
@elseif(response != null && response.error() != null)
	@template._components.alert(cssClass = "", content = @`
		<p class="font-medium">이 설정으로는 앱이 뜨지 못합니다.</p>
		<pre class="mono mt-2 whitespace-pre-wrap">${response.error()}</pre>
	`)
@elseif(response != null && response.modules() != null)
	@if(!response.warnings().isEmpty())
		@template._components.alert(tone = "warning", message = "선언하지 않은 모듈이라 무시됩니다(bluesky-boot.core.module-names 에 넣으세요): " + String.join(", ", response.warnings()))
	@endif
	@if(response.modules().size() < 2)
		@template._components.emptyState(message = "선언한 모듈이 없습니다. bluesky-boot.core.module-names 에 모듈 이름을 넣으세요.", cssClass = "mb-3")
	@endif
	<div class="module-view" data-module-view="module">
	@for(var module : response.modules())
		<details class="module-item ${module.name() == null ? "module-common" : ""}" data-module="${module.name() == null ? "" : module.name()}" open="${module.name() != null || response.modules().size() < 2}">
			<summary class="module-title">
				@if(module.name() == null)
					<span class="font-medium">공통</span> <span class="hint">모든 모듈이 물려받는 값</span>
				@else
					<span class="mono font-semibold">${module.name()}</span>
					@for(var group : module.groups())<span class="badge badge-sm badge-outline">그룹 ${group}</span>@endfor
					<span class="hint">${module.ownCount() == 0 ? "공통 값 그대로" : "공통과 다른 값 " + module.ownCount() + "개"}</span>
					<%-- 이 모듈의 줄을 새 이름으로 복사해 새 모듈을 만든다(js/modules.js). 제목 줄 안이라 눌러도 접히지 않게 막는다 --%>
					<button type="button" class="btn btn-xs ml-2 align-middle" data-module-copy="${module.name()}" aria-label="${module.name()} 모듈을 복사해 새 모듈 만들기">@template._components.btnIcon(name = "copy")복사</button>
				@endif
			</summary>
			@for(var section : module.sections().entrySet())
				<details class="module-section" data-section="${module.name()}:${section.getKey()}" open>
					<summary><code class="mono">${section.getKey()}</code></summary>
					<table class="table table-sm table-fixed" aria-label="${module.name() == null ? "공통" : module.name()} ${section.getKey()}">
						<colgroup><col class="w-[42%]"><col></colgroup>
						@for(var setting : section.getValue())
							<tr data-own="${setting.own() ? "true" : "false"}"><td><code class="mono">${setting.key()}</code></td><td><code class="mono">${setting.value().isEmpty() ? "(비움)" : setting.value()}</code></td></tr>
						@endfor
					</table>
				</details>
			@endfor
		</details>
	@endfor
	</div>
	<div class="module-view" data-module-view="property">
	@for(var section : response.properties().entrySet())
		!{var differing = section.getValue().stream().filter(property -> !property.own().isEmpty()).count();}
		<details class="module-item" data-module="${section.getKey()}" data-own="${differing > 0 ? "true" : "false"}" open>
			<summary class="module-title">
				<span class="mono font-semibold">${section.getKey()}</span>
				@if(differing > 0)<span class="hint">모듈마다 다른 설정 ${differing}개</span>@endif
			</summary>
			@for(var property : section.getValue())
				<details class="module-section" data-section="${section.getKey()}:${property.key()}" data-own="${property.own().isEmpty() ? "false" : "true"}" open>
					<summary><code class="mono">${property.key()}</code></summary>
					<table class="table table-sm table-fixed" aria-label="${section.getKey()}.${property.key()}">
						<colgroup><col class="w-[42%]"><col></colgroup>
						@if(property.common() != null)
							<tr><td>공통@for(var module : property.same())<span class="hint mono"> · ${module}</span>@endfor</td><td><code class="mono">${property.common().isEmpty() ? "(비움)" : property.common()}</code></td></tr>
						@endif
						@for(var own : property.own().entrySet())
							<tr data-own="true"><td><code class="mono">${own.getKey()}</code></td><td><code class="mono">${own.getValue().isEmpty() ? "(비움)" : own.getValue()}</code></td></tr>
						@endfor
					</table>
				</details>
			@endfor
		</details>
	@endfor
	</div>
@endif
