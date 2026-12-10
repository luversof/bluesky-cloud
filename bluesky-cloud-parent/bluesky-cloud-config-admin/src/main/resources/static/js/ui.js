// 모든 화면 공통: 접는 구역(data-remember-open - 안내 상자 · 위 출처 · 편집 대상 · Bundle 이력)의 접고 편 상태를 이 브라우저에 기억한다.
// 기억이 없으면 마크업의 처음 상태(open 여부)를 따른다. 위 출처는 출처 이름마다 기억해 다른 앱 화면에서도 같다
(() => {
	for (const details of document.querySelectorAll("details[data-remember-open]")) {
		const key = `config-admin.open.${details.dataset.rememberOpen}`;
		const saved = localStorage.getItem(key);
		if (saved !== null) details.open = saved === "1";
		details.addEventListener("toggle", () => localStorage.setItem(key, details.open ? "1" : "0"));
	}
})();
