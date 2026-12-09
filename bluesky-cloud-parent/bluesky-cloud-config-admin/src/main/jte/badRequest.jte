@param String message
@template._components.ui.layout(title = "요청 오류", content = @`
	@template._components.ui.pageHeader(title = "요청 오류")
	<div class="alert alert-error mb-4" role="alert"><span class="min-w-0 flex-1">${message}</span></div>
	<a class="btn btn-sm" href="/">Application 목록으로</a>
`)
