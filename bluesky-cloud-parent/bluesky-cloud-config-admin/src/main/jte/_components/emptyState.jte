<%-- bluesky-web-ui/jte/_components/emptyState.jte 복사본(문구는 한국어 글자로). 여기서 고치지 말고 원본을 고친 뒤 mvn test -Dtest=SharedUiCopyTest -Dui.sync=true --%>
<%-- 비었을 때 안내 한 줄. 표 안에서는 colspan 을 주면 행으로 낸다 --%>
@param String message
@param int colspan = 0
@param String cssClass = ""

@if(colspan > 0)
	<tr><td class="hint py-6 ${cssClass}" colspan="${colspan}">${message}</td></tr>
@else
	<p class="hint ${cssClass}">${message}</p>
@endif
