<%-- bluesky-web-ui/jte/_components/alert.jte 복사본(문구는 한국어 글자로). 여기서 고치지 말고 원본을 고친 뒤 mvn test -Dtest=SharedUiCopyTest -Dui.sync=true --%>
<%-- 안내 상자. message 가 없으면 아무것도 내지 않아 화면에서 @if 로 감쌀 필요가 없다.
     tone: error · warning(role=alert, 바로 읽힘) / info · success(role=status).
     앞에 tone 아이콘(.alert-icon - 변형 색을 따른다, DMT2 1ebbd5e). 글자만이면 경고인지 눈에 덜 띈다 --%>
@param String message
@param String tone = "error"
@param String cssClass = "mb-4"

@if(message != null && !message.isBlank())
	<div class="alert alert-${tone} ${cssClass}" role="${"info".equals(tone) || "success".equals(tone) ? "status" : "alert"}">
		<span class="alert-icon">@template._components.btnIcon(name = "success".equals(tone) ? "check" : tone)</span>
		<span class="min-w-0 flex-1">${message}</span>
	</div>
@endif
