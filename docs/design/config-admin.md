# Config Admin 설계 정리

2026-12-09 grilling 세션에서 합의한 내용. 용어는 [GLOSSARY.md](../../GLOSSARY.md), 되돌리기 어려운 결정은 [docs/adr/](../adr/)를 본다.

## 구성

| 구성 요소 | 이름 | 역할 |
|---|---|---|
| Config Server | `bluesky-cloud-config-server` (그대로) | 설정을 내려주기만 한다. Bundle 해석을 여기에 더한다 |
| Config Admin | `bluesky-cloud-config-admin` (신규) | 편집 UI·초안·반영·미리보기 호출·refresh 발송·인증 |
| Preview Runner | `bluesky-boot-preview-runner` (신규, 독립 pom) | bluesky-boot 버전별로 초안의 계산 결과를 돌려준다 |

Config Server 와 Config Admin 은 같은 DB(`spring_config`)를 쓴다. 새 config server 를 따로 만들지 않고 기존 서버를 확장한다(클라이언트 주소·프로토콜 유지).

## 1. 저장과 편집

- DB 가 설정 원본이다. `spring.sql.init.mode=always`(기동마다 `data.sql` 재적재)를 끈다. → [ADR-0001](../adr/0001-db-is-config-source-of-truth.md)
- 편집은 초안으로 저장한다. 반영 전에 바뀐 설정(diff)을 보여 주고 반영할지 묻는다. 반영할 때 이력을 남긴다.
- `{cipher}` 값은 암호문 그대로 저장한다. 관리 화면은 "암호문 보기"와 "복호화해서 보기"를 옵션으로 둔다. 복호화 보기를 위해 Config Server 와 같은 keystore 를 Config Admin 에도 둔다.
- 복호화는 지금처럼 Config Server 가 한다(`encrypt.keyStore` 설정 → 응답은 평문).

## 2. Bundle

- 클라이언트는 `spring.cloud.config.name=bluesky-project` 하나만 선언한다. 앱이 어떤 Bundle 을 쓰는지는 Config Server(DB)에서 관리한다.
- 한 앱은 Bundle 을 여러 개, 순서 있게 가진다. Bundle 은 다른 Bundle 을 포함하지 못한다.
- Bundle 도 profile 별 값을 가질 수 있다. 우선순위는 Spring 규칙(profile 붙은 값 먼저)을 따른다. 위가 이긴다.

| 순위 | 출처 |
|---|---|
| 1 | 앱 + profile |
| 2 | Bundle + profile (뒤에 적은 Bundle 이 이김) |
| 3 | Common Configuration(`application`) + profile |
| 4 | 앱 |
| 5 | Bundle (뒤에 적은 Bundle 이 이김) |
| 6 | Common Configuration(`application`) |

- 구현: 기존 `JdbcEnvironmentRepository` 를 감싸는 `EnvironmentRepository`.
- 클라이언트 쪽 우선순위(Config Server 값이 앱 로컬 설정보다 우선)는 바꾸지 않는다.

## 3. Refresh

- Refresh 와 Bluesky Refresh 를 따로 둔다. bluesky-boot 모듈 설정만 바뀌었으면 Bluesky Refresh 를 쓰라고 화면에서 안내한다.
- Config Admin 이 `DiscoveryClient` 로 인스턴스 목록을 받아 `/actuator/refresh` 또는 `/actuator/blueskyRefresh` 를 직접 POST 한다. 대상은 앱 전체 또는 인스턴스 하나. 인스턴스별 결과를 보여 준다. → [ADR-0003](../adr/0003-refresh-via-discovery-client-not-bus.md)
- 지금은 Eureka 구현체. brick 쪽은 그쪽 config server 에서 Kubernetes 구현체 등으로 따로 푼다(이번 범위 밖).
- 선행 작업(bluesky-boot): `BlueskyPropertiesRefresher` 가 바뀐 키를 늘 빈 Set 으로 돌려준다. 실제 바뀐 키를 돌려주도록 고친다.

## 4. 미리보기

- 계산은 Preview Runner 에서만 한다. Config Admin 은 호출만 한다. → [ADR-0002](../adr/0002-preview-runner-per-bluesky-boot-version.md)
- Runner 는 빈 bluesky-boot 애플리케이션이다. `POST /preview` 로 초안을 받아 그 요청 안에서 `ApplicationContextRunner` 로 계산하고 버린다(상태 없음, 임시 config 주소·refresh 불필요).
- 결과는 그 앱이 받을 Environment 전체를 보여 주고, bluesky-boot properties(core/module/group)만 골라 보는 필터를 둔다.
- 버전별로 Deployment 하나. helm values 의 버전 목록에 더하면 뜨고 빼면 ArgoCD prune 으로 내려간다.
- 배포 이름은 `bluesky-boot-preview-<버전 점을 하이픈으로>`(예 `bluesky-boot-preview-4-2-0`, k8s Service 이름엔 점을 못 쓴다).
- Runner 는 서비스 이름 `bluesky-boot-preview` 로 discovery 에 등록하고 metadata `bluesky-boot-version` 에 원래 버전을 싣는다. Config Admin 은 이 목록을 보여 주고 사용자가 고른다(기본값 최신).
- 처음엔 최신 버전 runner 하나로 시작한다.

## 5. 인증

- Config Admin 에만 붙인다. Config Admin 전용 GitHub OAuth App 을 등록하고 허용 사용자 목록으로 막는다.

## 범위 밖 / 따로 할 일

- **Config Server 평문 노출**: `http://localhost:30101/bluesky-project/k8sdev` 가 인증 없이 OAuth client-secret·DB 비밀번호를 평문으로 내려준다(2026-12-09 확인). 별도 과제.
- bluesky-boot `blueskyRefresh` 응답 수정(3절).
- `bluesky-boot-dependencies` BOM 이 Spring Boot 의존성까지 관리하는지 미확인(runner 빌드 전 확인).
