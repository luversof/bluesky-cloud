@import io.github.luversof.cloud.config.admin.ConfigTarget
@param ConfigTarget target
@param String current = null
<a class="hint hover:underline" href="/">Application</a>
<span class="hint" aria-hidden="true">›</span>
@if(current == null)
	<span class="font-medium" aria-current="page">${target.displayName()}</span>
@else
	<a class="hint hover:underline" href="/edit?${target.query()}">${target.displayName()}</a>
	<span class="hint" aria-hidden="true">›</span>
	<span class="font-medium" aria-current="page">${current}</span>
@endif
