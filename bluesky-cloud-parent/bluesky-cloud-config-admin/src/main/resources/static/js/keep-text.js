// 글을 쓰는 폼(data-keep-text: 편집 화면 · Pod 모듈 편집)은 보내기 전에 로그인을 확인한다. 로그인이 풀린 채 보내면 서버가 글을 버리고
// 로그인 화면으로 돌리므로, 보내지 않고 화면에 머물러 글을 남긴다. 새 탭에서 로그인하고 다시 누르면 새 토큰으로 보낸다.
// 화면 스크립트가 막은 제출(defaultPrevented)은 건너뛰도록 modules.js 뒤에 둔다
document.addEventListener("DOMContentLoaded", () => {
	const form = document.querySelector("form[data-keep-text]");
	const lost = form.querySelector("[data-alert=login-lost]");
	const token = form.elements._csrf;
	let checked = false;
	let checking = false;
	form.addEventListener("submit", async (event) => {
		if (event.defaultPrevented || checked) return;
		event.preventDefault();
		if (checking) return;
		checking = true;
		lost.hidden = true;
		const button = event.submitter;
		button?.setAttribute("aria-busy", "true");
		try {
			// 목록 화면에는 토큰이 든 폼이 있다. 로그인으로 돌려보내면(opaqueredirect) ok 가 아니다
			const response = await fetch("/", { redirect: "manual", signal: AbortSignal.timeout(10000) });
			if (!response.ok) throw new Error(response.status);
			const page = new DOMParser().parseFromString(await response.text(), "text/html");
			token.value = page.querySelector("input[name=_csrf]").value;
			checked = true;
		} catch {
			lost.hidden = false;
			lost.scrollIntoView({ block: "nearest" });
		}
		checking = false;
		button?.removeAttribute("aria-busy");
		if (checked) form.requestSubmit(button);
	});
});
