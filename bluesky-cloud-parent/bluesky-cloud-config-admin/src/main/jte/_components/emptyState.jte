<%-- bluesky-web-ui/jte/_components/emptyState.jte 복사본(문구는 한국어 글자로). 여기서 고치지 말고 원본을 고친 뒤 mvn test -Dtest=SharedUiCopyTest -Dui.sync=true --%>
<%-- 비었을 때 안내. 화면에서 손으로 만들지 않고 이것만 쓴다. 가운데 흐린 아이콘 + 글 한 줄 + 보조 글(hint) + 다음 행동(action).
     표 안에서는 colspan 을 주면 그 너비의 행(tr)으로 낸다. boxed: 회색 바탕 상자. padding: 위아래 여백(표 행은 기본 py-6, 그 밖은 py-10).
     action: 기간 넓히기 · 관리 화면으로 같은 단추나 링크(btn btn-sm btn-outline).
     스크립트가 그릴 때는 레이아웃의 <template data-empty-state> 를 복제해 [data-empty-text] 에 글을 넣는다(gate common.ts emptyStateNode) --%>
@param String message
@param String hint = null
@param gg.jte.Content action = null
@param int colspan = 0
@param boolean boxed = false
@param String padding = null
@param String cssClass = ""

!{var pad = padding != null ? padding : colspan > 0 ? "py-6" : "py-10";}
@if(colspan > 0)
	<tr><td colspan="${colspan}">@template._components.emptyState(message = message, hint = hint, action = action, boxed = boxed, padding = pad, cssClass = cssClass)</td></tr>
@else
	<div class="${boxed ? "bg-base-200 rounded-box " : ""}flex flex-col items-center justify-center gap-1 ${pad} text-center text-base-content/60 ${cssClass}">
		<svg xmlns="http://www.w3.org/2000/svg" class="h-8 w-8 opacity-40" fill="none" viewBox="0 0 24 24" stroke="currentColor" aria-hidden="true">
			<path stroke-linecap="round" stroke-linejoin="round" stroke-width="1.5" d="M20 13V6a2 2 0 00-2-2H6a2 2 0 00-2 2v7m16 0v5a2 2 0 01-2 2H6a2 2 0 01-2-2v-5m16 0h-4.586a1 1 0 00-.707.293l-1.414 1.414a1 1 0 01-.707.293h-2.172a1 1 0 01-.707-.293l-1.414-1.414A1 1 0 008.586 13H4" />
		</svg>
		<div class="break-keep text-sm" data-empty-text>${message}</div>
		@if(hint != null && !hint.isBlank())
			<div class="break-keep text-xs">${hint}</div>
		@endif
		@if(action != null)
			<div class="mt-2">${action}</div>
		@endif
	</div>
@endif
