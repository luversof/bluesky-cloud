// 모든 화면 공통: 접는 안내 상자(data-remember-open)의 접고 편 상태를 이 브라우저에 기억한다
(() => {
	for (const details of document.querySelectorAll("details[data-remember-open]")) {
		const key = `config-admin.open.${details.dataset.rememberOpen}`;
		const saved = localStorage.getItem(key);
		if (saved !== null) details.open = saved === "1";
		details.addEventListener("toggle", () => localStorage.setItem(key, details.open ? "1" : "0"));
	}
})();
