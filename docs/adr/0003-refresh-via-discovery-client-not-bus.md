# refresh 는 Spring Cloud Bus 가 아니라 DiscoveryClient 로 직접 보낸다

RabbitMQ 가 이미 떠 있지만 Bus 를 쓰지 않는다. Config Admin 이 `DiscoveryClient` 로 인스턴스 목록을 받아 `/actuator/refresh` 또는 `/actuator/blueskyRefresh` 를 직접 POST 한다. Bus 의 기본 refresh 이벤트는 표준 `ContextRefresher` 만 부르므로 Bluesky Refresh 를 보내려면 bluesky-boot 에 커스텀 `RemoteApplicationEvent` 가 필요하고, 모든 앱이 AMQP 의존성·연결을 갖게 되며, 인스턴스별 결과를 화면에 보이려면 ack 이벤트를 따로 모아야 한다. 직접 호출은 이미 있는 것만으로 되고 결과를 바로 돌려준다.

## Considered Options

- **Kubernetes API 로 pod 목록 조회**: `DiscoveryClient` 의 Kubernetes 구현체로 갈아 끼우면 같은 코드로 된다. 그래서 따로 고르지 않는다(brick 쪽 config server 가 이 길을 갈 수 있다).

## Consequences

- Config Admin 이 모든 앱 인스턴스에 네트워크로 닿아야 한다. 다른 클러스터·망으로 나뉘거나 인스턴스가 아주 많아지면 Bus 를 다시 검토한다.
