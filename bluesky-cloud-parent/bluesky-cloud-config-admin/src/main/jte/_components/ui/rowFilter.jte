<%-- 표 줄 검색칸과 건수(js/ui.js data-row-filter). 검색어는 주소의 q 에 남는다. 표(table)의 줄에는 data-row, 없음 안내 줄에는 data-row-empty 를 단다 --%>
@param String table
@param String label
@param String placeholder
<div class="flex flex-wrap items-center gap-3 mb-3">
	<input type="search" class="input input-sm w-full max-w-sm" placeholder="${placeholder}" autocomplete="off" aria-label="${label}" data-row-filter="${table}" data-row-query="q" data-row-count-all="{n}건" data-row-count-some="{shown}건 (전체 {n}건 중)">
	<span class="hint" data-row-count="${table}"></span>
</div>
