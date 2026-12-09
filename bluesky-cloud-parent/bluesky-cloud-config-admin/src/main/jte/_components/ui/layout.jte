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
!{var csrf = RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes ? (CsrfToken) attributes.getRequest().getAttribute(CsrfToken.class.getName()) : null;}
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
		<nav class="mx-auto w-full max-w-7xl px-4 md:px-6 min-h-14 py-2 flex flex-wrap items-center gap-x-4 gap-y-1 whitespace-nowrap">
			<a href="/" class="font-semibold">Config Admin</a>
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
	<main class="grow mx-auto w-full max-w-7xl px-4 md:px-6 py-6">${content}</main>
</body>
</html>
