<%-- bluesky-web-ui/jte/_components/pageHeader.jte 복사본(문구는 한국어 글자로). 여기서 고치지 말고 원본을 고친 뒤 mvn test -Dtest=SharedUiCopyTest -Dui.sync=true --%>
<%-- 화면 제목 줄: 제목(h1) + 설명 + 오른쪽 동작. 화면에서 h1 줄을 손으로 만들지 않고 이것만 쓴다.
     heading: 제목 글 대신 넣을 내용(링크 · 배지가 든 제목). before: 제목 바로 왼쪽(← 목록 같은 돌아가기 링크). after: 제목 바로 오른쪽(제목에 딸린 것 - API 주소 · 패치 배지 등).
     actions: 화면 전체에 대한 단추(이력 · 복사 · 다른 계좌). 자리가 모자라면 제목 아래로 내린다 - 줄바꿈이 없으면 제목이 0 폭으로 눌리고
     동작이 화면을 밀었다(gate 2026-09-30). 위치 표시(breadcrumb)는 이 줄 위에 따로 둔다.
     page-header* 클래스: gate 상세 화면 PC 폭에서 설명을 제목 옆 한 줄로 붙인다(gate main.css) --%>
@param String title
@param String description = null
@param gg.jte.Content heading = null
@param gg.jte.Content before = null
@param gg.jte.Content after = null
@param gg.jte.Content actions = null
@param String size = "text-xl"
@param String cssClass = "mb-4"

<div class="page-header flex flex-wrap items-start justify-between gap-x-4 gap-y-2 ${cssClass}">
	<div class="page-header-text min-w-0">
		<%-- 끊을 자리가 없는 긴 낱말(영어 계좌 이름 등)도 상자 안에 둔다 - 더 못 줄일 때만 끊는다 --%>
		@if(before != null || after != null)
			<div class="flex flex-wrap items-baseline gap-x-2">
				${before}
				<h1 class="${size} font-semibold wrap-anywhere">@if(heading != null)${heading}@else${title}@endif</h1>
				${after}
			</div>
		@else
			<h1 class="${size} font-semibold wrap-anywhere">@if(heading != null)${heading}@else${title}@endif</h1>
		@endif
		@if(description != null && !description.isBlank())
			<p class="page-header-desc text-sm text-base-content/60 mt-0.5 wrap-anywhere">${description}</p>
		@endif
	</div>
	@if(actions != null)
		<%-- max-w-full: 동작이 많으면 이 칸 안에서 줄을 바꾼다 - shrink-0 만이면 한 줄 폭 그대로 화면을 밀었다(gate 2026-12-02).
		     ml-auto: 설명이 길어 제목 아래로 내려가도 오른쪽 끝에 둔다(내려가면 왼쪽에 붙어 config-admin 단추가 자리를 옮겼다, 2026-12-12) --%>
		<div class="ml-auto flex shrink-0 max-w-full flex-wrap items-center gap-2">${actions}</div>
	@endif
</div>
