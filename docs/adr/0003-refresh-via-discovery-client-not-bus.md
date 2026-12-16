# refresh 는 Spring Cloud Bus 가 아니라 DiscoveryClient 로 직접 보낸다

RabbitMQ 가 이미 떠 있지만 Bus 를 쓰지 않는다. Config Admin 이 `DiscoveryClient` 로 인스턴스 목록을 받아 `/actuator/refresh` 또는 `/actuator/blueskyRefresh` 를 직접 POST 한다. Bus 의 기본 refresh 이벤트는 표준 `ContextRefresher` 만 부르므로 Bluesky Refresh 를 보내려면 bluesky-boot 에 커스텀 `RemoteApplicationEvent` 가 필요하고, 모든 앱이 AMQP 의존성·연결을 갖게 되며, 인스턴스별 결과를 화면에 보이려면 ack 이벤트를 따로 모아야 한다. 직접 호출은 이미 있는 것만으로 되고 결과를 바로 돌려준다.

## Considered Options

- **Kubernetes API 로 pod 목록 조회**: 처음엔 `DiscoveryClient` 의 Kubernetes 구현체로 갈아 끼우면 같은 코드로 된다며 고르지 않았다. 2026-12-14 이 길로 바꿨다(아래).

## Consequences

- Config Admin 이 모든 앱 인스턴스에 네트워크로 닿아야 한다. 다른 클러스터·망으로 나뉘거나 인스턴스가 아주 많아지면 Bus 를 다시 검토한다.

## 2026-12-14 Eureka 대신 k8s API

인스턴스는 Eureka(`DiscoveryClient`)가 아니라 fabric8 `kubernetes-client` 로 k8s API 의 Pod 를 직접 읽어 찾는다(`PodLookup`). 서비스는 라벨 `app`, 주소는 pod IP 와 이름이 `http` 인 containerPort, 상태는 Pod Ready. spring-cloud-kubernetes 의 `DiscoveryClient` 구현체는 쓰지 않는다: 그것도 kubernetes-client 위에 얹힌 것이고, pod 이름 · 노드처럼 `ServiceInstance` 에 없는 값은 어차피 kubernetes-client 로 따로 읽어야 한다. k8s 밖에서 띄워 Eureka 에 등록하던 앱은 목록에 나오지 않는다.

refresh 로 바뀌지 않는 설정(앱이 뜰 때 한 번만 읽는 값)은 Pod 화면의 앱 재시작으로 반영한다. Config Admin 이 Deployment 의 Pod 템플릿에 `kubectl.kubernetes.io/restartedAt` 을 patch 한다(`kubectl rollout restart` 와 같다). Pod 를 지우지 않는 까닭은 앱이 모두 replica 1개라 지우면 새 Pod 가 뜰 때까지 끊기기 때문이다. 권한(deployments get · patch)은 Config Admin 의 namespace 에만 준다.
