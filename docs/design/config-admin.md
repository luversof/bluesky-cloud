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
- 테이블: 운영 값 `config_property`(Config Server 가 읽는다), 초안 `config_property_draft`, 반영 이력 `config_property_history`. 이름은 소문자 snake_case, 키 · 값 컬럼은 `property_key` · `property_value`(H2 예약어 `KEY` · `VALUE` 를 피한다).
  - 2026-12-09 옛 `"PROPERTIES"`(대문자 · 따옴표)에서 이름을 바꿨다. 아직 옛 SQL 로 도는 Config Server 를 위해 같은 이름의 view `"PROPERTIES"` 를 남겨 두었다 - 새 Config Server 가 k8s 에 배포되면 `DROP VIEW "PROPERTIES";` 로 지운다.
- 편집은 초안으로 저장한다. 반영 전에 바뀐 설정(diff)을 보여 주고 반영할지 묻는다. 반영할 때 이력을 남긴다.
- 편집 화면은 대상의 전체 설정을 `key=value` 한 줄씩 textarea 하나로 고친다. 줄을 지우면 삭제다. 제출하면 운영 값과 다른 키만 초안에 남기고 바뀐 점 화면으로 간다. 화면을 연 뒤 운영 값 · 초안이 바뀌었으면 고치지 않은 줄까지 되돌리게 되므로 거절한다(열 때 준 글의 지문 `opened` 로 견준다, Pod 모듈 편집도 같다). `{cipher}` · 역슬래시는 그대로 둔다(properties 이스케이프를 쓰지 않는다).
- 편집 화면 구성(2026-12-10):
  - 제목 `[application ▾] / [profile ▾] / [label ▾]` 이 곧 대상 고르기다. application 셀렉트는 공통 설정 · Bundle · Application 으로 묶는다. 셋 다 맨 아래 "+ 새 …" 를 고르면 이름 입력 대화상자(영문 · 숫자 · `._-`, 이미 있는 이름은 알린다)로 받아 연다(키를 저장하기 전엔 DB 에 없다). profile · label 옵션에는 그 대상의 키 수 · 초안 수를 붙인다.
  - 그 아래 위가 우선인 순서로(2026-12-14, 가이드 우선순위 표 · Pod refresh 설정 조회와 같게) 편집 대상 카드를 맨 위에, 그 밑에 대상 밑에 깔리는 출처(`PreviewService.layers` 를 거꾸로)를 접고 펼치는 읽기 전용 목록으로 보인다. 위 출처나 편집 중인 글이 덮은 줄은 지우고 "가려짐 ← 출처" 를 단다. textarea 에서 아래 값을 덮는 줄은 색과 출처를 단다.
  - 맨 아래 최종 값 표(키 · 값 · 출처 · 덮어쓴 값)는 출처(운영 값)와 편집 중인 글로 브라우저에서 계산한다. 그 application 이름 하나로 물었을 때의 값이고, 앱이 여러 이름을 함께 물어 받는 값은 Pod refresh 설정 조회가 보인다. 찾기, 긴 값 접기.
  - 읽기 전용 출처 카드는 점선 · 엷은 바탕에 "읽기 전용" 과 오른쪽 "편집하러 가기" 단추(2026-12-14 이름 링크는 뺐다 - 누르다 편집 위치를 잃었다), 편집 대상 카드는 왼쪽 primary 선에 "편집 중". 둘 다 앞 화살표로 접고 편다. textarea 는 "알파벳순 정렬"(주석 줄은 아래 키와 함께 움직이고, Ctrl+Z 로 되돌린다).
  - 왼쪽 메뉴는 Properties · Pod(2026-12-10 Bundle 메뉴는 Properties 목록에 합쳤다). 가이드는 dynamiccrud2 처럼 헤더 오른쪽 위 링크.
  - 설명은 dynamiccrud2 와 같은 두 가지로 둔다: 항목 옆 물음표 도움말(`_components/help`, 올리거나 초점을 주면 뜬다)과 화면 위 접는 안내 상자(`_components/guide`, 처음엔 접힘, 접고 편 상태는 브라우저에 기억).
  - 화면 부품은 dynamiccrud2 `jte/_components` 를 그대로 가져와 쓴다: card · help · guide · alert · btnIcon · emptyState · breadcrumb(`Crumb`) · combobox · multiPick · pickChip · pickOption · themeToggle. 동작은 dynamiccrud2 `js/ui.js` 의 같은 몫(확인 · 처리 중 · 도움말 · 접힘 기억 · combobox · 추가형 목록 · 테마), 모양은 dynamiccrud2 `main.css` 의 같은 몫. 메시지 키만 한국어 글자로 바꿨다. 이 앱에만 있는 것(layout · pageHeader · csrf · targetFields · value · nameDialog · profileLinks · changeBadge)은 `_components/ui`. Pod 인스턴스 고르기는 multiPick(서비스 전체 한 번에 고르기는 뺐다). 전체 설명(받는 길 · 우선순위 표 · 이름 종류 · 고치는 순서 · refresh 종류 · 비밀값 · 편집 화면 읽는 법)은 가이드(`/guide`).
  - Properties(`/`)는 아무것도 고르지 않은 목록 화면이다: 구분 셀렉트 · 이름 찾기로 거르고, 이름마다 profile · 키 · 초안 수 · 포함한 Bundle(앱) 또는 쓰는 앱(Bundle), 지울 수 있는 Bundle 은 "지우기". 우상단 "+ Application"(이름을 받아 편집 화면을 연다) · "+ Bundle"(정의를 만들고 그 편집 화면으로 간다). 우상단 "반영 이력"(`/history/all`)은 모든 대상의 반영 이력(최근 100건)을 따로 된 화면으로 보인다. Pod 모듈 편집의 우상단 "반영 이력"(`/modules/history`)은 `bluesky-boot.` 로 시작하는 키의 반영 이력만 같은 꼴로 보인다(어느 화면에서 반영했든).
  - Pod(`/refresh`, 대상 없이)는 k8s 앱 Pod(라벨 `app` · `http` 포트, kubernetes-client 로 읽음)를 서비스 이름 · 주소 자동완성(datalist)으로 찾아 칩으로 여러 개 고르고(서비스 전체 한 번에도) refresh · blueskyRefresh 를 보낸다. 기본은 blueskyRefresh. 보낸 뒤에도 고른 칩은 남는다. 반영 뒤에는 같은 화면을 대상을 달고(`/refresh?application=…`) 연다.
  - actuator 주소는 앱 주소 + `/actuator`(management port 를 따로 쓰는 앱이 없다).
