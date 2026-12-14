// Pod Properties 편집(modules.jte): 왼쪽 글을 고치면 오른쪽 결과를 다시 계산하고, 설정 키 · 값을 자동완성한다.
// 떠 있는 서비스를 불러오면 그 서비스 전용 대상에 저장할 수 있다(저장 막대). 그 밖의 출처 · 직접 쓰기는 보기만 한다.
document.addEventListener("DOMContentLoaded", () => {
	const form = document.querySelector("[data-module-form]");
	const area = form.querySelector("[data-module-text]");
	const list = form.querySelector("[data-module-suggest]");
	const result = form.querySelector("[data-module-result]");
	const message = form.querySelector("[data-alert=module-message]");
	const source = form.querySelector("[data-module-source]");
	const own = form.querySelector("[data-module-own]");
	const runner = form.elements.runner;
	// 줄 칠하기(js/editor-lines.js): 운영 값(대상) · 불러온 설정과 다르게 새로 쓰거나 고친 줄
	const lines = editorLines(area);
	// say: 잘못 · 실패(빨강), tell: 해낸 일(초록). 하나를 띄우면 다른 하나는 내린다
	const notice = form.querySelector("[data-alert=module-notice]");
	const show = (box, text) => {
		box.querySelector("[data-alert-text]").textContent = text ?? "";
		box.hidden = !text;
	};
	const say = (text) => {
		show(notice, "");
		show(message, text);
	};
	const tell = (text) => {
		show(message, "");
		show(notice, text);
	};
	// 로그인이 풀리면 로그인 화면으로 돌려보내진다: 그 HTML 을 결과로 쓰지 않는다
	const request = async (url, options) => {
		const response = await fetch(url, options);
		if (response.redirected || !response.ok) throw new Error(`요청이 실패했습니다(${response.status}). 새로고침해 보세요.`);
		return response;
	};

	// 결과 ---------------------------------------------------------------
	// 지금 쓰고 있는 줄이 아직 덜 됐으면(= 나 값이 없음) 빼고 계산한다: 치는 동안 오류로 결과가 사라지지 않게
	const finishedText = () => {
		const { start, end, line } = current();
		const at = line.indexOf("=");
		const unfinished = document.activeElement === area && (at < 0 || line.slice(at + 1).trim() === "");
		return unfinished ? area.value.slice(0, start) + area.value.slice(end) : area.value;
	};
	let running = null;
	let timer = 0;
	const preview = async () => {
		clearTimeout(timer);
		running?.abort();
		const mine = (running = new AbortController());
		result.setAttribute("aria-busy", "true");
		try {
			const body = new URLSearchParams(new FormData(form));
			body.set("text", finishedText());
			const html = await (await request("/modules/preview", { method: "POST", body, signal: mine.signal })).text();
			// 사용자가 접거나 편 모듈은 다시 그려도 그대로 둔다
			// (모듈이 하나도 없다가 생기면 공통은 처음대로 접힌다)
			const key = (item) => item.dataset.section ?? item.dataset.module;
			const alone = result.querySelectorAll('[data-module-view="module"] > *').length < 2;
			const opened = new Map([...result.querySelectorAll("details")].map((item) => [key(item), item.open && !("searchOpened" in item.dataset)]));
			result.innerHTML = html;
			result.querySelectorAll("details").forEach((item) => {
				if (opened.has(key(item)) && !(alone && item.matches(".module-common"))) item.open = opened.get(key(item));
			});
			search();
		} catch (error) {
			if (error.name === "AbortError") return;
			result.textContent = error.message;
		}
		if (running === mine) result.removeAttribute("aria-busy");
	};
	const previewSoon = () => {
		clearTimeout(timer);
		timer = setTimeout(preview, 600);
	};
	// 보기 방식: 두 방식이 결과에 함께 들어 있어 다시 계산하지 않는다
	const byButtons = form.querySelectorAll("[data-module-by]");
	const showBy = (by) => {
		result.dataset.by = by;
		byButtons.forEach((button) => button.setAttribute("aria-selected", button.dataset.moduleBy === by));
	};
	if (new URLSearchParams(location.search).get("by") === "property") showBy("property");
	byButtons.forEach((button) =>
		button.addEventListener("click", () => {
			const by = button.dataset.moduleBy;
			showBy(by);
			search();
			keepInUrl("by", by === "module" ? "" : by);
		}),
	);
	own.addEventListener("change", () => {
		result.toggleAttribute("data-own-only", own.checked);
		search();
	});

	// 검색: 모듈별은 설정 줄, Properties별은 설정 하나(section)가 한 건이다. 키는 bluesky-boot 부터 이어 붙인 이름으로도 찾는다
	const filter = form.querySelector("[data-module-filter]");
	const found = form.querySelector("[data-module-found]");
	// 접힌 곳에서 찾았으면 펼치고, 검색어를 지우면 다시 접는다
	const unfold = (item, query, matches) => {
		if (query !== "" && matches > 0 && !item.open) {
			item.open = true;
			item.dataset.searchOpened = "";
		} else if (query === "" && "searchOpened" in item.dataset) {
			item.open = false;
			delete item.dataset.searchOpened;
		}
	};
	const search = () => {
		const query = filter.value.trim().toLowerCase();
		let count = 0;
		result.querySelectorAll(".module-item").forEach((item) => {
			const byProperty = item.closest("[data-module-view]").dataset.moduleView === "property";
			const common = item.classList.contains("module-common");
			let matches = 0;
			item.querySelectorAll(".module-section").forEach((section) => {
				const name = section.querySelector("summary").textContent.trim();
				const prefix = byProperty ? item.dataset.module : `${item.dataset.module || "공통"} ${name}`;
				let shown = 0;
				(byProperty ? [section] : section.querySelectorAll("tr")).forEach((unit) => {
					unit.hidden = !`${prefix}.${unit.textContent.trim()}`.toLowerCase().includes(query);
					if (!unit.hidden && (!own.checked || common || unit.dataset.own === "true")) shown++;
				});
				section.hidden = shown === 0;
				unfold(section, query, shown);
				matches += shown;
			});
			item.hidden = matches === 0 && (query !== "" || (byProperty && own.checked));
			unfold(item, query, matches);
			if (byProperty === (result.dataset.by === "property")) count += matches;
		});
		boldMatches(result, result.querySelectorAll(".module-item .mono"), query);
		const searching = query !== "" && result.querySelector(".module-item") !== null;
		found.textContent = !searching ? "" : count === 0 ? "찾는 설정이 없습니다." : `${count}건`;
		document.dispatchEvent(new Event("toggle")); // 보이는 것이 바뀌었으니 모두 접기 단추(ui.js)를 맞춘다
	};
	// 모두 펼치기(ui.js 가 먼저 모듈을 편다)는 그 안의 제목까지 편다
	form.querySelector("[data-all-toggle]").addEventListener("click", (event) => {
		if (event.currentTarget.hasAttribute("data-all-closed")) return;
		result.querySelectorAll(`[data-module-view="${result.dataset.by}"] .module-section:not([hidden])`).forEach((section) => (section.open = true));
	});
	filter.value = new URLSearchParams(location.search).get("q") ?? "";
	filter.addEventListener("input", () => {
		search();
		keepInUrl("q", filter.value.trim());
	});
	// 저장 단추(서비스를 불러온 Pod Properties 편집)만 보낸다. Enter 따위로 폼이 보내지지 않게 한다
	form.addEventListener("submit", (event) => {
		if (event.submitter?.dataset.moduleSave === undefined) event.preventDefault();
	});
	form.elements.profiles.addEventListener("input", previewSoon);

	// 기존 설정 불러오기 ---------------------------------------------------
	let loadedText = "";
	let picked = source.value;
	// 저장 막대: 저장할 수 있는 서비스(전용 대상을 읽는)를 불러왔을 때만. 대상은 서버가 서비스 설정으로 다시 정한다
	const saveBar = form.querySelector("[data-module-save-bar]");
	const saveTo = (service, target) => {
		form.elements.service.value = target ? service : "";
		form.querySelector("[data-module-target]").textContent = target ?? "";
		saveBar.hidden = !target;
	};
	// keepText: 저장이 막혀 쓰던 글로 다시 열린 화면 - 글은 두고 기준(초록 띠) · 저장 대상만 다시 읽는다
	const load = async (keepText = false) => {
		say("");
		saveTo("", null);
		source.setAttribute("aria-busy", "true");
		try {
			const value = source.value;
			const loaded = await (await request(sourceUrl(value))).json();
			// 읽는 동안 다른 것(직접 쓰기 포함)으로 바꿨으면 늦게 온 결과는 버린다
			if (source.value !== value) {
				source.removeAttribute("aria-busy");
				return;
			}
			if (loaded.error) throw new Error(loaded.error);
			if (loaded.text === "") say("이 대상에는 bluesky-boot 설정이 없습니다.");
			loadedText = loaded.text;
			// 기준은 앱이 지금 쓰는 값: 반영 안 한 초안 줄도 고친 줄로 칠한다
			lines.setOriginal(loaded.original ?? loadedText);
			if (!keepText) {
				area.value = loadedText;
				area.scrollTop = area.scrollLeft = 0;
			}
			form.elements.profiles.value = loaded.profiles;
			if (source.value.startsWith("service:")) {
				saveTo(source.value.slice("service:".length), loaded.target);
				if (loaded.note) say(loaded.note);
			}
			lines.paint();
			preview();
		} catch (error) {
			say(`설정을 불러오지 못했습니다: ${error.message}`);
		}
		source.removeAttribute("aria-busy");
	};
	// 고를 때 헛걸음하지 않게 항목마다 bluesky-boot 설정 수를 붙이고, 없거나 읽지 못하는 것은 목록에서 뺀다(묶음이 비면 묶음째)
	const sourceUrl = (value) => {
		const at = value.indexOf(":");
		const [kind, id] = [value.slice(0, at), value.slice(at + 1)];
		const query = kind === "service" ? new URLSearchParams({ id }) : new URLSearchParams(id);
		query.set("runner", runner.value);
		return `/modules/${kind}?${query}`;
	};
	const countSources = () =>
		[...source.options].filter((option) => option.value !== "").forEach(async (option) => {
			try {
				const loaded = await (await request(sourceUrl(option.value))).json();
				const count = loaded.error ? 0 : loaded.text.split("\n").length - 1;
				option.textContent += loaded.error ? " · 읽지 못함" : count === 0 ? " · 설정 없음" : ` · 설정 ${count}개`;
				option.disabled = option.hidden = count === 0 && !option.selected;
				const group = option.parentElement;
				group.hidden = [...group.children].every((item) => item.hidden);
			} catch {
				// 수를 못 붙여도 고르면 까닭이 나온다
			}
		});
	// 직접 쓰기: 화면을 처음 연 상태(빈 글 · 기본 profile · 결과 없음)로 되돌린다
	const firstResult = result.innerHTML;
	const reset = () => {
		say("");
		saveTo("", null);
		area.value = loadedText = "";
		form.elements.profiles.value = "";
		lines.setOriginal("");
		lines.paint();
		running?.abort();
		result.removeAttribute("aria-busy");
		result.innerHTML = firstResult;
	};
	source.addEventListener("change", () => {
		const edited = area.value.trim() !== "" && area.value !== loadedText;
		const question = source.value === "" ? "쓰던 내용을 지우고 직접 쓰기로 바꿀까요?" : "쓰던 내용을 불러온 설정으로 바꿀까요?";
		if (edited && !confirm(question)) {
			source.value = picked;
			return;
		}
		picked = source.value;
		keepInUrl("source", picked);
		showEdit();
		if (picked !== "") load();
		else reset();
	});
	// Config Properties 대상을 불러오면 그 대상의 Config Properties 편집으로 고치러 갈 수 있다
	const editLink = form.querySelector("[data-module-edit]");
	const showEdit = () => {
		editLink.hidden = !picked.startsWith("properties:");
		editLink.href = `/edit?${picked.slice("properties:".length)}`;
	};
	showEdit();

	// 자동완성 -------------------------------------------------------------
	let metadata = [];
	const loadMetadata = async () => {
		try {
			const loaded = await (await request(`/modules/metadata?${new URLSearchParams({ runner: runner.value })}`)).json();
			metadata = loaded.properties;
			if (loaded.error) say(`자동완성 목록을 읽지 못했습니다: ${loaded.error}`);
		} catch (error) {
			say(`자동완성 목록을 읽지 못했습니다: ${error.message}`);
		}
	};
	runner.addEventListener("change", () => {
		loadMetadata();
		preview();
	});

	// 지금 줄: 줄 앞부터 커서까지
	const current = () => {
		const caret = area.selectionStart;
		const start = area.value.lastIndexOf("\n", caret - 1) + 1;
		const end = (area.value + "\n").indexOf("\n", caret);
		return { caret, start, end, before: area.value.slice(start, caret), line: area.value.slice(start, end) };
	};

	// 값이 모듈 이름 목록(쉼표로 구분)인 키
	const MODULE_LIST = /^bluesky-boot\.core\.(module-names|module-groups\.[^.=[]+)(\[\d+\])?$/;
	// 다른 줄에 쓴 키(와 값) · 모듈 이름 · 그룹 이름
	const written = (except) => {
		const keys = new Map();
		const modules = new Set();
		const groups = new Set();
		let offset = 0;
		for (const line of area.value.split("\n")) {
			const mine = offset === except;
			offset += line.length + 1;
			const at = line.indexOf("=");
			if (mine || at < 0 || line.trimStart().startsWith("#")) continue;
			const key = line.slice(0, at).trim();
			keys.set(key, line.slice(at + 1).trim());
			if (MODULE_LIST.test(key)) line.slice(at + 1).split(",").forEach((name) => name.trim() && modules.add(name.trim()));
			const module = key.match(/\.modules\.([^.]+)\./);
			if (module) modules.add(module[1]);
			const group = key.match(/\.(?:module-groups|groups)\.([^.]+)/);
			if (group) groups.add(group[1]);
		}
		return { keys, modules, groups };
	};

	// metadata 의 * 자리를 아는 모듈 · 그룹 이름(또는 지금 친 이름)으로 채운다. 채울 것이 없으면 그 앞까지만 권한다
	const expand = (name, typed, names) => {
		let heads = [[]];
		const done = new Set();
		for (const part of name.split(".")) {
			if (part !== "*") {
				heads.forEach((head) => head.push(part));
				continue;
			}
			heads = heads.flatMap((head) => {
				const before = head.at(-1);
				const known = new Set(before === "modules" ? names.modules : before === "groups" || before === "module-groups" ? names.groups : []);
				const at = head.join(".") + ".";
				// 치는 중인 이름도 모듈 · 그룹으로 보고 그 아래 설정을 권한다. 아는 이름을 치는 중이면 그것만 권한다
				const [naming, ...rest] = typed.startsWith(at) ? typed.slice(at.length).split(".") : [""];
				if (naming !== "" && (rest.length > 0 || ![...known].some((value) => value.startsWith(naming)))) known.add(naming);
				if (known.size === 0) done.add(at);
				return [...known].map((value) => [...head, value]);
			});
		}
		heads.forEach((head) => done.add(head.join(".")));
		return [...done];
	};

	const keyOptions = (typed, start) => {
		const names = written(start);
		const found = new Map();
		const below = new Map(); // 이름 자리에서 멈춘 키 → 이름 아래에 쓸 수 있는 설정
		for (const property of metadata) {
			for (const key of expand(property.name, typed, names)) {
				if (key.endsWith(".")) {
					const child = property.name.split("*.").slice(1).join("*.");
					below.set(key, [...(below.get(key) ?? []), ...(child ? [child] : [])]);
					const what = /\.modules\.$/.test(key) ? "모듈 이름" : /groups\.$/.test(key) ? "그룹 이름" : "이름";
					found.set(key, `${what}을 이어서 쓰세요${child ? `. 그 아래 설정: ${below.get(key).join(", ")}` : ""}`);
				} else if (!names.keys.has(key) && !found.has(key)) found.set(key, property.description ?? "");
			}
		}
		const word = typed.toLowerCase();
		const rank = (key) => (key.startsWith(word) ? 0 : 1);
		return [...found]
			.filter(([key]) => key.toLowerCase().includes(word) && (key !== typed || key.endsWith(".")))
			.sort(([a], [b]) => rank(a) - rank(b) || a.localeCompare(b))
			.slice(0, 60)
			.map(([text, sub]) => ({ text, sub }));
	};

	// 값 후보: 고를 수 있는 값(enum · boolean), 모듈 이름, 모듈 · 그룹이면 공통과 다른 모듈에 쓴 값
	const valueOptions = (key, typed, start) => {
		const names = written(start);
		const property = metadata.find((item) => new RegExp(`^${item.name.replace(/[.]/g, "\\.").replace(/\*/g, "[^.]+")}$`).test(key));
		const found = new Map((property?.values ?? []).map((value) => [value, ""]));
		if (MODULE_LIST.test(key)) names.modules.forEach((name) => found.set(name, "모듈"));
		const parent = key.replace(/\.(modules|groups)\.[^.]+\./, ".");
		if (parent !== key) {
			const add = (other, value) => value && found.set(value, [found.get(value), `${other} 에 쓴 값`].filter(Boolean).join(" · "));
			names.keys.forEach((value, other) => other !== key && other !== parent && other.replace(/\.(modules|groups)\.[^.]+\./, ".") === parent && add(other, value));
			add(parent, names.keys.get(parent));
		}
		return [...found].filter(([value]) => value.toLowerCase().includes(typed.toLowerCase()) && value !== typed).map(([text, sub]) => ({ text, sub }));
	};

	let active = -1;
	let range = null;
	let placed = [0, 0];
	const isOpen = () => !list.hidden;
	const close = () => {
		list.hidden = true;
		active = -1;
		area.removeAttribute("aria-activedescendant");
	};
	const mark = (index) => {
		const items = [...list.children];
		active = (index + items.length) % items.length;
		items.forEach((item, at) => item.setAttribute("aria-selected", String(at === active)));
		items[active].scrollIntoView({ block: "nearest" });
		area.setAttribute("aria-activedescendant", items[active].id);
	};

	// 고정폭 글꼴 · 줄바꿈 없음이라 커서 자리는 줄 · 칸 수로 나온다
	const place = (line, column) => {
		const style = getComputedStyle(area);
		const canvas = document.createElement("canvas").getContext("2d");
		canvas.font = `${style.fontSize} ${style.fontFamily}`;
		const height = parseFloat(style.lineHeight);
		const top = area.offsetTop + area.clientTop + parseFloat(style.paddingTop) + (line + 1) * height - area.scrollTop;
		const left = area.offsetLeft + parseFloat(style.paddingLeft) + column * canvas.measureText("x").width - area.scrollLeft;
		list.style.top = `${top}px`;
		list.style.left = `${Math.max(0, Math.min(left, area.offsetWidth - list.offsetWidth))}px`;
	};

	const suggest = (always) => {
		const { start, end, before, line } = current();
		const at = before.indexOf("=");
		if (before.trimStart().startsWith("#") || (!always && before.trim() === "")) return close();
		const key = before.slice(0, at).trim();
		// 모듈 이름 목록은 쉼표 다음 이름만 채운다
		const isList = at >= 0 && MODULE_LIST.test(key);
		const word = (at < 0 ? before : before.slice((isList ? Math.max(at, before.lastIndexOf(",")) : at) + 1)).trimStart();
		const options = at < 0 ? keyOptions(word, start) : valueOptions(key, word, start);
		if (options.length === 0) return close();
		const equals = line.indexOf("=");
		const comma = isList ? line.indexOf(",", before.length) : -1;
		range = { start: start + before.length - word.length, end: at < 0 && equals >= 0 ? start + equals : comma >= 0 ? start + comma : end, key: at < 0, equals: equals >= 0 };
		list.replaceChildren(
			...options.map(({ text, sub }, index) => {
				const item = document.createElement("li");
				item.id = `module-suggest-${index}`;
				item.setAttribute("role", "option");
				item.dataset.value = text;
				const name = document.createElement("span");
				name.className = "mono";
				name.textContent = text;
				item.append(name);
				if (sub) {
					const more = document.createElement("div");
					more.className = "combobox-sub";
					more.textContent = sub;
					item.append(more);
				}
				return item;
			}),
		);
		boldMatches(list, list.querySelectorAll(".mono"), word.toLowerCase());
		list.hidden = false;
		placed = [area.value.slice(0, start).split("\n").length - 1, before.length - word.length];
		place(...placed);
		list.scrollTop = 0;
		mark(0);
	};

	// insertText 는 Ctrl+Z 로 되돌릴 수 있다(못 쓰면 직접 바꾼다)
	const insert = (text, start, end) => {
		area.focus();
		area.setSelectionRange(start, end);
		if (document.execCommand("insertText", false, text)) return;
		area.setRangeText(text, start, end, "end");
		area.dispatchEvent(new Event("input", { bubbles: true }));
	};

	const accept = (item) => {
		const value = item.dataset.value;
		const isKey = range.key; // 글을 넣으면 값 후보로 바뀐다
		const more = isKey && !value.endsWith(".") && !range.equals;
		insert(value + (more ? "=" : ""), range.start, range.end);
		if (!isKey) close();
	};

	area.addEventListener("input", () => {
		lines.paint();
		previewSoon();
		suggest(false);
	});

	// 모듈 복사 -----------------------------------------------------------
	// 그 모듈의 줄(…modules.{이름}.…)을 새 이름으로 한 벌 더 쓰고 module-names 에 새 이름을 넣는다.
	// 글에 있는 줄만 복사한다
	const MODULE_NAMES = "bluesky-boot.core.module-names";
	result.addEventListener("click", (event) => {
		const button = event.target.closest("[data-module-copy]");
		if (!button) return;
		event.preventDefault(); // 제목 줄 안의 단추라 모듈이 접히지 않게
		const from = button.dataset.moduleCopy;
		const names = [...result.querySelectorAll('[data-module-view="module"] > .module-item[data-module]')].map((item) => item.dataset.module).filter(Boolean);
		const to = prompt(`${from} 모듈을 복사해 만들 새 모듈 이름`, `${from}-copy`)?.trim();
		if (!to) return;
		if (!/^[A-Za-z0-9_-]+$/.test(to)) return say("모듈 이름은 영문 · 숫자 · - · _ 만 씁니다.");
		if (names.includes(to)) return say(`${to} 는 이미 있는 모듈입니다. 다른 이름을 쓰세요.`);
		const marker = `.modules.${from}.`;
		const keyOf = (line) => (line.trimStart().startsWith("#") || !line.includes("=") ? "" : line.slice(0, line.indexOf("=")).trim());
		const text = area.value.split("\n");
		const copies = text.filter((line) => keyOf(line).includes(marker)).map((line) => line.replace(marker, `.modules.${to}.`));
		// 글에 module-names 줄이 있으면 그 순서 그대로 끝에 붙이고, 없으면(공통 설정 · Bundle 에서 옴) 지금 모듈 전부에 붙여 새 줄로 쓴다
		const at = text.findIndex((line) => keyOf(line) === MODULE_NAMES);
		const declared = at < 0 ? names : text[at].slice(text[at].indexOf("=") + 1).split(",").map((name) => name.trim()).filter(Boolean);
		const namesLine = `${MODULE_NAMES}=${[...declared, to].join(",")}`;
		if (at >= 0) text[at] = namesLine;
		while (text.length > 0 && text.at(-1).trim() === "") text.pop();
		const next = [...text, ...(at >= 0 ? [] : [namesLine]), ...copies, ""].join("\n");
		area.focus();
		area.select();
		// execCommand 로 바꿔야 Ctrl+Z 로 되돌릴 수 있다(input 이 나가 결과 · 줄 칠하기가 따라온다)
		if (!document.execCommand("insertText", false, next)) {
			area.value = next;
			area.dispatchEvent(new Event("input", { bubbles: true }));
		}
		tell(`${to} 모듈을 만들었습니다(${from} 의 줄 ${copies.length}개 복사). 저장하기 전까지는 글에만 있습니다.`);
	});
	area.addEventListener("keydown", (event) => {
		if (event.isComposing) return;
		if (event.ctrlKey && event.code === "Space") {
			event.preventDefault();
			suggest(true);
			return;
		}
		// 비어 있으면 Tab 으로 흐리게 보이는 예시를 그대로 채운다
		if (event.key === "Tab" && !event.shiftKey && !isOpen() && area.value === "") {
			event.preventDefault();
			insert(area.placeholder, 0, 0);
			close();
			preview();
			return;
		}
		if (!isOpen()) return;
		if (event.key === "ArrowDown" || event.key === "ArrowUp") {
			event.preventDefault();
			mark(active + (event.key === "ArrowDown" ? 1 : -1));
		} else if ((event.key === "Enter" || event.key === "Tab") && !event.shiftKey) {
			event.preventDefault();
			accept(list.children[active]);
		} else if (event.key === "Escape") {
			event.preventDefault();
			close();
		} else if (["ArrowLeft", "ArrowRight", "Home", "End", "PageUp", "PageDown"].includes(event.key)) close();
	});
	area.addEventListener("blur", close);
	// 긴 키를 치면 글상자가 옆으로 움직인다: 닫지 않고 따라가고, 그 줄이 위아래로 벗어나면 닫는다
	area.addEventListener("scroll", () => {
		if (!isOpen()) return;
		place(...placed);
		const top = parseFloat(list.style.top);
		if (top < area.offsetTop || top > area.offsetTop + area.offsetHeight) close();
	});
	area.addEventListener("click", close);
	list.addEventListener("mousedown", (event) => {
		event.preventDefault(); // 글상자가 초점을 잃지 않게
		const item = event.target.closest("li");
		if (item) accept(item);
	});

	loadMetadata();
	countSources();
	lines.paint();
	if (source.value !== "") load(area.value.trim() !== "");
	else if (area.value.trim() !== "") preview();
});
