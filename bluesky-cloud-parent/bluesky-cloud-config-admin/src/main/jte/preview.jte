@import io.github.luversof.cloud.config.admin.ConfigTarget
@import io.github.luversof.cloud.config.admin.PreviewService.Result
@import io.github.luversof.cloud.config.admin.PreviewService.Runner
@import java.util.List
@param ConfigTarget target
@param List<Runner> runners
@param Result result
@param boolean all
@template._components.ui.layout(title = "미리보기 · " + target.displayName(), content = @`
	@template._components.ui.pageHeader(title = "미리보기", description = "초안을 반영하면 이 앱의 bluesky-boot properties 가 어떻게 계산되는지 Preview Runner 로 봅니다. Bundle · application 값을 config server 와 같은 순서로 합치고, {cipher} 값은 풀지 않습니다.",
		breadcrumb = @`@template._components.ui.breadcrumb(target = target, current = "미리보기")`, actions = @`
		<a class="btn btn-sm btn-ghost" href="/diff?${target.query()}">바뀐 점으로</a>
	`)
	@if(result == null)
		<div class="alert alert-error mb-4" role="alert"><span class="min-w-0 flex-1">Preview Runner 가 discovery 에 없습니다.</span></div>
	@else
		<form method="get" action="/preview" class="mb-4 flex flex-wrap items-center gap-3">
			@template._components.ui.targetFields(target = target)
			<label class="flex items-center gap-1.5 text-sm">bluesky-boot
				<select class="input input-sm" name="runner" aria-label="Preview Runner">
				@for(var runner : runners)
					<option value="${runner.instanceId()}" selected="${runner.instanceId().equals(result.runner().instanceId())}">${runner.version()} · ${runner.uri()}</option>
				@endfor
				</select>
			</label>
			<label class="flex items-center gap-1.5 text-sm"><input type="checkbox" name="all" value="true" checked="${all}"> 모든 키 보기</label>
			<button type="submit" class="btn btn-sm">다시 계산</button>
		</form>
		@if(result.error() != null)
			<div class="alert alert-error mb-4" role="alert">
				<div class="min-w-0 flex-1">
					<p class="font-medium">@if(result.liveError() == null)초안으로는 앱이 뜨지 못합니다(운영 값으로는 뜹니다).@else앱이 뜨지 못합니다(운영 값으로도 실패).@endif</p>
					<pre class="mono mt-2 whitespace-pre-wrap text-sm">${result.error()}</pre>
				</div>
			</div>
		@endif
		@if(!result.beans().isEmpty())
			!{var changed = result.beans().stream().filter(bean -> bean.changed()).count();}
			@template._components.ui.card(title = "bluesky-boot properties", description = result.beans().size() + "개 빈, 운영 값과 다른 빈 " + changed + "개.", cssClass = "mb-4", content = @`
				<div class="flex flex-col gap-2">
				@for(var bean : result.beans())
					<details open="${bean.changed()}">
						<summary class="cursor-pointer"><code class="mono font-medium">${bean.name()}</code>@if(bean.changed()) <span class="badge badge-sm badge-warning">바뀜</span>@endif</summary>
						<pre class="mono mt-2 overflow-x-auto text-sm">${bean.json()}</pre>
					</details>
				@endfor
				</div>
			`)
		@endif
		@if(!result.environment().isEmpty())
			@template._components.ui.card(title = "Environment", description = all ? "앱이 받을 키 전부(placeholder 를 푼 값)." : "bluesky-boot.* 키만(placeholder 를 푼 값).", cssClass = "overflow-x-auto", content = @`
				<table class="table table-sm" aria-label="Environment">
					<thead><tr><th>키</th><th>값</th></tr></thead>
					<tbody>
					@for(var entry : result.environment().entrySet())
						@if(all || entry.getKey().startsWith("bluesky-boot."))
							<tr><td><code class="mono">${entry.getKey()}</code></td><td>@template._components.ui.value(value = entry.getValue())</td></tr>
						@endif
					@endfor
					</tbody>
				</table>
			`)
		@endif
	@endif
`)
