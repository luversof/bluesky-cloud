<%-- bluesky-web-ui/jte/_components/multiPick.jte 복사본(문구는 한국어 글자로). 여기서 고치지 말고 원본을 고친 뒤 mvn test -Dtest=SharedUiCopyTest -Dui.sync=true --%>
<%-- 여러 개 고르기(이력 찾기의 사용자 · 대상 · 작업, DMT2 12-03): 입력칸에서 고르면 칩으로 쌓이고(× 로 뺌) 같은 name 으로 여러 번 보낸다.
     아무것도 고르지 않으면 전체. 칩 줄은 입력칸 위 - 옆 칸(날짜 · 단추)과 입력칸 아랫선이 맞는다(폼 items-end). 동작은 추가형 목록(js/ui.js [data-picklist]).
     둘 이상 고르면 칩 줄 끝에 "모두 지우기" 가 나온다. 고른 값이 후보에 없어도(예: 이력에서 사라진 사용자) 칩으로 보인다 --%>
@param String id
@param String name
@param java.util.List<String> keys
@param java.util.function.Function<String, String> labelOf
@param java.util.List<String> selected
@param String placeholder

!{var all = new java.util.ArrayList<String>(keys);}
!{selected.stream().filter(s -> !all.contains(s)).forEach(all::add);}
<div class="grid" data-picklist>
	<div class="flex flex-wrap gap-1.5 [&:has(>:not([hidden]))]:mb-1.5" data-picklist-items>
		@for(var key : all)
			@template._components.pickChip(key = key, label = labelOf.apply(key), name = name, picked = selected.contains(key))
		@endfor
		<button type="button" class="btn btn-xs order-last" data-pick-clear hidden="${selected.size() < 2}">@template._components.btnIcon(name = "x")모두 지우기</button>
	</div>
	@template._components.combobox(id = id, required = false, small = true, placeholder = placeholder, ariaLabel = placeholder, options = @`
		@for(var key : all)
			@if(!selected.contains(key))
				@template._components.pickOption(value = key, label = labelOf.apply(key))
			@endif
		@endfor
	`)
</div>
