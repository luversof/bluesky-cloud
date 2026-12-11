package io.github.luversof.boot.preview;

import java.util.Set;

import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.WriteOperation;
import org.springframework.cloud.context.refresh.ContextRefresher;
import org.springframework.stereotype.Component;

/**
 * Config Admin 의 Pod 화면이 부르는 blueskyRefresh. 이 앱은 bluesky-boot 자동 설정을 쓰지 않아({@link Application})
 * bluesky-boot 의 것은 켤 수 없다. 다시 만들 bluesky 설정이 없으니 설정만 다시 읽고 바뀐 키를 돌려준다.
 */
@Component
@Endpoint(id = "blueskyRefresh")
class BlueskyRefreshEndpoint {

  private final ContextRefresher contextRefresher;

  BlueskyRefreshEndpoint(ContextRefresher contextRefresher) {
    this.contextRefresher = contextRefresher;
  }

  @WriteOperation
  Set<String> refresh() {
    return contextRefresher.refreshEnvironment();
  }
}
