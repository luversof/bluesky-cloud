<%-- bluesky-web-ui/jte/_components/themeToggle.jte 복사본(문구는 한국어 글자로). 여기서 고치지 말고 원본을 고친 뒤 mvn test -Dtest=SharedUiCopyTest -Dui.sync=true --%>
<%-- 라이트 · 다크 전환 단추(js/ui.js). 처음 값은 layout 머리의 짧은 스크립트가 그리기 전에 정한다 --%>

<button type="button" class="icon-btn" data-theme-toggle aria-label="어두운 테마" aria-pressed="false" data-tip="라이트 · 다크 테마 바꾸기">
	<span class="theme-icon-light" aria-hidden="true">☾</span><span class="theme-icon-dark" aria-hidden="true">☀</span>
</button>
