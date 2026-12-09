@import gg.jte.Content
@param String title
@param String description = null
@param Content heading = null
@param Content breadcrumb = null
@param Content actions = null
@if(breadcrumb != null)
	<nav aria-label="위치" class="mb-2 text-sm flex flex-wrap items-center gap-x-1.5">${breadcrumb}</nav>
@endif
<div class="flex flex-wrap items-end gap-3 mb-4">
	<div class="min-w-0">
		<h1 class="text-xl font-semibold break-all">@if(heading != null)${heading}@else${title}@endif</h1>
		@if(description != null)<p class="hint mt-1 text-sm">${description}</p>@endif
	</div>
	@if(actions != null)<div class="ml-auto flex flex-wrap items-center gap-2">${actions}</div>@endif
</div>
