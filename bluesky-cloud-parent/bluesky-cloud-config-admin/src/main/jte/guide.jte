<%-- 가이드: 앱이 Properties 값을 받아 쓰는 길과 이 관리 화면의 순서. 우선순위는 PreviewService.layers · config server BundleEnvironmentRepository 와 같아야 한다 --%>
@template._components.ui.layout(title = "가이드", content = @`
	@template._components.pageHeader(title = "가이드", description = "앱이 Properties 값을 어떻게 받아 쓰는지, 이 화면에서 무엇을 어떤 순서로 하는지 설명합니다.")
	<div class="grid gap-4 guide-body">
		@template._components.card(title = "1. 앱이 값을 받는 길", body = @`
			<ol>
				<li>앱이 뜰 때 Config Server 에 <code>name</code> · <code>profile</code> · <code>label</code> 로 설정을 묻습니다. bluesky 앱은 <code>spring.cloud.config.name=bluesky-project,${"${spring.application.name}"}</code> 로 공통 대상과 자기 이름을 함께 묻고(profile 조건이 같으면 자기 이름의 값이 우선), profile 은 <code>spring.profiles.active</code>(예: <code>k8sdev</code>), label 은 따로 정하지 않으면 <code>master</code> 입니다.</li>
				<li>Config Server 는 이 화면이 쓰는 DB(<code>config_property</code>)에서 <b>공통 설정</b>(<code>application</code>), 그 앱이 포함한 <b>Bundle</b>, <b>앱 자신</b>의 값을 profile 없는 것 · 그 profile 것 모두 모아 내려줍니다.</li>
				<li>앱은 받은 값을 자기 <code>application.properties</code> 보다 우선해 씁니다. 같은 키가 여러 곳에 있으면 아래 표에서 위에 있는 값이 적용됩니다.</li>
			</ol>
		`)
		@template._components.card(title = "2. 같은 키가 여러 곳에 있을 때", cssClass = "", body = @`<p class="hint mb-3">${"위에 있을수록 우선합니다. 편집 화면 · Pod refresh 설정 조회도 같은 순서(위가 우선)로 보여 줍니다."}</p><div class="overflow-x-auto">
			<table class="table table-sm" aria-label="우선순위">
				<thead><tr><th class="w-16">순위</th><th>출처</th><th>예(<code>bluesky-project</code>, profile <code>k8sdev</code>, Bundle <code>a, b</code>)</th></tr></thead>
				<tbody>
					<tr><td>1</td><td>앱 + profile</td><td class="mono">bluesky-project-k8sdev</td></tr>
					<tr><td>2</td><td>Bundle + profile (뒤에 적은 Bundle 우선)</td><td class="mono">b-k8sdev, a-k8sdev</td></tr>
					<tr><td>3</td><td>공통 설정 + profile</td><td class="mono">application-k8sdev</td></tr>
					<tr><td>4</td><td>앱</td><td class="mono">bluesky-project</td></tr>
					<tr><td>5</td><td>Bundle (뒤에 적은 Bundle 우선)</td><td class="mono">b, a</td></tr>
					<tr><td>6</td><td>공통 설정</td><td class="mono">application</td></tr>
				</tbody>
			</table>
			<p class="hint mt-2">profile 이 붙은 값은 profile 없는 값보다 항상 우선합니다. 그래서 공통 설정의 k8sdev 값(3)이 앱의 profile 없는 값(4)보다 우선합니다.</p>
		</div>`)
		@template._components.card(title = "3. 이름의 종류", body = @`
			<ul>
				<li><b>공통 설정</b>(<code>application</code>): 모든 앱이 받습니다. 가장 약합니다.</li>
				<li><b>Bundle</b>: 여러 앱이 함께 쓰는 값 묶음입니다. 앱 편집 화면의 Bundle 태그로 넣고 순서를 정합니다. Bundle 은 다른 Bundle 을 넣지 못합니다. 넣고 빼는 것은 profile · label 과 상관없이 앱 단위이고, 저장하면 바로 쓰입니다(초안 없음, 변경 이력과 되돌리기는 있음).</li>
				<li><b>Application</b>: 앱 하나의 값입니다. 가장 셉니다. 새 앱은 Properties 목록의 "+ Application" 으로 열고, 키를 저장해야 DB 에 생깁니다.</li>
				<li><b>profile</b>: 환경(예: <code>k8sdev</code>, <code>localdev</code>)입니다. "(profile 없음)" 은 모든 profile 이 함께 받는 기본값입니다.</li>
				<li><b>label</b>: 같은 이름 · profile 의 다른 판입니다. 앱이 label 을 정하지 않으면 <code>master</code> 를 받습니다.</li>
			</ul>
		`)
		@template._components.card(title = "4. Config Properties 와 Pod 모듈 편집", body = @`@template._components.propertiesKinds()`)
		@template._components.card(title = "5. 고치는 순서", body = @`
			<ol>
				<li><b>초안 만들기</b>: Config Properties 에서 대상을 열고 <code>key=value</code> 를 한 줄에 하나씩 고칩니다. 줄을 지우면 그 키를 지웁니다. "바뀐 점 미리보기" 를 누르면 초안으로 저장됩니다 - 아직 앱에는 가지 않습니다. 서비스마다 다른 bluesky-boot 모듈 설정은 <b>Pod 모듈 편집</b>에서 그 서비스가 실제로 쓰는 값(앱 안의 값 포함)을 불러와 고칩니다. 그 서비스가 받는 출처의 반영 안 한 초안도 모두 얹어 보이고, 바뀌는 키마다 초안 위치를 보입니다. "초안에 담기" 를 누르면 여기서 고친 줄만 고른 대상(기본은 그 서비스만 읽는 전용 대상 <code>{앱 이름}</code> / profile / label)의 초안에 들어가고, 그 서비스의 반영 목록으로 갑니다.</li>
				<li><b>바뀐 점 · 반영</b>: 초안은 대상마다 반영합니다. Pod 모듈 편집에서 왔으면 반영 목록의 대상을 차례로 엽니다. 추가 · 변경 · 삭제를 확인하고 반영하면 운영 값이 되고 반영 이력이 남습니다. 이때부터 새로 뜨는 앱은 새 값을 받습니다.</li>
				<li><b>refresh</b>: 이미 떠 있는 앱은 refresh 를 받아야 새 값을 씁니다. 반영하면 그 대상을 받는 인스턴스를 미리 고르고 설정 조회까지 한 <b>Pod</b> 화면이 열립니다. 바뀔 값을 확인하고 보냅니다.
					<ul>
						<li><code>refresh</code>: 설정 전체를 다시 읽습니다. Environment 와 <code>@ConfigurationProperties</code> · <code>@RefreshScope</code> 빈이 새 값을 씁니다. 뜰 때 <code>@Value</code> 로 넣은 값은 <code>@RefreshScope</code> 빈이 아니면 그대로입니다.</li>
						<li><code>blueskyRefresh</code>: bluesky-boot 모듈 설정(<code>bluesky-boot.*</code>)만 다시 읽고 바뀐 키를 돌려줍니다. bluesky-boot 값만 바꿨으면 이것을 씁니다.</li>
						<li>뜰 때 한 번만 읽는 값(DB 연결 등)은 refresh 로 바뀌지 않습니다. <b>서비스 현황</b>의 재시작 단추로 앱을 다시 띄웁니다.</li>
					</ul>
				</li>
			</ol>
		`)
		@template._components.card(title = "6. 비밀값", body = @`
			<ul>
				<li><code>{cipher}…</code>: Config Server 가 풀어 평문으로 내려줍니다(옛 방식).</li>
				<li><code>{text}…</code>: Config Server 는 그대로 내려주고 앱의 bluesky-boot-crypto 가 풉니다. 새 비밀값은 편집 화면의 "값 암호화" 로 만듭니다. 앱과 이 화면의 <code>BLUESKY_BOOT_CRYPTO_CONFIG</code> 가 같은 키 설정을 가리켜야 풉니다.</li>
				<li>편집 글에는 늘 암호문을 둡니다. "복호화해서 보기" 는 화면에서만 풀어 보입니다.</li>
			</ul>
		`)
		@template._components.card(title = "7. 편집 화면 읽는 법", body = @`
			<ul>
				<li>맨 위가 편집 대상 카드(왼쪽 파란 선)이고, 그 아래 카드(점선, 읽기 전용)는 이 대상 아래에 깔리는 출처를 우선순위가 높은 것부터 보입니다. 위 출처가 덮은 줄은 줄을 긋고 "가려짐 ← 출처" 를 답니다.</li>
				<li>편집 대상 카드에서 아래 값을 덮는 줄은 색으로 칠하고 어느 출처를 덮는지 답니다.</li>
				<li>맨 아래 <b>최종 값</b> 은 이 application 이름 하나 · profile 로 물었을 때의 값입니다(편집 중인 글 포함). 덮어쓴 값 칸에 진 값들이 남습니다. 앱은 <code>bluesky-project</code> 와 자기 이름을 함께 물으므로, 앱이 실제로 받는 값은 Pod refresh 의 설정 조회에서 봅니다.</li>
			</ul>
		`)
	</div>
`)
