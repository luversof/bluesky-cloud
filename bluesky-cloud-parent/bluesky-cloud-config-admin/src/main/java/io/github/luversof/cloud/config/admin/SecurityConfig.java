package io.github.luversof.cloud.config.admin;

import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.SecurityFilterChain;

/**
 * GitHub 로그인 + 허용 목록. 로그인했어도 {@code config-admin.allowed-github-logins} 에 없는 계정은 403.
 *
 * <p>설정을 바꾸고 복호화까지 하는 화면이라 정적 파일 · health · 지표(prometheus) 말고는 전부 막는다(다른 actuator 포함).
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

  /** Pod 화면이 자기 자신의 actuator 를 부르는 요청은 로그인 없이 통과시킨다. */
  @Bean
  @Order(1)
  SecurityFilterChain selfCallFilterChain(HttpSecurity http) throws Exception {
    return http.securityMatcher(SelfCall::matches)
        .authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
        .csrf(csrf -> csrf.disable())
        .build();
  }

  @Bean
  SecurityFilterChain securityFilterChain(
      HttpSecurity http, @Value("${config-admin.allowed-github-logins}") List<String> allowed)
      throws Exception {
    var allowedLogins = Set.copyOf(allowed);
    http.authorizeHttpRequests(requests ->
            requests
                .requestMatchers("/css/**", "/js/**", "/actuator/health/**", "/actuator/prometheus")
                .permitAll()
                .anyRequest()
                .access((authentication, context) ->
                    new AuthorizationDecision(isAllowed(authentication.get(), allowedLogins))))
        .oauth2Login(Customizer.withDefaults());
    return http.build();
  }

  /** 반영 이력에 남기는 이름: GitHub login. */
  static String loginOf(OAuth2User user) {
    return user.getAttribute("login");
  }

  private static boolean isAllowed(Authentication authentication, Set<String> allowedLogins) {
    return authentication != null
        && authentication.getPrincipal() instanceof OAuth2User user
        && allowedLogins.contains(loginOf(user));
  }
}
