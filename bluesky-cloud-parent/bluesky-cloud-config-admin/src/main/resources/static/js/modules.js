// Pod 모듈 편집(modules.jte): 왼쪽 글을 고치면 오른쪽 결과를 다시 계산하고, 설정 키 · 값을 자동완성한다.
// 떠 있는 서비스를 불러오면 받는 출처의 반영 안 한 초안을 모두 얹어 보이고, 여기서 고친 줄을 고른 곳의 초안에 담을 수 있다(담기 막대).
// 그 밖의 출처 · 직접 쓰기는 보기만 한다.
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
	const lines = editorLines(area, { gutter: true });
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
	// 초안에 담기 단추(서비스를 불러온 Pod 모듈 편집)만 보낸다. Enter 따위로 폼이 보내지지 않게 한다
	form.addEventListener("submit", (event) => {
		if (event.submitter?.dataset.moduleSave === undefined) event.preventDefault();
	});
	form.elements.profiles.addEventListener("input", previewSoon);

	// 기존 설정 불러오기 ---------------------------------------------------
	let loadedText = "";
	let picked = source.value;
	// 담기 막대: 담을 수 있는 서비스(config server 를 쓰는)를 불러왔을 때만. 담을 곳은 그 서비스가 묻는 application 가운데 고르고,
	// 서버가 서비스 설정으로 다시 확인한다. 담기가 막혀 다시 열린 화면은 고른 곳(data-initial)을 이어 간다
	const saveBar = form.querySelector("[data-module-save-bar]");
	const targetSelect = form.querySelector("[data-module-target]");
	let chosenTarget = targetSelect.dataset.initial || (new URLSearchParams(location.search).get("target") ?? "");
	const saveTo = (service, targets) => {
		form.elements.service.value = targets?.length ? service : "";
		targetSelect.replaceChildren(
			...(targets ?? []).map((target) => new Option(target.name, target.application, target.selected, target.selected)),
		);
		chosenTarget = targets?.find((target) => target.selected)?.application ?? chosenTarget;
		saveBar.hidden = !targets?.length || scope === "all";
	};
	// 보기 범위: 모듈 설정만(편집기) · 전체 설정(불러온 대상이 쓰는 모든 값, 보기만). 전체 설정을 보는 동안은 담기 막대를 내린다
	let scope = "module";
	const allView = form.querySelector("[data-module-all]");
	// 전체 설정의 줄 앞 표식도 편집기처럼 바깥 왼쪽 칸에(css .config-gutter). 줄마다 높이가 달라(# 묶음 줄) 그 줄 위치에 둔다
	const allGutter = document.createElement("div");
	allGutter.className = "config-gutter text-sm";
	allGutter.setAttribute("aria-hidden", "true");
	const allTags = document.createElement("div");
	allTags.style.position = "relative";
	allGutter.append(allTags);
	allView.parentElement.classList.add("config-gutter-wrap");
	allView.parentElement.prepend(allGutter);
	allView.addEventListener("scroll", () => (allTags.style.transform = `translateY(${-allView.scrollTop}px)`));
	const placeAllTags = () => {
		allTags.replaceChildren(
			...[...allView.children]
				.filter((row) => row.dataset.tag)
				.map((row) => {
					const tag = document.createElement("span");
					// 유틸 클래스는 js 에서 쓰면 CSS 빌드가 못 찾으므로 직접 둔다
					tag.style.position = "absolute";
					tag.style.insetInline = "0";
					tag.style.top = `${row.offsetTop + allView.clientTop}px`;
					tag.style.lineHeight = `${row.offsetHeight}px`;
					tag.textContent = row.dataset.tag;
					return tag;
				}),
		);
		allTags.style.transform = `translateY(${-allView.scrollTop}px)`;
	};
	let allText = "";
	let originalText = "";
	// 서비스를 불러왔을 때: 반영 안 한 초안(키 → 초안 위치, 같은 키는 우선순위가 가장 높은 것 하나 - 서버가 config server 순서로 합침),
	// 불러온 값(지금 값 + 모든 초안). 이와 다른 줄이 여기서 고친 줄 - 초안에 담기는 이것만 담는다
	let drafts = new Map();
	let loadedValues = new Map();
	// 초안 위치 번호: 우선순위 높은 곳이 1
	let originNumbers = new Map();
	// key=value 줄만(주석 · 빈 줄 빼고) 키 → 값. 값은 서버(ConfigEditService.parse)처럼 앞 공백만 지운다 - 끝 공백도 바뀐 값이다
	const valueOf = (line) => line.slice(line.indexOf("=") + 1).trimStart();
	const entries = (text) =>
		new Map(
			text
				.split("\n")
				.map((line) => line.trimStart())
				.filter((line) => line.includes("=") && !line.startsWith("#") && !line.startsWith("!"))
				.map((line) => [line.slice(0, line.indexOf("=")).trim(), valueOf(line)]),
		);
	// 줄 앞 표식(아래 범례가 풀이): 여기서 고친 줄은 ✎(담을 곳에 담김), 반영 안 한 초안 줄은 그 초안 위치 번호, 앞선 출처가 쥔 키는 ! 를 붙인다
	const draftTag = (key, value) => {
		const draft = drafts.get(key);
		if (form.elements.service.value && draft?.module !== false && loadedValues.get(key) !== value) return "✎";
		if (!draft) return null;
		return originNumbers.get(draft.origin) + (draft.shadowed ? "!" : "");
	};
	lines.paint((line) => {
		if (line.trimStart().startsWith("#") || !line.includes("=")) return null;
		const tag = draftTag(line.slice(0, line.indexOf("=")).trim(), valueOf(line));
		return tag ? { className: "", tag } : null;
	});
	const legend = form.querySelector("[data-module-draft-legend]");
	const tagBadge = (text) => {
		const badge = document.createElement("span");
		badge.className = "config-tag";
		badge.textContent = text;
		return badge;
	};
	const renderLegend = () => {
		legend.hidden = !form.elements.service.value;
		const items = [...originNumbers].map(([origin, number]) => {
			const item = document.createElement("li");
			const link = document.createElement("a");
			const draft = [...drafts.values()].find((each) => each.origin === origin);
			link.className = "link mono";
			link.href = draft.originHref;
			link.title = `${origin} 의 바뀐 점 · 반영`;
			link.textContent = origin;
			const only = [...drafts.values()].every((each) => each.origin !== origin || !each.module);
			item.append(tagBadge(number), link, ` 의 반영 안 한 초안${only ? " (모듈 설정이 아닌 키만 - 전체 설정에서 보입니다)" : ""}`);
			return item;
		});
		const edited = document.createElement("li");
		edited.append(tagBadge("✎"), `여기서 고친 줄 - 초안에 담으면 ${targetSelect.selectedOptions[0]?.text ?? "담을 곳"} 의 초안이 됩니다`);
		items.push(edited);
		if ([...drafts.values()].some((draft) => draft.shadowed)) {
			const shadowed = document.createElement("li");
			shadowed.append(tagBadge("!"), "환경변수 · 실행 인자처럼 config server 보다 앞선 출처가 쥔 키 - 반영해도 서비스 값은 안 바뀝니다");
			items.push(shadowed);
		}
		legend.querySelector("ul").replaceChildren(...items);
	};
	// 불러온 전체 설정 위에 모듈 설정과 같은 기준(앱이 지금 쓰는 값)으로 바뀐 점을 얹는다:
	// 반영 안 한 초안 · 이 화면에서 고친 값은 맨 위 묶음(초록), 그 키의 지금 값은 빨강, 지운 키는 맨 위에 빨강으로
	const showAllText = (text) => {
		allText = text ?? "";
		renderAll();
	};
	// 지금 값과 달라지는 키: 모듈 설정(편집기 - 반영 안 한 초안 · 여기서 고친 줄)과 편집기에 없는 모듈 밖 키의 초안
	const pendingChanges = () => {
		// 직접 쓰기는 얹을 전체 설정이 없다
		const now = entries(picked === "" ? "" : area.value);
		const before = entries(originalText);
		// 모듈 설정이 아닌 키의 초안은 편집기에 없어 서버가 준 값으로 얹는다(비밀값은 가려 와 값끼리 견주지 않는다)
		const others = [...drafts.values()].filter((draft) => !draft.module);
		others.forEach((draft) => before.set(draft.key, draft.now));
		const changed = [
			...[...now].filter(([key, value]) => before.get(key) !== value),
			...others.filter((draft) => draft.after != null).map((draft) => [draft.key, draft.after]),
		];
		const removed = [
			...[...before.keys()].filter((key) => !now.has(key) && drafts.get(key)?.module !== false),
			...others.filter((draft) => draft.after == null).map((draft) => draft.key),
		];
		return { before, changed, removed, others };
	};
	// 보기 범위 단추의 배지: 바뀔 키 수. 모듈 설정만에는 모듈 밖 초안이 없어 전체 설정 수가 더 클 수 있다
	const showCounts = () => {
		const { changed, removed, others } = pendingChanges();
		const all = changed.length + removed.length;
		for (const [scopeName, count, what] of [["module", all - others.length, "모듈 설정"], ["all", all, "전체 설정"]]) {
			const badge = form.querySelector(`[data-scope-count=${scopeName}]`);
			badge.hidden = count === 0;
			badge.textContent = count;
			badge.title = `${what}에서 지금 값과 달라질 키 ${count}개(반영 안 한 초안 · 여기서 고친 줄)`;
		}
	};
	const renderAll = () => {
		const { before, changed, removed } = pendingChanges();
		const touched = new Set([...changed.map(([key]) => key), ...removed]);
		const row = (text, className, title, tag) => {
			const item = document.createElement("div");
			if (className) item.className = className;
			if (title) item.title = title;
			if (tag) item.dataset.tag = tag;
			item.append(text);
			return item;
		};
		const heading = "hint font-semibold mt-3 first:mt-0";
		const top =
			touched.size === 0
				? []
				: [
						row("# 반영 전(초안 · 이 화면에서 고친 값)", heading),
						...changed.map(([key, value]) => row(`${key}=${value}`, "config-edited", "반영하면 쓰일 값", draftTag(key, value))),
						...removed.map((key) => row(`${key}=${before.get(key)}`, "config-removed", "반영하면 지워지는 값", draftTag(key, undefined))),
					];
		// 출처 묶음 사이 빈 줄은 # 줄 위 여백으로 대신한다
		const rest = allText
			.split("\n")
			.filter((line) => line !== "")
			.map((line) =>
				line.startsWith("# ")
					? row(line, heading)
					: touched.has(line.slice(0, line.indexOf("=")))
						? row(line, "config-removed", "반영하면 바뀌는 지금 값")
						: row(line),
			);
		if (top.length + rest.length === 0) {
			allView.textContent = picked === "" ? "직접 쓰기에는 전체 설정이 없습니다. 편집 기준을 고르세요." : "설정이 없습니다.";
			placeAllTags();
			return;
		}
		allView.replaceChildren(...top, ...rest);
		placeAllTags();
	};
	const showScope = (next) => {
		scope = next;
		form.querySelectorAll("[data-module-scope]").forEach((tab) => tab.setAttribute("aria-selected", tab.dataset.moduleScope === scope));
		form.querySelectorAll("[data-scope-view]").forEach((view) => (view.hidden = view.dataset.scopeView !== scope));
		// 보이고 나서 그려야 줄 위치(표식 칸)를 잴 수 있다
		if (scope === "all") renderAll();
		saveBar.hidden = !form.elements.service.value || scope === "all";
	};
	form.querySelectorAll("[data-module-scope]").forEach((tab) =>
		tab.addEventListener("click", () => {
			showScope(tab.dataset.moduleScope);
			keepInUrl("scope", scope === "module" ? "" : scope);
		}),
	);
	showAllText("");
	if (new URLSearchParams(location.search).get("scope") === "all") showScope("all");
	// 떠 있는 서비스가 config server 에 묻는 요청 · 받아 둔 출처(서비스를 불러왔을 때만)
	const requestBox = form.querySelector("[data-module-request]");
	const showRequest = (request) => {
		requestBox.hidden = !request;
		if (!request) return;
		// 주소는 앱이 묻는 k8s 안 주소 그대로 보이고, 누르면 Config Admin 이 대신 읽은 응답을 연다
		const url = requestBox.querySelector("[data-request-url]");
		url.textContent = request.url ?? "(앱 설정에 spring.cloud.config.uri 가 없어 주소를 알 수 없습니다)";
		url.href = request.raw;
		requestBox.querySelector("[data-request-application]").replaceChildren(
			...request.application.split(",").map((name) => {
				const link = document.createElement("a");
				link.className = "link mono";
				// Pod 정보가 아니라 이 Config Admin 에서 그 이름의 Config Properties(config server 가 주는 값)를 연다
				link.href = `/edit?${new URLSearchParams({ application: name.trim() })}`;
				link.title = `Config Properties 에서 ${name.trim()} 열기`;
				link.textContent = name.trim();
				return link;
			}),
		);
		requestBox.querySelector("[data-request-profile]").textContent = request.profile;
		requestBox.querySelector("[data-request-label]").textContent = request.label + (request.defaultLabel ? " (기본값)" : "");
		requestBox.querySelector("[data-request-sources-title]").textContent = `받아 둔 config 출처 ${request.sources.length}개 (위가 우선)`;
		requestBox.querySelector("[data-request-sources]").replaceChildren(
			...request.sources.map((name) => {
				const item = document.createElement("li");
				item.className = "break-all";
				item.textContent = name;
				return item;
			}),
		);
	};
	// 서비스를 불러오면 반영 목록으로 가는 단추를 단다
	const draftsLink = form.querySelector("[data-module-drafts-link]");
	const showDrafts = (loaded) => {
		drafts = new Map((loaded?.drafts ?? []).map((draft) => [draft.key, draft]));
		loadedValues = entries(loaded ? loadedText : "");
		originNumbers = new Map(
			[...new Map([...drafts.values()].map((draft) => [draft.origin, draft.rank]))]
				.sort(([, a], [, b]) => a - b)
				.map(([origin], index) => [origin, String(index + 1)]),
		);
		renderLegend();
		draftsLink.hidden = !loaded?.draftsHref;
		if (loaded?.draftsHref) draftsLink.href = loaded.draftsHref;
	};
	// keepText: 저장이 막혀 쓰던 글로 다시 열린 화면 - 글은 두고 기준(초록 띠) · 저장 대상만 다시 읽는다
	const load = async (keepText = false) => {
		say("");
		saveTo("", null);
		showRequest(null);
		showDrafts(null);
		allView.textContent = "불러오는 중…";
		placeAllTags();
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
			originalText = loaded.original ?? loadedText;
			lines.setOriginal(originalText);
			if (!keepText) {
				area.value = loadedText;
				form.elements.opened.value = loaded.opened ?? "";
				area.scrollTop = area.scrollLeft = 0;
			}
			showAllText(loaded.all);
			// 불러온 설정의 profile 은 그 Pod · 대상이 정한 값이라 바꾸지 못한다(보내는 값에는 남도록 disabled 가 아니라 readOnly)
			form.elements.profiles.value = loaded.profiles;
			form.elements.profiles.readOnly = true;
			form.elements.profiles.title = "불러온 설정의 profile 이라 바꿀 수 없습니다. 바꿔 보려면 편집 기준을 직접 쓰기로 고르세요.";
			if (source.value.startsWith("service:")) {
				saveTo(source.value.slice("service:".length), loaded.targets);
				showRequest(loaded.request);
				showDrafts(loaded);
				if (loaded.note) say(loaded.note);
			}
			lines.paint();
			showCounts();
			// 전체 설정은 초안 위치를 받은 뒤에 다시 그린다(모듈 밖 초안 · 표식)
			if (scope === "all") renderAll();
			preview();
		} catch (error) {
			showAllText("");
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
		if (kind === "service" && value === picked && chosenTarget) query.set("target", chosenTarget);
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
		showRequest(null);
		showDrafts(null);
		area.value = loadedText = originalText = "";
		showAllText("");
		form.elements.profiles.value = "";
		form.elements.profiles.readOnly = false;
		form.elements.profiles.title = "";
		lines.setOriginal("");
		lines.paint();
		showCounts();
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
		// 담을 곳은 서비스마다 다르다
		chosenTarget = "";
		keepInUrl("target", "");
		showEdit();
		if (picked !== "") load();
		else reset();
	});
	// 담을 곳: 편집기는 이미 모든 초안을 얹은 값이라 다시 불러오지 않고, 고친 줄 끝의 담을 곳만 바꾼다
	targetSelect.addEventListener("change", () => {
		chosenTarget = targetSelect.value;
		keepInUrl("target", chosenTarget);
		renderLegend();
		lines.paint();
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
		// 불러오는 키는 버전이 아는 것뿐이라, 아직 고치지 않았으면 그 버전으로 다시 불러온다
		if (picked !== "" && area.value === loadedText) load();
		else preview();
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
		showCounts();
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
