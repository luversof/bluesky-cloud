@import io.github.luversof.cloud.config.admin.PreviewService.Runner
@import java.util.List
@param List<Runner> runners
<%-- 모듈 구성 판: 옆 편집기([data-module-text])의 글로 모듈마다 적용될 값을 Preview Runner 로 계산해 보인다(js/modules.js).
     Properties 편집(edit.jte)과 모듈 미리보기(modules.jte)가 같이 쓴다. [data-module-form] 폼 안에 둔다(runner 를 폼과 함께 보낸다) --%>
@template._components.card(title = "모듈 구성", cssClass = "min-w-0", actions = @`<div class="tabs tabs-box" role="tablist" aria-label="모듈 구성 보기 방식"><button type="button" class="tab" role="tab" aria-selected="true" data-module-by="module">모듈별</button><button type="button" class="tab" role="tab" aria-selected="false" data-module-by="property">Properties별</button></div><label class="flex items-center gap-1.5 text-sm"><input type="checkbox" data-module-own> 모듈마다 다른 값만</label>`, body = @`<div class="flex flex-wrap items-center gap-3 mb-3">
		@template._components.allToggle(scope = ".card", items = "[data-by='module'] [data-module-view='module'] .module-item, [data-by='property'] [data-module-view='property'] .module-item", what = "모듈 구성")
		<input type="search" class="input input-sm flex-1 min-w-40 max-w-sm" placeholder="모듈, 키, 값 검색" autocomplete="off" aria-label="모듈 구성 검색" data-module-filter>
		<span class="hint whitespace-nowrap" role="status" data-module-found></span>
		<label class="flex items-center gap-1.5 text-sm ml-auto whitespace-nowrap">bluesky-boot
			<select class="input input-sm w-36" name="runner" aria-label="bluesky-boot 버전">
			@for(var runner : runners)
				<option value="${runner.instanceId()}">${runner.version()}</option>
			@endfor
			</select>
		</label>
	</div>
	<div data-module-result data-by="module" aria-live="polite">
	@template._components.emptyState(message = "설정을 쓰거나 기존 설정을 불러오면 여기에 모듈마다 적용될 값이 나옵니다.")
</div>`)
