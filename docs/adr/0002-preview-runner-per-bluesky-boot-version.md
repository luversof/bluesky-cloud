# 미리보기는 bluesky-boot 버전별 Preview Runner 가 계산한다

JVM 하나의 classpath 에는 bluesky-boot 가 한 버전만 올라가므로, 옛 버전을 쓰는 웹의 미리보기는 그 버전이 올라간 별도 프로세스가 있어야 한다. 그래서 미리보기 계산은 Config Admin 안이 아니라 버전별 Preview Runner(빈 bluesky-boot 애플리케이션)에서만 하고, Config Admin 은 호출만 한다. Runner 는 `bluesky-cloud-parent` reactor 밖의 독립 pom 으로 bluesky-cloud repo 에 둔다: `bluesky-cloud-parent` 는 `bluesky-boot-parent` 한 버전을 상속하므로 그 아래 모듈로는 다른 버전을 빌드할 수 없고, bluesky-boot repo 는 라이브러리 저장소라 실행 앱을 둘 자리가 아니다.

## Considered Options

- **Config Admin 안에서 계산**: 가장 단순하지만 Config Admin 의 bluesky-boot 버전 하나만 볼 수 있다.
- **한 JVM 에 버전별 클래스로더**: 여러 버전을 한 프로세스에서 보지만 격리 비용이 크다.
- **pod 에 임시 config 주소 + blueskyRefresh + 조회**: 처음 구상. 동시 편집 시 섞이고 pod 상태를 관리해야 한다. Runner 는 요청마다 `ApplicationContextRunner` 로 계산하고 버려 상태가 없다.
- **별도 repo**: 완전히 분리되지만 Config Admin ↔ Runner 계약을 한 커밋으로 바꿀 수 없다.

## Consequences

- bluesky-boot 버전은 `bluesky-boot-dependencies` BOM import 의 property 로 받아 `-Dbluesky-boot.version=<버전>` 으로 이미지를 만든다.
- Runner 코드가 쓰는 bluesky-boot API 가 옛 버전과 다르면 소스 하나로 컴파일되지 않는다. 그때는 그 버전만 runner 브랜치·태그를 따로 둔다.
