@import gg.jte.Content
@import org.springframework.security.core.context.SecurityContextHolder
@import org.springframework.security.oauth2.core.user.OAuth2User
@import org.springframework.security.web.csrf.CsrfToken
@import org.springframework.web.context.request.RequestContextHolder
@import org.springframework.web.context.request.ServletRequestAttributes
@param String title
@param Content content
!{var authentication = SecurityContextHolder.getContext().getAuthentication();}
!{var login = authentication != null && authentication.getPrincipal() instanceof OAuth2User user ? user.<String>getAttribute("login") : null;}
!{var request = RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes ? attributes.getRequest() : null;}
!{var csrf = request == null ? null : (CsrfToken) request.getAttribute(CsrfToken.class.getName());}
!{var uri = request == null ? "" : request.getRequestURI();}
!{var section = uri.startsWith("/refresh") ? "pod" : uri.startsWith("/services") ? "services" : uri.startsWith("/modules") ? "modules" : uri.equals("/guide") ? "guide" : "properties";}
<%-- guide 는 왼쪽 메뉴 어느 것도 누르지 않은 상태로 둔다 --%>
<!DOCTYPE html>
<html lang="ko">
<head>
	<meta charset="utf-8">
	<meta name="viewport" content="width=device-width, initial-scale=1">
	<title>${title} · Config Admin</title>
	<script src="/js/theme.js"></script>
	<script src="/js/ui.js" defer></script>
	<link rel="stylesheet" href="/css/main.css">
	<link rel="icon" href="data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 32 32'%3E%3Crect width='32' height='32' rx='7' fill='%237c3aed'/%3E%3Ctext x='16' y='23' font-family='Arial,sans-serif' font-size='20' font-weight='700' text-anchor='middle' fill='white'%3EC%3C/text%3E%3C/svg%3E">
</head>
<%-- data-msg-*: js/ui.js(combobox) 가 쓰는 글자(dynamiccrud2 layout 과 같은 자리) --%>
<body class="min-h-screen flex flex-col" data-msg-pick="목록에서 고르세요." data-msg-no-candidates="후보가 없습니다">
	<header class="border-b border-base-300 bg-base-100">
		<nav class="px-4 md:px-6 min-h-14 py-2 flex flex-wrap items-center gap-x-4 gap-y-1 whitespace-nowrap" aria-label="주 메뉴">
			<a href="/" class="font-semibold">Config Admin</a>
			<span class="ml-auto flex items-center gap-2 text-sm">
				@if(login != null)
					<%-- dynamiccrud2 처럼 가이드는 헤더 오른쪽 위 --%>
					<a href="/guide" class="app-nav-link" aria-current="${section.equals("guide") ? "page" : null}">가이드</a>
					<span class="h-5 border-l border-base-300" aria-hidden="true"></span>
				@endif
				@template._components.themeToggle()
				@if(login != null)
					<span class="h-5 border-l border-base-300" aria-hidden="true"></span>
					<span class="hidden sm:inline">${login}</span>
					@if(csrf != null)
						<form action="/logout" method="post">
							<input type="hidden" name="${csrf.getParameterName()}" value="${csrf.getToken()}">
							<button class="btn btn-sm btn-ghost">@template._components.btnIcon(name = "logout")로그아웃</button>
						</form>
					@endif
				@endif
			</span>
		</nav>
	</header>
	<div class="grow w-full px-4 md:px-6 py-6 flex flex-col md:flex-row gap-6">
		@if(login != null)
			<aside class="md:w-44 shrink-0 text-sm" aria-label="메뉴">
				<nav class="grid gap-0.5 md:sticky md:top-4">
					<%-- 설정 반영: 단계 표시(ui/flow)와 같은 번호로 1 Config Properties 변경(그 아래 들여 쓴 Pod 모듈 편집도 같은 단계) → 2 Pod refresh. 운영 현황은 보기만 하는 메뉴라 따로 묶는다 --%>
					<p class="side-group" id="side-group-publish">설정 반영</p>
					<div class="grid gap-0.5" role="group" aria-labelledby="side-group-publish">
						<a class="side-link" href="/" aria-current="${section.equals("properties") ? "page" : null}"><b class="side-step" aria-label="1단계">1</b>Config Properties</a>
						<a class="side-link side-sub" title="Config Properties 변경의 다른 입구: 떠 있는 Pod 의 bluesky-boot 모듈 설정만 그 Pod 가 쓰는 값을 기준으로 고쳐 Config Properties 초안에 담습니다" href="/modules" aria-current="${section.equals("modules") ? "page" : null}"><svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/></svg>Pod 모듈 편집</a>
						<a class="side-link" href="/refresh" aria-current="${section.equals("pod") ? "page" : null}"><b class="side-step" aria-label="2단계">2</b>Pod refresh</a>
					</div>
					<p class="side-group" id="side-group-status">운영 현황</p>
					<div class="grid gap-0.5" role="group" aria-labelledby="side-group-status">
						<a class="side-link" href="/services" aria-current="${section.equals("services") ? "page" : null}"><svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 12h4l3-8 4 16 3-8h4"/></svg>서비스 현황</a>
					</div>
				</nav>
			</aside>
		@endif
		<main class="grow min-w-0">${content}</main>
	</div>
</body>
</html>
