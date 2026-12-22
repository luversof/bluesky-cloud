<%-- bluesky-web-ui/jte/_components/alert.jte 복사본(문구는 한국어 글자로). 여기서 고치지 말고 원본을 고친 뒤 mvn test -Dtest=SharedUiCopyTest -Dui.sync=true --%>
<%-- 안내 상자. 화면에서 class="alert …" 마크업을 손으로 만들지 않고 이것만 쓴다(각 앱의 SharedUiCopyTest 가 막는다).
     tone: error · warning(role=alert, 바로 읽힘) / info · success(role=status) / neutral(색 없는 회색, role=status).
     앞에 tone 아이콘(.alert-icon - 변형 색을 따른다, DMT2 1ebbd5e). 글자만이면 경고인지 눈에 덜 띈다.
     message: 글 한 줄. content: 글 대신 넣을 내용(링크 · 단추 · 제목과 설명 · 목록). 둘 다 없으면 아무것도 내지 않아 화면에서 @if 로 감쌀 필요가 없다.
     action: 글 오른쪽에 붙는 단추 · 링크(다시 시도 · 로그인 · 바로 가기). 좁으면 글이 10rem 까지 줄고, 그래도 모자라면 단추가 글 아래로 내려간다.
     hidden: 처음에 숨겨 두고 스크립트가 [data-alert-text] 에 글을 넣고 hidden 을 푼다 - 이때는 내용이 없어도 그린다.
     hook: 스크립트 · 테스트가 이 상자를 찾는 이름(data-alert="hook"). id 는 문서에 하나뿐인 상자에만 --%>
@param String message = null
@param gg.jte.Content content = null
@param gg.jte.Content action = null
@param String tone = "error"
@param String cssClass = "mb-4"
@param String hook = null
@param String id = null
@param boolean hidden = false

@if(hidden || content != null || (message != null && !message.isBlank()))
	<div id="${id}" class="alert ${"neutral".equals(tone) ? "" : "alert-" + tone} ${cssClass}" role="${"error".equals(tone) || "warning".equals(tone) ? "alert" : "status"}" data-alert="${hook}" hidden="${hidden}">
		<span class="alert-icon">@template._components.btnIcon(name = "success".equals(tone) ? "check" : "neutral".equals(tone) ? "info" : tone)</span>
		<div class="min-w-0 flex-1 basis-40" data-alert-text>@if(content != null)${content}@else${message}@endif</div>
		@if(action != null)<div class="alert-action">${action}</div>@endif
	</div>
@endif
