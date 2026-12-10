<%-- bluesky-web-ui/jte/_components/pickOption.jte 복사본(문구는 한국어 글자로). 여기서 고치지 말고 원본을 고친 뒤 mvn test -Dtest=SharedUiCopyTest -Dui.sync=true --%>
<%-- combobox 후보 한 줄(이름 + 작은 설명). js/ui.js 가 빼낸 항목을 되돌릴 때도 같은 모양으로 만든다 --%>
@param String value
@param String label
@param String sub = null

<li role="option" aria-selected="false" data-value="${value}" data-label="${label}">${label}@if(sub != null) <span class="combobox-sub">${sub}</span>@endif</li>
