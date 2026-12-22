<%-- Application.errorViewResolver 가 5xx 응답에 쓰는 화면 --%>
@template._components.ui.layout(title = "서버 오류", content = @`
	@template._components.pageHeader(title = "서버 오류")
	@template._components.alert(message = "서버에서 오류가 났습니다. 잠시 뒤 다시 시도하세요.")
	<a class="btn btn-sm" href="/">@template._components.btnIcon(name = "arrow-left")Properties 로</a>
`)
