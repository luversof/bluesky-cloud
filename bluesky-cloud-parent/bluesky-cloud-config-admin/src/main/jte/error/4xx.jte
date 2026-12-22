<%-- Application.errorViewResolver 가 4xx 응답에 쓰는 화면. 잘못된 입력은 badRequest.jte 가 사유까지 보인다 --%>
@template._components.ui.layout(title = "볼 수 없는 화면", content = @`
	@template._components.pageHeader(title = "볼 수 없는 화면")
	@template._components.alert(message = "주소가 없거나 바뀌었습니다.")
	<a class="btn btn-sm" href="/">@template._components.btnIcon(name = "arrow-left")Properties 로</a>
`)
