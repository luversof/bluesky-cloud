@param String id
@param String title = ""
@param String method = "dialog"
@param String action = null
@param String inputName = "name"
@param String hint = "영문 · 숫자 · . _ - 만 씁니다. 값을 저장하기 전엔 DB 에 생기지 않습니다."
@param String submitLabel = "열기"
@param String submitIcon = "arrow-right"
@param org.springframework.security.web.csrf.CsrfToken csrf = null
<%-- 새 이름 하나를 받는 대화상자. method="dialog" 면 스크립트가 받아 쓰고, get · post 면 그대로 보낸다. 취소는 검사 없이 닫는다 --%>
<dialog class="card p-4 w-80" id="${id}" aria-labelledby="${id}-title" data-new-dialog>
	<form method="${method}" action="${action}" class="flex flex-col gap-3">
		@if(csrf != null)@template._components.ui.csrf(csrf = csrf)@endif
		<h2 class="font-semibold" id="${id}-title" data-new-title>${title}</h2>
		<input class="input mono w-full" name="${inputName}" required maxlength="50" pattern="[A-Za-z0-9._\-]+" autocomplete="off" aria-labelledby="${id}-title" aria-describedby="${id}-hint">
		<p class="hint" id="${id}-hint" data-new-hint>${hint}</p>
		<div class="flex justify-end gap-2">
			<button type="submit" class="btn btn-sm btn-ghost" formmethod="dialog" formnovalidate value="cancel">@template._components.btnIcon(name = "x")취소</button>
			<button type="submit" class="btn btn-sm btn-primary" value="ok">@template._components.btnIcon(name = submitIcon)${submitLabel}</button>
		</div>
	</form>
</dialog>
