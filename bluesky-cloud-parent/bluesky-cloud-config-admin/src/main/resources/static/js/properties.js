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
		boldMatches(empty.parentNode, rows.filter((row) => !row.hidden).map((row) => row.querySelector("[data-entry-name]")), query);
		empty.hidden = shown > 0;
		count.textContent = shown === rows.length ? "" : `${shown} / ${rows.length}`;
	};
	kind.addEventListener("change", apply);
	filter.addEventListener("input", apply);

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