- `{cipher}` 값은 암호문 그대로 저장한다. 관리 화면은 "암호문 보기"와 "복호화해서 보기"를 옵션으로 둔다. 복호화 보기를 위해 Config Server 와 같은 keystore 를 Config Admin 에도 둔다.
- 편집 화면의 "복호화해서 보기" 는 초안까지 반영한 `{cipher}` 값을 풀어 textarea 아래 읽기 전용 표로 보인다. textarea 와 저장 값은 늘 암호문이다. 푸는 데는 spring-cloud-context 가 `encrypt.*` 설정으로 올려 두는 `textEncryptor` 빈을 쓴다.
- `{cipher}` 값은 지금처럼 Config Server 가 푼다(`encrypt.keyStore` 설정 → 응답은 평문).
- 새 방향(2026-12-10): 비밀값은 bluesky-boot-crypto 형식(`{text}…`)으로 저장한다. Config Server 는 `{cipher}` 만 풀므로 이 값은 그대로 내려가고, 앱의 bluesky-boot-crypto(`DecryptEnvironmentPostProcessor`)가 푼다. 이미 connection-info 계정이 이 형식이다.
  - Config Admin 의 "복호화해서 보기" 는 두 형식을 모두 풀고, 편집 화면 "값 암호화" 가 평문을 `{text}` 값으로 만든다(평문은 저장하지 않는다).
  - 키는 환경변수 `BLUESKY_BOOT_CRYPTO_CONFIG`(JVM 속성 `bluesky-boot.crypto.config`)가 가리키는 설정에 둔다. Environment 보다 먼저 읽으므로 config server 로 줄 수 없다. 코드에 기본 키가 없어, 주지 않으면 암호화도 복호화도 실패한다.

