<%-- bluesky-web-ui/jte/_components/helpIcon.jte 복사본(문구는 한국어 글자로). 여기서 고치지 말고 원본을 고친 뒤 mvn test -Dtest=SharedUiCopyTest -Dui.sync=true --%>
<%-- 설명 아이콘(원 안 물음표) 하나. 도움말 단추(_components/help)와 gate 의 값 설명(ui/infoTip)이 같은 모양을 쓴다(2026-12-13 - gate 만 ⓘ 였다). 크기는 cssClass(w-4 h-4 등)가 정하고, 없으면 14px.
     이 파일에는 빈 줄도, 태그 밖 글자도 두면 안 된다 - 부른 자리(인라인 글 안)에 개행이 끼어든다. --%>
@param String cssClass = null
<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" class="${cssClass}" aria-hidden="true"><circle cx="12" cy="12" r="10" /><path d="M9.1 9a3 3 0 0 1 5.8 1c0 2-3 3-3 3" /><path d="M12 17h.01" /></svg>