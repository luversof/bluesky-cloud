package io.github.luversof.cloud.config.admin;

import java.io.IOException;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.UUID;

import org.springframework.http.HttpRequest;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Pod 화면이 Config Admin 자신의 {@code /actuator} 를 읽을 때 붙이는 표시. 이 앱만 로그인이 있어, 자기 요청도 로그인 화면으로 돌려보내졌다.
 * 값은 뜰 때마다 새로 만들고 이 기기의 주소로만 보내므로 밖에서는 모른다.
 */
final class SelfCall {

  static final String HEADER = "X-Config-Admin-Self";

  // shortcut: replica 가 하나일 때만 맞는다, 늘리면 다른 replica 의 설정은 읽지 못한다
  static final String KEY = UUID.randomUUID().toString();

  private SelfCall() {}

  /** 이 기기(pod)의 주소로 가는 요청이면 표시를 붙인다. */
  static void mark(HttpRequest request) {
    try {
      if (NetworkInterface.getByInetAddress(InetAddress.getByName(request.getURI().getHost()))
          != null) {
        request.getHeaders().set(HEADER, KEY);
      }
    } catch (IOException _) {
      // 주소를 모르면 남의 주소다
    }
  }

  static boolean matches(HttpServletRequest request) {
    var path = request.getRequestURI();
    return KEY.equals(request.getHeader(HEADER))
        && (path.equals("/actuator") || path.startsWith("/actuator/"));
  }
}
