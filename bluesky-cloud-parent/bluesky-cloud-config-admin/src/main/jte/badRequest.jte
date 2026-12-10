@param String message
@template._components.ui.layout(title = "요청 오류", content = @`
	@template._components.ui.pageHeader(title = "요청 오류")
	@template._components.alert(message = message)
	<a class="btn btn-sm" href="/">Properties 로</a>
`)
