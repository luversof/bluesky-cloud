// Pod: 왼쪽에서 고른 인스턴스를 보고 단추 · refresh 종류를 맞춘다
(() => {
	const form = document.querySelector("[data-instance-picker]");
	if (!form) return;
	const rows = [...form.querySelectorAll("[data-instance]")];
	const boxOf = (row) => row.querySelector("[name=instance]");
	const count = document.querySelector("[data-chip-count]");
	const send = document.querySelector("[data-send]");
	const sendCount = document.querySelector("[data-send-count]");
	const read = document.querySelector("[data-read]");
	const modes = [...document.querySelectorAll("input[name=mode]")];
	const note = document.querySelector("[data-endpoint-note]");
	// 고른 인스턴스가 열어 둔 actuator 엔드포인트(key -> 이름 Set, 못 읽으면 null). 한 번 물은 것은 다시 묻지 않는다
	const known = new Map();
	const chosen = () => rows.map(boxOf).filter((box) => box.checked).map((box) => box.value);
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
		rows.forEach((row) => {
			const names = known.get(boxOf(row).value);
			const lacks = names instanceof Set ? modes.filter((radio) => !names.has(radio.dataset.endpoint)).map((radio) => radio.dataset.endpoint) : [];
			const warn = row.querySelector("[data-instance-warn]");
			warn.textContent = names === null ? "엔드포인트 확인 못 함" : lacks.length ? `${lacks.join(" · ")} 없음` : "";
			warn.hidden = warn.textContent === "";
			row.title = names instanceof Set ? `열린 엔드포인트: ${[...names].join(", ")}` : "";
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
		const why = !sameAsRead ? "설정 조회를 하면 refresh 요청을 할 수 있습니다"
			: picks.length === 0 ? "아래 설정 조회 결과에서 refresh 요청에 넣을 곳을 체크하세요"
			: nothingChanges ? "체크한 곳은 바뀔 값이 없습니다. 그래도 요청할 수 있습니다" : "";
		count.textContent = keys.length === 0 ? "왼쪽에서 인스턴스를 고르세요" : `${keys.length}개 고름` + (why ? ` · ${why}` : "");
		// 고른 인스턴스 · refresh 종류 · 조회 여부를 주소에 남긴다(주소로 열면 같은 화면, 보낸 뒤 새로 고침해도 다시 보내지 않고 다시 읽는다)
		const params = new URLSearchParams();
		new FormData(form).forEach((value, name) => {
			// mode 는 기본(BLUESKY)이면 빼서 주소를 짧게 둔다
			if (["application", "profile", "label", "instance"].includes(name) || (name === "mode" && value !== "BLUESKY")) params.append(name, value);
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
	const refresh = () => {
		read.disabled = chosen().length === 0;
		applyEndpoints();
		lookup();
	};
	// 검색은 줄을 숨기기만 하고, 모두 고르기는 보이는 줄에만 듣는다
	const all = document.querySelector("[data-instance-all]");
	const filter = document.querySelector("[data-instance-filter]");
	const visible = () => rows.filter((row) => !row.hidden).map(boxOf);
	const syncAll = () => {
		if (!all) return;
		const boxes = visible();
		const on = boxes.filter((box) => box.checked).length;
		all.checked = on > 0 && on === boxes.length;
		all.indeterminate = on > 0 && on < boxes.length;
	};
	filter?.addEventListener("input", () => {
		const query = filter.value.trim().toLowerCase();
		rows.forEach((row) => (row.hidden = !row.textContent.toLowerCase().includes(query)));
		syncAll();
	});
	all?.addEventListener("change", () => {
		visible().forEach((box) => (box.checked = all.checked));
		syncAll();
		refresh();
	});
	rows.forEach((row) => boxOf(row).addEventListener("change", () => {
		syncAll();
		refresh();
	}));
	syncAll();
	refresh();
	document.querySelectorAll("[data-send-pick]").forEach((pick) => pick.addEventListener("change", applyEndpoints));
	modes.forEach((radio) => radio.addEventListener("change", applyEndpoints));
	document.querySelectorAll("[data-prop-filter]").forEach((input) => {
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
			});
			boldMatches(snapshot, [...pending, ...snapshot.querySelectorAll("[data-prop], [data-source] > summary > .mono")].filter((found) => !found.hidden), query);
			snapshot.querySelector("[data-props-empty]").hidden = groups.some((group) => !group.hidden);
		});
	});
	// 바뀔 값만 보기: 그 인스턴스의 전체 설정 목록(출처별)을 숨긴다
	document.querySelectorAll("[data-only-pending]").forEach((box) => {
		const apply = () => box.closest("[data-snapshot]").querySelectorAll("[data-all-props]").forEach((list) => (list.hidden = box.checked));
		box.addEventListener("change", apply);
		apply();
	});
})();