## 2. Bundle

- 클라이언트는 `spring.cloud.config.name=bluesky-project,${spring.application.name}` 을 선언한다(자기 이름의 전용 대상은 "Pod 모듈 편집" 참고). 앱이 어떤 Bundle 을 쓰는지는 Config Server(DB)에서 관리한다.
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

- 구현: 기존 `JdbcEnvironmentRepository` 를 감싸는 `EnvironmentRepository`(`BundleEnvironmentRepository`). 앱 이름 앞에 Bundle 을 순서대로 끼워(`a,b,bluesky-project`) 넘기면 JDBC 저장소가 위 표 순서로 펼친다.
- 테이블 `config_bundle(application, bundle, position)`. Bundle 의 값은 application 이 Bundle 이름인 `config_property` 행이라 편집·초안·반영은 앱과 똑같다. Bundle 포함 관계는 profile · label 과 상관없이 앱 단위다.
- Bundle 은 Config Admin 의 Properties 목록 "+ Bundle" 로 이름부터 정의한다(`config_bundle_definition`, Config Admin 테이블 - config server 는 읽지 않는다). 아직 아무 앱도 포함하지 않은 Bundle 도 남고, 이름 목록이 Application 과 Bundle 로 나뉜다.
- 앱에 넣는 것은 그 앱 편집 화면의 Bundle 태그(‹ › 순서, × 빼기, "+ Bundle 추가")에서 한다(앱 단위). 저장하면 곧바로 쓰인다(초안 없음) - 편집 화면으로 돌아와 refresh 보내기를 안내한다. 바꿀 때마다 전 · 후 · 바꾼 사람을 `config_bundle_history` 에 남기고 편집 화면에서 "전으로 되돌리기" 를 둔다.
- Bundle 정의는 쓰는 앱이 없고 값(운영 · 초안)이 없을 때만 지운다. 값까지 함께 지우는 되돌릴 수 없는 삭제는 하지 않는다 - 값은 편집 화면에서 비우고 반영하면 이력이 남는다. 정의하지 않은 이름 · 자기 자신 · `application` · 중복 · Bundle 에 Bundle 넣기는 거절하고, Bundle 을 가진 앱 이름 · 이미 값(초안 포함)이 있는 이름은 Bundle 로 정의하지 못한다.
- 클라이언트 쪽 우선순위(Config Server 값이 앱 로컬 설정보다 우선)는 바꾸지 않는다.

## 3. Refresh

