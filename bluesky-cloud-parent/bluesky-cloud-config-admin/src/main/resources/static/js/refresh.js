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
	const modes = [...form.querySelectorAll("input[name=mode]")];
	const note = form.querySelector("[data-endpoint-note]");
	// 고른 인스턴스가 열어 둔 actuator 엔드포인트(key -> 이름 Set, 못 읽으면 null). 한 번 물은 것은 다시 묻지 않는다
	const known = new Map();
	const options = [...form.querySelectorAll("#instance-options option")];
	// 인스턴스 하나짜리 option 이 칩 글자를 준다(key -> "서비스 주소")
	const labels = new Map(options.filter((option) => !option.dataset.keys.includes(" ") && !option.value.endsWith("개)")).map((option) => [option.dataset.keys, option.value]));
	const chosen = () => [...chips.querySelectorAll("input[name=instance]")].map((input) => input.value);
	// 고른 인스턴스 모두가 연 refresh 종류만 고를 수 있다. 하나도 없으면 보내기를 막는다
	const applyEndpoints = () => {
		const keys = chosen();
		const missing = (endpoint) => keys.filter((key) => known.get(key) instanceof Set && !known.get(key).has(endpoint));
		modes.forEach((radio) => (radio.disabled = keys.length > 0 && missing(radio.dataset.endpoint).length > 0));
		if (modes.find((radio) => radio.checked)?.disabled) {
			const usable = modes.find((radio) => !radio.disabled);
			if (usable) usable.checked = true;
		}
		const unreachable = keys.filter((key) => known.has(key) && known.get(key) === null);
		const closed = modes.filter((radio) => radio.disabled).map((radio) => `${radio.dataset.endpoint} 없음 ${missing(radio.dataset.endpoint).length}곳`);
		note.textContent = [...closed, ...(unreachable.length ? [`엔드포인트 확인 못 함 ${unreachable.length}곳`] : [])].join(" · ");
		chips.querySelectorAll("[data-chip]").forEach((chip) => {
			const names = known.get(chip.querySelector("input").value);
			const lacks = names === null || (names !== undefined && modes.some((radio) => !names.has(radio.dataset.endpoint)));
			chip.classList.toggle("badge-warning", lacks);
			chip.title = names === undefined ? "" : names === null ? "엔드포인트를 확인하지 못했습니다" : `열린 엔드포인트: ${[...names].join(", ")}`;
		});
		send.disabled = keys.length === 0 || modes.every((radio) => radio.disabled);
	};
	const lookup = async () => {
		const unknown = chosen().filter((key) => !known.has(key));
		if (unknown.length === 0) return;
		try {
			const response = await fetch(`/refresh/endpoints?${unknown.map((key) => `instance=${encodeURIComponent(key)}`).join("&")}`, { headers: { Accept: "application/json" } });
			if (!response.ok) throw new Error(response.status);
			(await response.json()).forEach((found) => known.set(found.instance, found.error ? null : new Set(found.names)));
		} catch {
			unknown.forEach((key) => known.set(key, null));
		}
		applyEndpoints();
	};
	const refresh = () => {
		const n = chosen().length;
		count.textContent = n ? `${n}개 고름` : "찾아서 인스턴스를 고르세요";
		read.disabled = n === 0;
		applyEndpoints();
		lookup();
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
