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
	const THIS = "이 화면";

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
	};
	const sync = () => {
		backdrop.scrollTop = textarea.scrollTop;
		backdrop.scrollLeft = textarea.scrollLeft;
	};
	textarea.addEventListener("input", update);
	textarea.addEventListener("scroll", sync);
	update();
})();