- Refresh 와 Bluesky Refresh 를 따로 둔다. bluesky-boot 모듈 설정만 바뀌었으면 Bluesky Refresh 를 쓰라고 화면에서 안내한다.
- Config Admin 이 k8s API 로 앱 Pod 목록을 받아 `/actuator/refresh` 또는 `/actuator/blueskyRefresh` 를 직접 POST 한다. 대상은 앱 전체 또는 인스턴스 하나. 인스턴스별 결과를 보여 준다. → [ADR-0003](../adr/0003-refresh-via-discovery-client-not-bus.md)
- 반영하면 refresh 화면으로 간다. 떠 있는 앱 Pod 전체를 보여 주고 처음엔 전부 골라 둔다(앱마다 어느 config name 을 받는지 Pod 목록으로는 알 수 없다 - 지금은 bluesky 앱이 모두 `bluesky-project` · `application` 을 받는다). 보낼 주소는 폼이 아니라 k8s 에서 다시 찾는다.
- 인스턴스 주소는 pod IP 라 클러스터 안에서만 닿는다. 로컬(localdev)에서 띄운 Config Admin 은 목록은 보이지만 보내면 실패한다 - 실제 발송은 k8s 에 배포된 Config Admin 에서.
- 2026-12-14 Eureka 를 뺐다: 인스턴스는 fabric8 kubernetes-client 로 Pod 를 직접 읽어 찾는다(ADR-0003). k8s 안에서는 pod 의 ServiceAccount, 로컬에서는 kubeconfig 로 붙는다.
- `blueskyRefresh` 는 바뀐 키를 돌려준다(bluesky-boot `27ed217`). refresh 화면이 인스턴스마다 바뀐 키를 보인다.
- 인스턴스를 고르거나 빼면 잠깐 뒤(잇달아 고르는 동안은 한 번만) 고른 인스턴스로 "설정 조회" 를 저절로 하고, 화면은 설정 조회 칸만 바꾼다. "설정 다시 조회" 단추는 같은 인스턴스를 다시 읽을 때 쓴다. "refresh 요청" 단추는 고른 인스턴스로 설정 조회를 한 뒤에만 켜진다. 설정 조회가 바뀔 값(config server 가 지금 주는 값과 앱이 받아 둔 값의 차이)을 보여 주므로, 그것을 보고 요청한다. 요청은 설정 조회 결과에서 "refresh 요청에 넣기" 를 체크한 인스턴스에만 간다. 바뀔 값이 있거나 확인하지 못한 곳은 처음부터 체크되고, 바뀔 값이 0개인 곳은 풀려 있다(체크하면 그래도 보낼 수 있다: refresh 는 바뀐 키가 없어도 `@RefreshScope` 빈을 다시 만든다).
- 요청 결과는 인스턴스마다 한 줄씩 `config_refresh_history` 에 남고 `/refresh/history`(refresh 이력)에서 본다.
- refresh 요청 바로 전 · 뒤에 앱의 `/actuator/env`(bootstrap 이 `show-values: always` 로 연다)를 읽어, 돌려받은 키마다 앱에서 이긴 값의 전 → 후를 보인다. password · secret · token · credential 키는 값을 가리고 바뀜 여부만. env 를 못 읽어도 refresh 는 보낸다. 결과에는 앱이 돌려준 키와 env 를 견줘 값이 달라진 키를 전 → 후로 보이고 달라진 줄을 칠한다. 지금 값 전체는 Pod 의 "설정 조회"(refresh 없이 `/actuator/env` 만 읽음)로 키 · 값 · 출처를 보고 거른다. 설정 조회는 refresh 하면 바뀔 값도 미리 보인다: 앱 env 의 `configserver:` 출처 값과, 앱 설정(`spring.cloud.config.uri` · name · profile · label, 없으면 `spring.application.name` · 켠 profile)으로 만든 config server 주소가 지금 주는 값을 견준다. 앞선 출처(환경 변수 · 실행 인자 등)가 이기는 키는 refresh 해도 앱 값이 그대로라고 적는다. 보내면 보낸 결과(전 → 후)와 함께 다시 읽은 설정 조회를 보여, refresh 하고도 남은 차이를 바로 본다. 칩을 고르면 그 인스턴스만 `GET /actuator`(_links)로 열린 엔드포인트를 묻고, 고른 곳 모두가 열지 않은 refresh 종류는 끄며 하나도 없으면 보내기를 막는다. 확인하지 못한 곳은 막지 않고 칩만 표시한다.

## 4. 미리보기

