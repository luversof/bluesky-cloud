// 서비스 현황: 네임스페이스 고르기와 재시작 단추. 요청한 뒤 끝날 때까지 묻고, 상태를 그 서비스 바로 아래 줄에 보인다
(() => {
	// 네임스페이스를 고르면 바로 연다
	document.querySelector("[data-namespace]").addEventListener("change", (event) => event.target.form.requestSubmit());
	const table = document.querySelector("#service-summary");
	const ask = async (service, options) => {
		const response = await fetch(options ? "/services/restart" : `/services/restart?${new URLSearchParams({ service })}`, { headers: { Accept: "application/json" }, ...options });
		if (response.redirected || !response.ok) throw new Error(response.status);
		return response.json();
	};
	table.addEventListener("submit", async (event) => {
		event.preventDefault();
		const form = event.target;
		const service = form.elements.service.value;
		const button = form.querySelector("button");
		const line = form.closest("tr").nextElementSibling;
		const status = line.querySelector("[data-restart-status]");
		const show = (state) => {
			const running = !state.done && !state.error;
			button.disabled = running;
			if (running) button.setAttribute("aria-busy", "true");
			else button.removeAttribute("aria-busy");
			line.hidden = false;
			status.classList.toggle("text-error", Boolean(state.error));
			// 검색으로 윗줄이 숨어도 어느 서비스인지 알 수 있게 이름을 앞에 둔다
			status.textContent = `${service}: ${state.error ?? state.text}`;
			if (state.done) {
				const link = document.createElement("a");
				link.className = "link ml-2";
				link.href = `/refresh?${new URLSearchParams({ instance: service, read: "true" })}`;
				link.textContent = "새 Pod 설정 조회";
				status.append(link);
			}
		};
		const body = new URLSearchParams(new FormData(form));
		show({ text: "재시작을 요청하는 중입니다." });
		let failures = 0;
		try {
			let state = await ask(service, { method: "POST", body });
			show(state);
			while (!state.done && !state.error) {
				await new Promise((resolve) => setTimeout(resolve, 2000));
				try {
					state = await ask(service);
					failures = 0;
					show(state);
				} catch (error) {
					// 잠깐 끊긴 것은 넘긴다. Config Admin 자신을 재시작하면 로그인이 풀려 계속 실패한다
					if (++failures >= 5) throw error;
				}
			}
		} catch {
			show({ error: failures ? "재시작은 요청했지만 진행 상태를 읽지 못했습니다. 화면을 새로 고쳐 확인하세요." : "재시작을 요청하지 못했습니다. 화면을 새로 고친 뒤 다시 해 보세요." });
		}
	});
})();
