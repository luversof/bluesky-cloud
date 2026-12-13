<%-- Config Properties 와 Pod Properties 편집의 차이 표. Config Properties 목록 · Pod Properties 편집 · 가이드가 같은 표를 쓴다 --%>
<table class="table table-sm" aria-label="Config Properties 와 Pod Properties 의 차이">
	<thead><tr><th class="w-28"></th><th>Config Properties 편집</th><th>Pod Properties 편집</th></tr></thead>
	<tbody>
		<tr><th>고치는 것</th><td>config server 에 등록된 대상 하나(공통 설정 · Bundle · 앱 이름 × profile × label)</td><td>떠 있는 서비스 하나</td></tr>
		<tr><th>불러오는 값</th><td>그 대상에 저장된 값만. 앱 jar 안의 <code>application.properties</code> 는 보이지 않습니다</td><td>그 서비스가 지금 실제로 쓰는 <code>bluesky-boot.*</code> 값(<code>/actuator/env</code>). 앱 jar · 공통 설정에서 온 값도 보입니다</td></tr>
		<tr><th>쓸 수 있는 키</th><td>모든 키</td><td><code>bluesky-boot.*</code> 모듈 설정만</td></tr>
		<tr><th>저장하는 곳</th><td>연 대상 그대로</td><td>그 서비스 전용 대상(<code>앱 이름 / 켠 profile / label</code>). 불러온 값과 다른 줄만 넣고, 지운 줄은 원래 출처 값으로 돌아갑니다</td></tr>
		<tr><th>받는 앱</th><td>그 대상을 읽는 모든 앱. 예: <code>bluesky-project</code> 는 모든 bluesky 앱이 받습니다</td><td>그 서비스만</td></tr>
		<tr><th>이럴 때</th><td>여러 앱이 같이 쓰는 값, DB 연결 같은 일반 설정</td><td>서비스마다 다른 모듈 · 그룹 구성</td></tr>
	</tbody>
</table>
<p class="hint mt-2">두 화면 모두 저장하면 초안이 되고 바뀐 점 → 반영 → Pod refresh 로 이어집니다. Pod Properties 가 저장한 전용 대상도 Config Properties 목록에 보이며 거기서 고칠 수 있습니다.</p>