- 계산은 Preview Runner 에서만 한다. Config Admin 은 호출만 한다. → [ADR-0002](../adr/0002-preview-runner-per-bluesky-boot-version.md)
- Runner 는 빈 bluesky-boot 애플리케이션이다. `POST /preview` 로 초안을 받아 그 요청 안에서 `ApplicationContextRunner` 로 계산하고 버린다(상태 없음, 임시 config 주소·refresh 불필요).
- 결과는 그 앱이 받을 Environment 전체를 보여 주고, bluesky-boot properties(core/module/group)만 골라 보는 필터를 둔다.
- 버전별로 Deployment 하나. helm values 의 버전 목록에 더하면 뜨고 빼면 ArgoCD prune 으로 내려간다.
- 배포 이름은 `bluesky-boot-preview-<버전 점을 하이픈으로>`(예 `bluesky-boot-preview-4-2-0`, k8s Service 이름엔 점을 못 쓴다).
- Config Admin 은 라벨 `app` 이 `bluesky-boot-preview` 로 시작하는 Pod 를 Runner 로 보고, 버전은 Runner 의 `/actuator/env/preview.bluesky-boot-version` 에서 읽는다. Config Admin 은 이 목록을 보여 주고 사용자가 고른다(기본값 최신).
- 처음엔 최신 버전 runner 하나로 시작한다.
- 구현(`bluesky-boot-preview-runner/`): 요청마다 `WebApplicationContextRunner` 로 Spring Boot · bluesky-boot auto-configuration 을 앱과 같은 조건 평가로 올린다. Spring Cloud 것과 bluesky refresh endpoint 는 뺀다(refresh 는 계산과 상관없다). spring.factories 의 initializer · `ProfileEnvironmentPostProcessor` 는 직접 적용한다. bluesky-boot 가 context 를 static holder 에 두므로 한 번에 하나씩 계산한다.
- Config Admin 은 바뀐 점 화면의 "미리보기" 에서 부른다. 설정은 config server 를 거치지 않고 DB 에서 같은 순서(Bundle 포함)로 합쳐 보낸다 - `{cipher}` 를 풀지 않으므로 평문 비밀값이 Runner 로 가지 않는다. 초안 반영 값과 운영 값으로 두 번 계산해 달라진 빈에 "바뀜" 을 붙이고, context 가 뜨지 못하면 원인을 보여 준다.
- 로컬은 Pod 대신 `config-admin.preview-runner-url` 의 Runner(`http://localhost:40106`, localdev)를 쓴다.
- 설정 반영은 좌측 메뉴 번호와 같은 두 단계다: 1 Config Properties 변경(편집 `/edit` → 바뀐 점 · 반영 `/diff`, 또는 메뉴에서 그 아래 들여 쓴 Pod 모듈 편집 `/modules` - 둘 다 Config Properties 대상의 초안을 만들고 대상마다 반영한다) → 2 Pod refresh. 모든 bluesky 앱이 공통 대상 `bluesky-project` 를 읽고 서비스마다 다른 bluesky-boot 모듈 설정은 각 앱 jar 의 `application.properties` 에 있어, config server 값만으로는 서비스의 모듈 구성을 고칠 수 없다. 그래서 앱은 `spring.cloud.config.name=bluesky-project,${spring.application.name}` 으로 자기 이름의 전용 대상도 읽는다(JDBC 저장소는 뒤 이름이 이긴다. profile 붙은 값이 profile 없는 값보다 앞서므로 전용 대상은 앱의 profile 로 둔다). Pod 모듈 편집은 저장소가 아니다. 떠 있는 서비스의 `/actuator/env` 에서 모듈 설정(앱 jar · 공통 설정 포함)을 불러와, 그 서비스가 받는 출처(묻는 application 마다 그 Bundle, config server 와 같은 순서)의 반영 안 한 초안을 모두 얹어 보이고 바뀌는 키마다 초안 위치를 보인다(환경변수 · 실행 인자처럼 config server 보다 앞선 출처가 쥔 키는 "반영해도 안 바뀜"). "초안에 담기" 는 여기서 고친 줄만 담을 곳(그 서비스가 묻는 application 가운데 고른 곳, 기본은 전용 대상 `{spring.application.name}` / 켠 profile 하나 / label)의 초안에 넣고(위 application 이 같은 키를 쥐면 가려지므로 막는다), 그 서비스의 반영 목록(`/modules/drafts?service=`)으로 간다. 반영 목록은 받는 출처 가운데 초안이 있는 대상을 우선순위 순으로 보이고, 바뀐 점에서 반영 · 버리면 목록으로 돌아오며, 다 반영하면 그 서비스 인스턴스의 Pod refresh 로 잇는다. 담을 때는 불러온 값(지금 값 + 모든 초안)과 다른 줄과 이미 대상에 있던 줄만 넣고, 지운 줄은 대상에서 빼 원래 출처의 값으로 돌아간다(jar · 공통 설정에서만 오는 값은 지울 수 없다). Config Properties 대상을 불러오거나 직접 쓰면 보기만 한다. 대상을 단 예전 주소(`/modules?application=`)는 Config Properties 편집으로 보낸다. 반영 뒤 Pod 화면은 그 대상을 받는 인스턴스(config server 에 묻는 이름 · profile · label 이 맞는 앱)를 미리 고르고 설정 조회까지 해 둔다. 자동완성은 Runner 의 `GET /metadata`(그 버전 jar 의 `spring-configuration-metadata.json` 에 `modules` · `groups` 아래 키를 펼친 것)를 쓴다. connection-info · dev-check 처럼 bluesky-boot 밖 라이브러리 설정은 다루지 않는다.

