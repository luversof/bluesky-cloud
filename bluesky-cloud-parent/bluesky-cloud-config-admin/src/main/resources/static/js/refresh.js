// Pod: 서비스 이름 · 주소로 찾아(datalist 자동완성) 고른 인스턴스를 칩으로 쌓는다. 칩마다 hidden instance 값이 폼으로 간다
(() => {
	const form = document.querySelector("[data-instance-picker]");
	if (!form) return;
	const search = form.querySelector("[data-instance-search]");
	const chips = form.querySelector("[data-chips]");
	const template = form.querySelector("[data-chip-template]");
	const count = form.querySelector("[data-chip-count]");
	const send = form.querySelector("[data-send]");
	const read = form.querySelector("[data-read]");
	const options = [...form.querySelectorAll("#instance-options option")];
	// 인스턴스 하나짜리 option 이 칩 글자를 준다(key -> "서비스 주소")
	const labels = new Map(options.filter((option) => !option.dataset.keys.includes(" ") && !option.value.endsWith("개)")).map((option) => [option.dataset.keys, option.value]));
	const chosen = () => [...chips.querySelectorAll("input[name=instance]")].map((input) => input.value);
	const refresh = () => {
		const n = chosen().length;
		count.textContent = n ? `${n}개 고름` : "찾아서 인스턴스를 고르세요";
		send.disabled = n === 0;
		read.disabled = n === 0;
	};
	const add = (key) => {
		if (chosen().includes(key)) return;
		const chip = template.content.firstElementChild.cloneNode(true);
		chip.querySelector("input").value = key;
		chip.querySelector("[data-chip-label]").textContent = labels.get(key) ?? key;
		chips.append(chip);
	};
	// datalist 에서 고르면 값이 option 과 똑같아진다 - 그때 칩으로 옮기고 칸을 비운다
	search.addEventListener("input", () => {
		const option = options.find((each) => each.value === search.value);
		if (!option) return;
		option.dataset.keys.split(" ").forEach(add);
		search.value = "";
		refresh();
	});
	chips.addEventListener("click", (event) => {
		if (!event.target.closest("[data-chip-remove]")) return;
		event.target.closest("[data-chip]").remove();
		refresh();
		search.focus();
	});
	refresh();
	document.querySelectorAll("[data-prop-filter]").forEach((input) => {
		const rows = [...input.closest("[data-snapshot]").querySelectorAll("[data-prop]")];
		input.addEventListener("input", () => {
			const query = input.value.trim().toLowerCase();
			rows.forEach((row) => (row.hidden = query !== "" && !row.textContent.toLowerCase().includes(query)));
		});
	});
})();
