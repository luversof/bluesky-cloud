<%-- bluesky-web-ui/jte/_components/card.jte 복사본(문구는 한국어 글자로). 여기서 고치지 말고 원본을 고친 뒤 mvn test -Dtest=SharedUiCopyTest -Dui.sync=true --%>
<%-- 구역 카드. 화면에서 class="card" · "card-body" 마크업을 손으로 만들지 않고 이것만 쓴다(gate SharedUiCopyTest 가 막는다). 제목 줄 오른쪽에 actions(단추)를 둔다. 제목이 없으면 제목 줄도 없다. help 는 제목 옆 ⓘ 도움말(_components/help).
     collapsible: 제목 줄을 눌러 접고 펼친다(details · summary, 처음 상태는 open). 접혀 있으면 제목 줄만 남으므로 위아래 여백을 줄여 얇게(사용자 지적 12-15), 펼치면 아래 여백만 늘린다. 접히는 카드의 actions 는 제목 줄 안이라 누르면 접히므로 쓰지 않는다 --%>
@param gg.jte.Content body
@param String title = null
@param String help = null
@param gg.jte.Content actions = null
@param String cssClass = "mb-4"
<%-- bodyClass: 안쪽 .card-body 의 여백 · 간격. 기본은 16px 여백에 간격 없음. 간격을 주면(gap-3 등) 내용 사이가 벌어지고, 여백 클래스를 빼면 .card-body 기본 24px 여백 --%>
@param String bodyClass = "p-4 gap-0"
<%-- id: 문서에 하나뿐인 카드만. labelledBy: 카드가 한 구역이면 그 제목 id - section 이 그 이름의 구역(region)이 된다 --%>
@param String id = null
@param String labelledBy = null
@param boolean collapsible = false
@param boolean open = true
@param String rememberKey = null
<%-- info: 안내 카드(테이블 정보 · API 안내 · 화면 안내처럼 읽기만 하는 카드). 설정 카드와 같은 모양이라 어디서 설정하는지 안 보였다(DMT2 f1d2926) -
     회색 바탕 · 왼쪽 굵은 선 · 보통 굵기 흐린 제목 + 책 아이콘으로 한 단계 물러나 보인다(main.css .card-info). 접기 여부와 따로 고른다 --%>
@param boolean info = false

<%-- rememberKey: 접고 편 상태를 이 브라우저에 기억해 다음에 열 때 그대로(js/ui.js, localStorage "card-open:키"). open 은 기억이 없을 때의 처음 상태 --%>
@if(collapsible)
	<details class="card card-collapsible ${info ? "card-info" : ""} px-4 py-2 open:pb-4 ${cssClass}" open="${open}" data-remember-open="${rememberKey}">
		<summary class="card-summary">
			@if(info)<svg class="card-info-icon" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M2 3h6a4 4 0 0 1 4 4v14a3 3 0 0 0-3-3H2z"/><path d="M22 3h-6a4 4 0 0 0-4 4v14a3 3 0 0 1 3-3h7z"/></svg>@endif
			<h2 class="${info ? "card-info-title" : "font-semibold"}">${title}</h2>
			@if(help != null)@template._components.help(text = help, label = title + " 도움말")@endif
		</summary>
		<div class="mt-2">${body}</div>
	</details>
@else
	<section id="${id}" class="card ${info ? "card-info" : ""} ${cssClass}" aria-labelledby="${labelledBy}">
		<div class="card-body ${bodyClass}">
			@if(title != null || actions != null)
				<div class="flex flex-wrap items-center gap-2 mb-2">
					@if(info)<svg class="card-info-icon" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M2 3h6a4 4 0 0 1 4 4v14a3 3 0 0 0-3-3H2z"/><path d="M22 3h-6a4 4 0 0 0-4 4v14a3 3 0 0 1 3-3h7z"/></svg>@endif
					@if(title != null)<h2 class="${info ? "card-info-title" : "card-title"}">${title}</h2>@endif
					@if(help != null)@template._components.help(text = help, label = title + " 도움말")@endif
					@if(actions != null)<div class="ml-auto flex flex-wrap items-center gap-2">${actions}</div>@endif
				</div>
			@endif
			${body}
		</div>
	</section>
@endif
