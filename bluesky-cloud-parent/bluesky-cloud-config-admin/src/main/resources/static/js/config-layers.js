// 편집 화면: 같은 키를 아래 출처가 덮으면 위 줄에 "가려짐 ← 출처" 를 달고, textarea 에서 위 값을 덮는 줄에 색을 칠한다.
(() => {
	// 제목의 profile · label: 고르면 바로 연다. "+ 새 …" 는 이름을 묻고, 취소하면 원래 값으로 돌린다
	const picker = document.querySelector("[data-target-picker]");
	if (picker) {
		for (const select of picker.querySelectorAll("select")) {
			const before = select.selectedIndex;
			select.addEventListener("change", () => {
				const option = select.selectedOptions[0];
				if (option.hasAttribute("data-new")) {
					const name = prompt(select.dataset.newPrompt)?.trim();
					if (!name) {
						select.selectedIndex = before;
						return;
					}
					option.value = name;
				}
				picker.submit();
			});
		}
	}

	// Bundle 태그: 순서 바꾸기 · 빼기 · 더하기 모두 목록을 한 줄에 하나로 모아 바로 저장한다
	const tags = document.querySelector("[data-bundle-tags]");
	if (tags) {
		const save = (names) => {
			tags.elements.text.value = names.join("\n");
			tags.submit();
		};
		const names = () => [...tags.querySelectorAll("[data-bundle]")].map((tag) => tag.dataset.bundle);
		tags.addEventListener("click", (event) => {
			const button = event.target.closest("button");
			const tag = button?.closest("[data-bundle]");
			if (!tag) return;
			const list = names();
			const at = list.indexOf(tag.dataset.bundle);
			if (button.hasAttribute("data-remove")) {
				list.splice(at, 1);
			} else {
				const to = at + Number(button.dataset.move);
				[list[at], list[to]] = [list[to], list[at]];
			}
			save(list);
		});
		tags.querySelector("[data-add]")?.addEventListener("change", (event) => {
			if (event.target.value) save([...names(), event.target.value]);
		});
	}

	const textarea = document.querySelector("[data-target-text]");
	const backdrop = document.querySelector("[data-target-backdrop]");
	if (!textarea || !backdrop) return;
	const layers = [...document.querySelectorAll("[data-layer]")];
	const THIS = textarea.dataset.targetText || "이 화면"; // 편집 중인 출처 이름

	// ConfigEditService.parse 와 같은 규칙: 빈 줄 · # 줄은 건너뛰고, 첫 = 앞이 키
	const keyOf = (line) => {
		if (!line.trim() || line.trimStart().startsWith("#")) return null;
		const at = line.indexOf("=");
		return at < 0 ? null : line.slice(0, at).trim() || null;
	};

	// textarea 와 같은 글꼴 · 여백 · 테두리 두께로 겹쳐야 줄이 맞는다
	const style = getComputedStyle(textarea);
	for (const name of ["font", "letterSpacing", "lineHeight", "padding", "borderWidth", "borderRadius", "tabSize"]) {
		backdrop.style[name] = style[name];
	}
	backdrop.style.background = style.backgroundColor;
	textarea.style.background = "transparent";

	const update = () => {
		const lines = textarea.value.split("\n");
		const winner = new Map();
		lines.map(keyOf).filter(Boolean).forEach((key) => winner.set(key, THIS));
		const upper = new Map();
		for (let i = layers.length - 1; i >= 0; i--) {
			const layer = layers[i];
			const rows = [...layer.querySelectorAll("[data-key]")];
			let hidden = 0;
			for (const row of rows) {
				const by = winner.get(row.dataset.key);
				row.toggleAttribute("data-shadowed", Boolean(by));
				row.dataset.by = by ? `가려짐 ← ${by}` : "";
				if (by) hidden++;
			}
			for (const row of rows) {
				if (!winner.has(row.dataset.key)) winner.set(row.dataset.key, layer.dataset.layer);
				if (!upper.has(row.dataset.key)) upper.set(row.dataset.key, layer.dataset.layer);
			}
			layer.querySelector("[data-hidden-count]").textContent = hidden ? `가려짐 ${hidden}` : "";
		}
		backdrop.replaceChildren(
			...lines.flatMap((line) => {
				const row = document.createElement("span");
				const key = keyOf(line);
				row.textContent = line;
				if (key && upper.has(key)) {
					row.className = "config-override";
					row.dataset.by = `← ${upper.get(key)} 값을 덮어씀`;
				}
				return [row, "\n"];
			}),
		);
		sync();
		renderFinal(lines);
	};

	// 최종 값: 받는 순서대로 쌓아 마지막 것이 이기고, 앞의 것은 "덮어쓴 값" 으로 남긴다
	const finalBody = document.querySelector("[data-final]");
	const valueOf = (line) => line.slice(line.indexOf("=") + 1).trimStart();
	const cell = (text, className) => {
		const td = document.createElement("td");
		if (className) td.className = className;
		td.textContent = text;
		return td;
	};
	// 긴 값({cipher} 등)은 앞부분만 보이고 눌러서 펼친다
	const LONG = 80;
	const valueCell = (text) => {
		if (text.length <= LONG) return cell(text, "mono");
		const td = cell("", "mono");
		const details = document.createElement("details");
		const summary = document.createElement("summary");
		summary.className = "cursor-pointer";
		summary.textContent = `${text.slice(0, 48)}… (${text.length}자)`;
		details.append(summary, text);
		td.append(details);
		return td;
	};
	const filter = document.querySelector("[data-final-filter]");
	const applyFilter = () => {
		const query = filter?.value.trim().toLowerCase() ?? "";
		for (const row of finalBody.querySelectorAll("tr[data-final-key]")) {
			row.hidden = query !== "" && !row.textContent.toLowerCase().includes(query);
		}
	};
	filter?.addEventListener("input", applyFilter);
	const renderFinal = (lines) => {
		if (!finalBody) return;
		const stack = new Map();
		const push = (key, source, value) => {
			if (!stack.has(key)) stack.set(key, []);
			stack.get(key).push({ source, value });
		};
		for (const layer of layers) {
			for (const row of layer.querySelectorAll("[data-key]")) push(row.dataset.key, layer.dataset.layer, valueOf(row.textContent));
		}
		const values = new Map();
		for (const line of lines) {
			const key = keyOf(line);
			if (key) values.set(key, valueOf(line)); // 같은 글 안에서는 뒤 줄이 이긴다
		}
		values.forEach((value, key) => push(key, THIS, value));
		const rows = [...stack.keys()].sort().map((key) => {
			const entries = stack.get(key);
			const winner = entries.at(-1);
			const tr = document.createElement("tr");
			tr.dataset.finalKey = key;
			tr.append(
				cell(key, "mono"),
				valueCell(winner.value),
				cell(winner.source, "mono"),
				cell(entries.slice(0, -1).reverse().map((entry) => `${entry.source} = ${entry.value}`).join("\n"), "mono hint"),
			);
			tr.lastChild.style.whiteSpace = "pre-line"; // 덮어쓴 값은 한 줄에 하나
			return tr;
		});
		if (rows.length === 0) {
			const tr = document.createElement("tr");
			const td = cell("값이 없습니다.", "hint");
			td.colSpan = 4;
			tr.append(td);
			rows.push(tr);
		}
		finalBody.replaceChildren(...rows);
		applyFilter();
	};
	const sync = () => {
		backdrop.scrollTop = textarea.scrollTop;
		backdrop.scrollLeft = textarea.scrollLeft;
	};
	textarea.addEventListener("input", update);
	textarea.addEventListener("scroll", sync);
	update();
})();
