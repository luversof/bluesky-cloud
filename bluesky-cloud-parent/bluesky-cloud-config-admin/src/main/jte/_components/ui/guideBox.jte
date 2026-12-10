<%-- 화면 안내 상자(dynamiccrud2 _components/guide 와 같은 모양): 이 화면에서 값이 어떻게 쓰이는지 짧게. 처음엔 접혀 있고
     rememberKey 로 접고 편 상태를 이 브라우저에 기억한다(js/ui.js). 항목별 설명은 ⓘ(_components/ui/help), 전체 설명은 가이드 화면 --%>
@param String title
@param gg.jte.Content content
@param String rememberKey
@param String cssClass = "mb-4"
<details class="card card-info ${cssClass}" data-remember-open="${rememberKey}">
	<summary class="cursor-pointer px-4 py-2.5 text-sm flex items-center gap-2">
		<svg class="card-info-icon" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
			<path d="M4 19.5v-15A2.5 2.5 0 0 1 6.5 2H20v20H6.5a2.5 2.5 0 0 1 0-5H20" />
		</svg>
		<span class="card-info-title">${title}</span>
	</summary>
	<div class="guide-body px-4 pb-4">${content}</div>
</details>
