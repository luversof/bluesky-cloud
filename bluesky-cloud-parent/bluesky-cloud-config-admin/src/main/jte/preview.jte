@import io.github.luversof.cloud.config.admin.ConfigTarget
@import io.github.luversof.cloud.config.admin.PreviewService.Result
@import io.github.luversof.cloud.config.admin.PreviewService.Runner
@import java.util.List
@param ConfigTarget target
@param List<Runner> runners
@param Result result
@param boolean all
@param String appNote
@template._components.ui.layout(title = "미리보기 · " + target.displayName(), content = @`
	@template._components.breadcrumb(items = io.github.luversof.cloud.config.admin.Crumb.of(target, "미리보기"))
	@template._components.pageHeader(title = "미리보기", description = "초안을 반영했을 때 이 앱의 bluesky-boot properties 가 어떤 값이 되는지 Preview Runner 로 미리 계산해 봅니다. Bundle · application 값은 config server 와 같은 순서로 합치고, {cipher} 값은 복호화하지 않습니다.", actions = @`
		<a class="btn btn-sm" href="/diff?${target.query()}">@template._components.btnIcon(name = "diff")바뀐 점으로</a>
	`)
	@if(result == null)
		@template._components.alert(message = "Preview Runner 가 discovery 에 없습니다.")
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
			<button type="submit" class="btn btn-sm">@template._components.btnIcon(name = "reset")다시 계산</button>
		</form>
		@if(result.error() != null)
			@template._components.alert(content = @`
				<p class="font-medium">@if(result.liveError() == null)초안으로는 앱이 뜨지 못합니다(운영 값으로는 뜹니다).@else앱이 뜨지 못합니다(운영 값으로도 실패).@endif</p>
				<pre class="mono mt-2 whitespace-pre-wrap text-sm">${result.error()}</pre>
			`)
		@endif
		@if(!result.beans().isEmpty())
			!{var changed = result.beans().stream().filter(bean -> bean.changed()).count();}
			@template._components.card(title = "bluesky-boot properties", cssClass = "mb-4", body = @`<p class="hint mb-1">${result.beans().size() + "개 빈, 운영 값과 다른 빈 " + changed + "개."} 바뀐 빈은 <span class="config-edited">초안에서 생긴 줄</span>과 <span class="config-removed">운영 값에만 있는 줄</span>을 칠합니다.</p>
				<p class="hint mb-3">${appNote}</p>
				<div class="flex flex-col gap-2">
				@for(var bean : result.beans())
					<details open="${bean.changed()}">
						<summary class="cursor-pointer"><code class="mono font-medium">${bean.name()}</code>@if(bean.changed()) <span class="badge badge-sm badge-warning">바뀜</span>@endif</summary>
						<%-- 줄마다 블록이라 줄바꿈 없이 잇는다(pre 안 공백이 그대로 보인다) --%>
						<pre class="mono mt-2 overflow-x-auto text-sm"><span class="block w-max min-w-full">@for(var line : bean.lines())<span class="block ${line.kind().equals("+") ? "config-edited" : line.kind().equals("-") ? "config-removed" : ""}">@if(!line.kind().equals(" "))<span class="sr-only">${line.kind().equals("+") ? "추가: " : "삭제: "}</span>@endif${line.text().isEmpty() ? " " : line.text()}</span>@endfor</span></pre>
					</details>
				@endfor
				</div>
			`)
		@endif
		@if(!result.environment().isEmpty())
			@template._components.card(title = "Environment", cssClass = "", body = @`<p class="hint mb-3">${all ? "앱이 받을 키 전부(placeholder 를 푼 값)." : "bluesky-boot.* 키만(placeholder 를 푼 값)."}</p><div class="overflow-x-auto">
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
			</div>`)
		@endif
	@endif
`)
