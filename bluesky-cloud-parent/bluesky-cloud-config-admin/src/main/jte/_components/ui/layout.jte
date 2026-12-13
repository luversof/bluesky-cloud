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
	<link rel="icon" href="data:,">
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
							<button class="btn btn-sm btn-ghost">로그아웃</button>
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
					<%-- 설정 반영: 고치고(Config Properties · Pod Properties) 앱에 알리는(Pod refresh) 차례대로. 운영 현황은 보기만 하는 메뉴라 따로 묶는다 --%>
					<p class="side-group" id="side-group-publish">설정 반영</p>
					<div class="grid gap-0.5" role="group" aria-labelledby="side-group-publish">
						<a class="side-link" href="/" aria-current="${section.equals("properties") ? "page" : null}"><svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 6h16"/><path d="M4 12h16"/><path d="M4 18h10"/></svg>Config Properties</a>
						<a class="side-link" href="/modules" aria-current="${section.equals("modules") ? "page" : null}"><svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/></svg>Pod Properties</a>
						<a class="side-link" href="/refresh" aria-current="${section.equals("pod") ? "page" : null}"><svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3" y="4" width="18" height="7" rx="1.5"/><rect x="3" y="13" width="18" height="7" rx="1.5"/><path d="M7 7.5h.01"/><path d="M7 16.5h.01"/></svg>Pod refresh</a>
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
