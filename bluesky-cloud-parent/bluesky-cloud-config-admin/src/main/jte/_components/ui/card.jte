@import gg.jte.Content
@param String title = null
@param String description = null
@param Content actions = null
@param Content content
@param String cssClass = "mb-4"
<section class="card p-4 ${cssClass}">
	@if(title != null || actions != null)
		<div class="flex flex-wrap items-center gap-2 mb-3">
			<div class="min-w-0">
				@if(title != null)<h2 class="font-semibold">${title}</h2>@endif
				@if(description != null)<p class="hint mt-0.5">${description}</p>@endif
			</div>
			@if(actions != null)<div class="ml-auto flex flex-wrap items-center gap-2">${actions}</div>@endif
		</div>
	@endif
	${content}
</section>
