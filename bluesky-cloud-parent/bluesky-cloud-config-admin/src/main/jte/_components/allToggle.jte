<%-- bluesky-web-ui/jte/_components/allToggle.jte 복사본(문구는 한국어 글자로). 여기서 고치지 말고 원본을 고친 뒤 mvn test -Dtest=SharedUiCopyTest -Dui.sync=true --%>
<%-- 모두 펼치기 · 접기 단추. dynamiccrud2 사이드바(admin/index · menu/page)의 data-all-toggle 과 같은 모양(위아래 꺾쇠 icon-btn).
     scope: 이 단추에서 가장 가까운 묶음(closest), items: 그 안에서 펼치고 접을 details, what: 무엇을(문구 "{what} 모두 접기").
     검색으로 숨긴 것은 건드리지 않는다. js/ui.js 가 하나라도 펼쳐져 있으면 "모두 접기", 다 접혀 있으면 "모두 펼치기" 로 맞춘다 --%>
@param String scope
@param String items
@param String what

<button type="button" class="icon-btn" data-all-toggle data-all-scope="${scope}" data-all-items="${items}" data-label-collapse="${what + " 모두 접기"}" data-label-expand="${what + " 모두 펼치기"}" aria-label="${what + " 모두 접기"}" title="${what + " 모두 접기"}"><svg class="mm-all-close" viewBox="0 0 16 16" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><path d="M4.5 2.5 8 6l3.5-3.5M4.5 13.5 8 10l3.5 3.5"/></svg><svg class="mm-all-open" viewBox="0 0 16 16" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><path d="M4.5 6 8 2.5 11.5 6M4.5 10 8 13.5 11.5 10"/></svg></button>
