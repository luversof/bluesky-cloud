package io.github.luversof.cloud.config.admin;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** JTE 는 request attribute 를 못 보므로 POST 폼에 넣을 CSRF 토큰을 model 로 넘긴다. */
@ControllerAdvice
public class CsrfModelAdvice {

  @ModelAttribute("csrf")
  public CsrfToken csrf(CsrfToken token) {
    return token;
  }
}
