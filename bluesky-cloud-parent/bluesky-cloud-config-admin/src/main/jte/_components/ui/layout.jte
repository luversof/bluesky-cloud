@import gg.jte.Content
@import io.github.luversof.cloud.config.admin.ConfigDirectory
@import org.springframework.security.core.context.SecurityContextHolder
@import org.springframework.security.oauth2.core.user.OAuth2User
@import org.springframework.security.web.csrf.CsrfToken
@import org.springframework.web.context.request.RequestContextHolder
@import org.springframework.web.context.request.ServletRequestAttributes
@import org.springframework.web.servlet.support.RequestContextUtils
@param String title
@param Content content
!{var authentication = SecurityContextHolder.getContext().getAuthentication();}
!{var login = authentication != null && authentication.getPrincipal() instanceof OAuth2User user ? user.<String>getAttribute("login") : null;}
!{var request = RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes ? attributes.getRequest() : null;}
!{var csrf = request == null ? null : (CsrfToken) request.getAttribute(CsrfToken.class.getName());}
<%-- 왼쪽 메뉴는 화면마다 넘기지 않고 여기서 읽는다(로그인한 화면만) --%>
!{var directory = login == null || request == null ? null : RequestContextUtils.findWebApplicationContext(request).getBean(ConfigDirectory.class).load();}
!{var current = request == null ? null : request.getParameter("application");}
!{var bundleSection = request != null && (request.getRequestURI().equals("/bundle-list") || (directory != null && current != null && directory.isBundle(current)));}
<!DOCTYPE html>
<html lang="ko">
<head>
	<meta charset="utf-8">
	<meta name="viewport" content="width=device-width, initial-scale=1">
	<title>${title} · Config Admin</title>
	<script src="/js/theme.js"></script>
	<link rel="stylesheet" href="/css/main.css">
	<link rel="icon" href="data:,">
</head>
<body class="min-h-screen flex flex-col">
	<header class="border-b border-base-300 bg-base-100">
		<nav class="px-4 md:px-6 min-h-14 py-2 flex flex-wrap items-center gap-x-4 gap-y-1 whitespace-nowrap" aria-label="주 메뉴">
			<a href="/" class="font-semibold">Config Admin</a>
			@if(directory != null)
				<span class="flex items-center gap-1 text-sm">
					<a href="/bundle-list" class="top-nav-link" aria-current="${bundleSection ? "page" : null}">Bundle</a>
					<a href="/" class="top-nav-link" aria-current="${bundleSection ? null : "page"}">Application</a>
				</span>
			@endif
			<span class="ml-auto flex items-center gap-2 text-sm">
				<button type="button" class="btn btn-sm btn-ghost" data-theme-toggle aria-label="테마 전환" title="테마 전환">
					<span class="theme-icon-light" aria-hidden="true">☾</span><span class="theme-icon-dark" aria-hidden="true">☀</span>
				</button>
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
		@if(directory != null)
			<aside class="md:w-56 shrink-0 text-sm" aria-label="설정 이름">
				<nav class="grid gap-4 md:sticky md:top-4">
					<div>
						<h2 class="hint mb-1">공통 설정</h2>
						@template._components.ui.sideLink(name = directory.common().name(), current = current)
					</div>
					<%-- 받는 순서(아래가 이김)대로: 공통 설정 → Bundle → Application --%>
					<div>
						<h2 class="hint mb-1">Bundle</h2>
						<ul class="grid gap-0.5">
							@for(var entry : directory.bundles())
								<li>@template._components.ui.sideLink(name = entry.name(), current = current)</li>
							@endfor
							@if(directory.bundles().isEmpty())<li class="hint">없음</li>@endif
						</ul>
					</div>
					<div>
						<h2 class="hint mb-1">Application</h2>
						<ul class="grid gap-0.5">
							@for(var entry : directory.applications())
								<li>@template._components.ui.sideLink(name = entry.name(), current = current)</li>
							@endfor
						</ul>
					</div>
				</nav>
			</aside>
		@endif
		<main class="grow min-w-0">${content}</main>
	</div>
</body>
</html>
