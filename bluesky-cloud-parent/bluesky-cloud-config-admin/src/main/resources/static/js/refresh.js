// Pod: 인스턴스 고르기는 공통 multiPick(js/ui.js picklist). 여기서는 고른 칩을 보고 단추 · refresh 종류를 맞춘다
(() => {
	const form = document.querySelector("[data-instance-picker]");
	if (!form) return;
	const items = form.querySelector("[data-picklist-items]");
	const count = document.querySelector("[data-chip-count]");
	const send = document.querySelector("[data-send]");
	const sendCount = document.querySelector("[data-send-count]");
	const read = document.querySelector("[data-read]");
	const modes = [...document.querySelectorAll("input[name=mode]")];
	// 서버가 설정 조회 결과(바뀔 키)로 고른 방식. 이와 다르게 고른 것만 주소에 남기고, 고른 까닭은 다르게 고르면 내린다
	const suggested = document.querySelector("[data-mode-suggested]")?.dataset.modeSuggested ?? "BLUESKY";
	const modeReason = document.querySelector("[data-mode-reason]");
	modes.forEach((radio) => radio.addEventListener("change", () => modeReason && (modeReason.hidden = radio.value !== suggested)));
	const note = document.querySelector("[data-endpoint-note]");
	// 고른 인스턴스가 열어 둔 actuator 엔드포인트(key -> 이름 Set, 못 읽으면 null). 한 번 물은 것은 다시 묻지 않는다
	const known = new Map();
	// 고르지 않은 칩도 숨긴 채(입력 disabled) 그려져 있다
	const chosen = () => [...items.querySelectorAll("input[name=instance]:not(:disabled)")].map((input) => input.value);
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
		items.querySelectorAll("[data-pick-key]").forEach((chip) => {
			const names = known.get(chip.dataset.pickKey);
			const lacks = names === null || (names !== undefined && modes.some((radio) => !names.has(radio.dataset.endpoint)));
			chip.classList.toggle("chip-warn", lacks);
			chip.title = names === undefined ? "" : names === null ? "엔드포인트를 확인하지 못했습니다" : `열린 엔드포인트: ${[...names].join(", ")}`;
		});
		// 설정 조회로 바뀔 값을 본 인스턴스 그대로일 때만 보낼 수 있다
		const readKeys = form.dataset.readKeys ? form.dataset.readKeys.split("\n") : [];
		const sameAsRead = keys.length === readKeys.length && keys.every((key) => readKeys.includes(key));
		// 설정 조회 결과에서 「refresh 요청에 넣기」를 체크한 곳에만 보낸다
		const picks = [...document.querySelectorAll("[data-send-pick]")].filter((pick) => pick.checked);
		// 체크한 곳 모두 바뀔 값이 0개면(확인 못 한 곳 -1 은 빼고) 단추를 보통 단추로 낮춘다
		const nothingChanges = picks.length > 0 && picks.every((pick) => pick.dataset.pending === "0");
		send.disabled = keys.length === 0 || modes.every((radio) => radio.disabled) || !sameAsRead || picks.length === 0;
		send.classList.toggle("btn-primary", !nothingChanges);
		sendCount.textContent = sameAsRead && picks.length > 0 ? ` (${picks.length}곳)` : "";
		// 꺼진 단추에는 title 이 뜨지 않으므로 까닭을 고른 개수 옆에 글로 보인다
		const why = !sameAsRead ? (reading ? "고른 인스턴스의 설정을 읽는 중입니다" : "설정을 읽으면 refresh 요청을 할 수 있습니다")
			: document.querySelector("[data-refresh-result]") ? "요청을 보냈습니다. 다시 보내려면 설정 다시 조회를 누르세요"
			: picks.length === 0 ? "위 설정 조회에서 refresh 요청에 넣을 곳을 체크하세요"
			: nothingChanges ? "체크한 곳은 바뀔 값이 없습니다. 그래도 요청할 수 있습니다" : "";
		count.textContent = keys.length === 0 ? "먼저 위에서 인스턴스를 찾아 고르세요" : `${keys.length}개 고름` + (why ? ` · ${why}` : "");
		// 고른 인스턴스 · refresh 종류 · 조회 여부를 주소에 남긴다(주소로 열면 같은 화면, 보낸 뒤 새로 고침해도 다시 보내지 않고 다시 읽는다)
		const params = new URLSearchParams();
		new FormData(form).forEach((value, name) => {
			// mode 는 서버가 고른 것과 같으면 빼서, 주소로 다시 열 때 새 조회 결과로 다시 고르게 둔다
			if (["application", "profile", "label", "instance"].includes(name) || (name === "mode" && value !== suggested)) params.append(name, value);
		});
		if (sameAsRead && keys.length > 0) params.set("read", "true");
		history.replaceState(null, "", `/refresh${params.size ? `?${params}` : ""}`);
	};
	const lookup = async () => {
		const unknown = chosen().filter((key) => !known.has(key));
		if (unknown.length === 0) return;
		unknown.forEach((key) => known.set(key, undefined));
		try {
			const response = await fetch(`/refresh/endpoints?${unknown.map((key) => `instance=${encodeURIComponent(key)}`).join("&")}`, { headers: { Accept: "application/json" } });
			if (!response.ok) throw new Error(response.status);
			(await response.json()).forEach((found) => known.set(found.instance, found.error ? null : new Set(found.names)));
		} catch {
			unknown.forEach((key) => known.set(key, null));
		}
		applyEndpoints();
	};
	// 고른 인스턴스가 바뀌면 잠깐 뒤(칩을 잇달아 고르는 동안은 한 번만) 설정 조회 칸만 새로 받아 바꾼다
	const area = document.querySelector("[data-read-area]");
	// 앱 재시작: 요청한 뒤 끝날 때까지 묻는다. 상태는 서비스별로 들고 있어, 고른 인스턴스가 바뀌어 칸을 새로 받아도 남는다
	const restartArea = document.querySelector("[data-restart-area]");
	const restarts = new Map();
	const paintRestarts = () =>
		restartArea.querySelectorAll("[data-restart]").forEach((row) => {
			const state = restarts.get(row.dataset.restart);
			if (!state) return;
			const running = !state.done && !state.error;
			const button = row.querySelector("button");
			button.disabled = running;
			if (running) button.setAttribute("aria-busy", "true");
			else button.removeAttribute("aria-busy");
			const status = row.querySelector("[data-restart-status]");
			status.classList.toggle("text-error", Boolean(state.error));
			status.textContent = state.error ?? state.text;
			if (state.done) {
				// 주소의 옛 인스턴스는 서버가 같은 서비스의 새 인스턴스로 바꿔 준다
				const link = document.createElement("a");
				link.className = "link ml-2";
				link.href = location.href;
				link.textContent = "새 Pod 설정 조회";
				status.append(link);
			}
		});
	const askRestart = async (service, options) => {
		const response = await fetch(options ? "/refresh/restart" : `/refresh/restart?${new URLSearchParams({ service })}`, { headers: { Accept: "application/json" }, ...options });
		if (response.redirected || !response.ok) throw new Error(response.status);
		const state = await response.json();
		restarts.set(service, state);
		paintRestarts();
		return state;
	};
	restartArea.addEventListener("submit", async (event) => {
		event.preventDefault();
		const service = event.target.dataset.restart;
		const body = new URLSearchParams(new FormData(event.target));
		restarts.set(service, { text: "재시작을 요청하는 중입니다." });
		paintRestarts();
		let failures = 0;
		try {
			let state = await askRestart(service, { method: "POST", body });
			while (!state.done && !state.error) {
				await new Promise((resolve) => setTimeout(resolve, 2000));
				try {
					state = await askRestart(service);
					failures = 0;
				} catch (error) {
					// 잠깐 끊긴 것은 넘긴다. Config Admin 자신을 재시작하면 로그인이 풀려 계속 실패한다
					if (++failures >= 5) throw error;
				}
			}
		} catch {
			restarts.set(service, { error: failures ? "재시작은 요청했지만 진행 상태를 읽지 못했습니다. 화면을 새로 고쳐 확인하세요." : "재시작을 요청하지 못했습니다. 화면을 새로 고친 뒤 다시 해 보세요." });
			paintRestarts();
		}
	});
	const setOf = (keys) => [...keys].sort().join("\n");
	let requested = setOf(form.dataset.readKeys ? form.dataset.readKeys.split("\n") : []);
	let reading = false;
	let readTimer;
	let readSeq = 0;
	const autoRead = () => {
		const keys = chosen();
		clearTimeout(readTimer);
		// 마지막으로 읽은(읽으려던) 것과 같으면 다시 읽지 않는다 - 실패해도 같은 것을 되풀이해 묻지 않는다
		reading = setOf(keys) !== requested;
		if (!reading) return;
		readTimer = setTimeout(async () => {
			requested = setOf(keys);
			const seq = ++readSeq;
			area.setAttribute("aria-busy", "true");
			area.style.opacity = "0.5";
			try {
				const params = new URLSearchParams(keys.map((key) => ["instance", key]));
				params.set("read", "true");
				const response = await fetch(`/refresh?${params}`, { headers: { Accept: "text/html" } });
				if (!response.ok) throw new Error(response.status);
				const page = new DOMParser().parseFromString(await response.text(), "text/html");
				if (seq !== readSeq) return;
				area.replaceChildren(...page.querySelector("[data-read-area]").childNodes);
				restartArea.replaceChildren(...page.querySelector("[data-restart-area]").childNodes);
				paintRestarts();
				form.dataset.readKeys = page.querySelector("[data-instance-picker]").dataset.readKeys;
				// 앞서 보낸 refresh 결과는 이제 고른 인스턴스와 맞지 않는다
				document.querySelector("[data-refresh-result]")?.remove();
				bindSnapshots(area);
				// js/ui.js 가 새로 들어온 조각에 도움말 · 접힘 기억을 다시 건다
				area.dispatchEvent(new CustomEvent("htmx:afterSwap", { bubbles: true, detail: { target: area } }));
			} catch {
				if (seq !== readSeq) return;
				form.dataset.readKeys = "";
				area.replaceChildren(document.querySelector("template[data-read-failed]").content.cloneNode(true));
			} finally {
				if (seq === readSeq) {
					reading = false;
					area.removeAttribute("aria-busy");
					area.style.opacity = "";
					applyEndpoints();
				}
			}
		}, 500);
	};
	const refresh = () => {
		read.disabled = chosen().length === 0;
		autoRead();
		applyEndpoints();
		lookup();
	};
	// picklist 가 칩을 보이고 숨길 때(hidden 속성)마다
	new MutationObserver(refresh).observe(items, { subtree: true, attributes: true, attributeFilter: ["hidden"], childList: true });
	refresh();
	// 보낸 결과는 맨 아래 단계라, 열자마자 그 자리로 내려간다
	document.querySelector("[data-refresh-result]")?.scrollIntoView({ block: "center" });
	// 설정 조회 결과(처음 그린 것 · 새로 받은 것)에 검색 · 체크를 건다
	function bindSnapshots(root) {
		root.querySelectorAll("[data-send-pick]").forEach((pick) => pick.addEventListener("change", applyEndpoints));
		// 바뀔 값이 있는 곳만 체크(확인 못 한 곳 -1 과 0 은 뺀다)
		root.querySelectorAll("[data-pick-pending]").forEach((button) => button.addEventListener("click", () => {
			root.querySelectorAll("[data-send-pick]").forEach((pick) => (pick.checked = Number(pick.dataset.pending) > 0));
			applyEndpoints();
		}));
		root.querySelectorAll("[data-prop-filter]").forEach((input) => {
			const snapshot = input.closest("[data-snapshot]");
			const groups = [...snapshot.querySelectorAll("[data-source]")];
			const pending = [...snapshot.querySelectorAll("[data-pending-key]")];
			input.addEventListener("input", () => {
				const query = input.value.trim().toLowerCase();
				pending.forEach((row) => (row.hidden = query !== "" && !row.textContent.toLowerCase().includes(query)));
				// 바뀔 값 개수도 검색 결과에 맞추고, 하나도 안 남으면 표 대신 안내를 보인다
				const count = snapshot.querySelector("[data-pending-count]");
				if (count) {
					const shown = pending.filter((row) => !row.hidden).length;
					count.textContent = query === "" ? `${count.dataset.total}개` : `${shown}개 (전체 ${count.dataset.total}개 중)`;
					snapshot.querySelector("[data-pending-table]").hidden = shown === 0;
					snapshot.querySelector("[data-pending-empty]").hidden = shown > 0;
				}
				groups.forEach((group) => {
					// 출처 이름이 맞으면 그 출처의 키를 모두 보인다.
					const sourceHit = group.dataset.source.toLowerCase().includes(query);
					let shown = 0;
					group.querySelectorAll("[data-prop]").forEach((row) => {
						row.hidden = !sourceHit && !row.textContent.toLowerCase().includes(query);
						if (!row.hidden) shown++;
					});
					group.hidden = shown === 0;
					group.open = query !== "" && shown > 0;
					// 가려진 키에서 찾았으면 그 펼침도 연다
					group.querySelectorAll("[data-shadowed]").forEach((inner) => {
						const hit = [...inner.querySelectorAll("[data-prop]")].some((row) => !row.hidden);
						inner.hidden = !hit;
						inner.open = query !== "" && hit;
					});
				});
				boldMatches(snapshot, [...pending, ...snapshot.querySelectorAll("[data-prop], [data-source] > summary > .mono")].filter((found) => !found.hidden), query);
				snapshot.querySelector("[data-props-empty]").hidden = groups.some((group) => !group.hidden);
			});
		});
		// 바뀔 값만 보기: 그 인스턴스의 전체 설정 목록(출처별)을 숨긴다
		root.querySelectorAll("[data-only-pending]").forEach((box) => {
			const apply = () => box.closest("[data-snapshot]").querySelectorAll("[data-all-props]").forEach((list) => (list.hidden = box.checked));
			box.addEventListener("change", apply);
			apply();
		});
	}
	bindSnapshots(document);
	modes.forEach((radio) => radio.addEventListener("change", applyEndpoints));
})();
