@import io.github.luversof.cloud.config.admin.PreviewService.Response
@param String error
@param Response response
<%-- 모듈 미리보기 화면의 오른쪽 결과 조각(js/modules.js 가 끼운다) --%>
@template._components.alert(message = error)
@if(response == null && error == null)
	@template._components.emptyState(message = "왼쪽에 설정을 쓰거나 기존 설정을 불러오면 여기에 모듈마다 적용될 값이 나옵니다.")
@elseif(response != null && response.error() != null)
	<div class="alert alert-error" role="alert">
		<div class="min-w-0 flex-1">
			<p class="font-medium">이 설정으로는 앱이 뜨지 못합니다.</p>
			<pre class="mono mt-2 whitespace-pre-wrap">${response.error()}</pre>
		</div>
	</div>
@elseif(response != null && response.modules() != null)
	@if(!response.warnings().isEmpty())
		@template._components.alert(tone = "warning", message = "선언하지 않은 모듈이라 무시됩니다(bluesky-boot.core.module-names 에 넣으세요): " + String.join(", ", response.warnings()))
	@endif
	@if(response.modules().size() < 2)
		@template._components.emptyState(message = "선언한 모듈이 없습니다. bluesky-boot.core.module-names 에 모듈 이름을 넣으세요.", cssClass = "mb-3")
	@endif
	<div class="flex flex-col gap-2" data-module-view="module">
	@for(var module : response.modules())
		<details class="module-item ${module.name() == null ? "module-common" : ""}" data-module="${module.name() == null ? "" : module.name()}" open="${module.name() != null || response.modules().size() < 2}">
			<summary class="cursor-pointer py-1 text-sm">
				@if(module.name() == null)
					<span class="font-medium">공통</span> <span class="hint">모든 모듈이 물려받는 값</span>
				@else
					<span class="mono font-semibold">${module.name()}</span>
					@for(var group : module.groups())<span class="badge badge-sm badge-outline">그룹 ${group}</span>@endfor
					<span class="hint">${module.ownCount() == 0 ? "공통 값 그대로" : "공통과 다른 값 " + module.ownCount() + "개"}</span>
				@endif
			</summary>
			<table class="table table-sm table-fixed" aria-label="${module.name() == null ? "공통 설정" : module.name() + " 설정"}">
				<colgroup><col class="w-[42%]"><col></colgroup>
				@for(var section : module.sections().entrySet())
					!{var settings = section.getValue();}
					<tbody data-own="${settings.stream().anyMatch(setting -> setting.own()) ? "true" : "false"}">
						<tr><th colspan="2" scope="rowgroup"><code class="mono">${section.getKey()}</code></th></tr>
						@for(var setting : settings)
							<tr data-own="${setting.own() ? "true" : "false"}"><td><code class="mono">${setting.key()}</code></td><td><code class="mono">${setting.value().isEmpty() ? "(비움)" : setting.value()}</code></td></tr>
						@endfor
					</tbody>
				@endfor
			</table>
		</details>
	@endfor
	</div>
	<div class="flex flex-col gap-2" data-module-view="property">
	@for(var section : response.properties().entrySet())
		!{var differing = section.getValue().stream().filter(property -> !property.own().isEmpty()).count();}
		<details class="module-item" data-module="${section.getKey()}" data-own="${differing > 0 ? "true" : "false"}" open>
			<summary class="cursor-pointer py-1 text-sm">
				<span class="mono font-semibold">${section.getKey()}</span>
				@if(differing > 0)<span class="hint">모듈마다 다른 설정 ${differing}개</span>@endif
			</summary>
			<table class="table table-sm table-fixed" aria-label="${section.getKey()} 설정">
				<colgroup><col class="w-[42%]"><col></colgroup>
				@for(var property : section.getValue())
					<tbody data-own="${property.own().isEmpty() ? "false" : "true"}">
						<tr><th colspan="2" scope="rowgroup"><code class="mono">${property.key()}</code></th></tr>
						@if(property.common() != null)
							<tr><td>공통@for(var module : property.same())<span class="hint mono"> · ${module}</span>@endfor</td><td><code class="mono">${property.common().isEmpty() ? "(비움)" : property.common()}</code></td></tr>
						@endif
						@for(var own : property.own().entrySet())
							<tr data-own="true"><td><code class="mono">${own.getKey()}</code></td><td><code class="mono">${own.getValue().isEmpty() ? "(비움)" : own.getValue()}</code></td></tr>
						@endfor
					</tbody>
				@endfor
			</table>
		</details>
	@endfor
	</div>
@endif
