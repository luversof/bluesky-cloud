// Properties 목록: 구분 · 이름으로 거르고, 우상단 단추로 새 이름 대화상자를 연다
(() => {
	const kind = document.querySelector("[data-list-kind]");
	const filter = document.querySelector("[data-list-filter]");
	const count = document.querySelector("[data-list-count]");
	const empty = document.querySelector("[data-list-empty]");
	const rows = [...document.querySelectorAll("tr[data-entry]")];
	const apply = () => {
		const query = filter.value.trim().toLowerCase();
		let shown = 0;
		for (const row of rows) {
			row.hidden = (kind.value !== "" && row.dataset.kind !== kind.value) || !row.dataset.entry.toLowerCase().includes(query);
			if (!row.hidden) shown++;
		}
		// 보이는 이름이 없는 구분은 제목 줄도 감춘다
		for (const group of document.querySelectorAll("tr[data-group]")) {
			group.hidden = !rows.some((row) => !row.hidden && row.dataset.kind === group.dataset.group);
		}
		boldMatches(empty.parentNode, rows.filter((row) => !row.hidden).map((row) => row.querySelector("[data-entry-name]")), query);
		empty.hidden = shown > 0;
		count.textContent = shown === rows.length ? "" : `${shown} / ${rows.length}`;
	};
	// 구분 · 이름을 주소에 남긴다. 오류로 POST 주소에 그려진 화면은 새로고침이 깨지지 않게 그대로 둔다
	const keep = (name, control) => {
		if (location.pathname === "/") keepInUrl(name, control.value.trim());
		apply();
	};
	kind.addEventListener("change", () => keep("kind", kind));
	filter.addEventListener("input", () => keep("name", filter));
	const params = new URLSearchParams(location.search);
	if ([...kind.options].some((option) => option.value === params.get("kind"))) kind.value = params.get("kind");
	if (params.get("name")) filter.value = params.get("name");
	apply();

	const names = rows.map((row) => row.dataset.entry);
	for (const button of document.querySelectorAll("[data-open-dialog]")) {
		const dialog = document.getElementById(button.dataset.openDialog);
		const input = dialog.querySelector("input:not([type=hidden])");
		const hint = dialog.querySelector("[data-new-hint]");
		const HINT = hint.textContent;
		input.addEventListener("input", () => {
			hint.textContent = names.includes(input.value.trim()) ? "이미 있는 이름입니다." : HINT;
		});
		button.addEventListener("click", () => {
			input.value = "";
			hint.textContent = HINT;
			dialog.showModal();
		});
	}
})();