## 5. 인증

- Config Admin 에만 붙인다. Config Admin 전용 GitHub OAuth App 을 등록하고 허용 사용자 목록으로 막는다.
- OAuth App 은 환경마다 하나씩 둔다. client id · secret 은 `{cipher}` 로 암호화해 `application.properties` 의 프로파일 블록에 둔다(datasource 계정과 같은 방식, 한곳에서 관리).

| 환경 | 프로파일 | 주소 | registration id(callback 끝) |
|---|---|---|---|
| k8s | `k8sdev` | `config-admin.cloud.bluesky.local` | `github` |
| 로컬 개발 | `localdev` | `https://dev.bluesky.local:40103` | `github-local` |

- 로컬 OAuth App 의 callback 은 https 다. 로컬은 `server.ssl.*` 로 HTTPS 인증서를 주고 띄운다(없으면 http 로 떠 로그인이 실패한다).
- 허용 목록과 반영 이력은 GitHub `login` 으로 본다. 두 App 모두 같은 GitHub 계정 정보를 주므로 bluesky-project 처럼 provider 이름(`github-local` → `github`)을 맞출 필요가 없다.

## 6. 배포

- ArgoCD 앱 `bluesky-cloud-config-admin`(NodePort 30105, ingress `config-admin.cloud.bluesky.local`, https 로 돌림) · `bluesky-boot-preview`(30106, Pod 라벨 `app=bluesky-boot-preview`). 둘 다 `buildInfo-bluesky-cloud` 의 빌드 번호를 쓴다(bluesky-argocd-applications).
- CI(`bluesky-cloud ci develop`)는 `bluesky-cloud-parent/pom.xml` 만 빌드한다. Runner 는 `k8s-ci` 프로파일에서만 그 reactor 에 module 로 묶여 같은 빌드 번호로 이미지가 나온다(상속은 하지 않는다).
- 순서: 두 repo push → `bluesky-cloud ci develop` 실행 → manifest 갱신 잡이 이어져 ArgoCD 반영 → 새 Config Server 가 뜬 것을 보고 `DROP VIEW "PROPERTIES";`.

## 범위 밖 / 따로 할 일

- **Config Server 평문 노출**: `http://localhost:30101/bluesky-project/k8sdev` 가 인증 없이 OAuth client-secret·DB 비밀번호를 평문으로 내려준다(2026-12-09 확인).
  - 방향(2026-12-10 사용자): `{cipher}` 대신 bluesky-crypto 로 암호화한 값을 저장하고 config server 는 그대로 내려준다. 복호화는 각 앱이 한다. Config Admin 쪽(보기 · 만들기)은 됐다(1절).
  - 남은 일: (1) 실제 password · salt 를 정해 Config Admin 과 앱마다 환경 변수로 준다. (2) 그 값을 받는 앱에 bluesky-boot-crypto 의존을 더한다. (3) DB 의 `{cipher}` 값(datasource 계정, OAuth client id · secret)을 `{text}` 로 다시 넣고 반영한다. (4) `/actuator/refresh` 뒤에 `blueskyDecrypted` 소스가 새 값을 가리지 않는지 확인한다(post processor 는 refresh 때 다시 돌지 않을 수 있다).
- Preview Runner 여러 버전 고르기 · 버전 정렬.
