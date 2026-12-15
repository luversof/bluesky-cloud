<%-- bluesky-web-ui/jte/_components/btnIcon.jte 복사본(문구는 한국어 글자로). 여기서 고치지 말고 원본을 고친 뒤 mvn test -Dtest=SharedUiCopyTest -Dui.sync=true --%>
<%-- 단추 · 안내 상자(alert) 앞 작은 선 아이콘(currentColor SVG - 단추 글자색 · 테마를 따른다). 이모지는 컬러로 그려져 테마와 안 맞아 쓰지 않는다(eyeIcon 과 같은 이유).
     사용 화면 단추 줄이 글자만 있어 밋밋하다는 의견(사용자 12-02). 그림은 꾸밈이라 화면 낭독기에서 숨긴다(이름은 단추 글자) --%>
@param String name

<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" class="shrink-0">
	@if("search".equals(name))<circle cx="11" cy="11" r="7" /><path d="m21 21-4.3-4.3" />
	@elseif("reset".equals(name))<path d="M3 12a9 9 0 1 0 3-6.7L3 8" /><path d="M3 3v5h5" />
	@elseif("history".equals(name))<path d="M3 12a9 9 0 1 0 3-6.7L3 8" /><path d="M3 3v5h5" /><path d="M12 7v5l4 2" />
	@elseif("copy".equals(name))<rect x="9" y="9" width="13" height="13" rx="2" /><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1" />
	@elseif("table".equals(name))<rect x="3" y="3" width="18" height="18" rx="2" /><path d="M3 9h18M3 15h18M9 3v18" />
	@elseif("check".equals(name))<path d="M20 6 9 17l-5-5" />
	@elseif("edit".equals(name))<path d="M17 3a2.8 2.8 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5z" />
	@elseif("play".equals(name))<path d="m6 3 14 9-14 9z" />
	@elseif("plus".equals(name))<path d="M12 5v14M5 12h14" />
	@elseif("upload".equals(name))<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" /><path d="m17 8-5-5-5 5" /><path d="M12 3v12" />
	@elseif("download".equals(name))<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" /><path d="m7 10 5 5 5-5" /><path d="M12 15V3" />
	@elseif("send".equals(name))<path d="M22 2 11 13" /><path d="M22 2 15 22l-4-9-9-4 20-7z" />
	@elseif("trash".equals(name))<path d="M3 6h18" /><path d="M8 6V4h8v2" /><path d="m19 6-1 14H6L5 6" />
	@elseif("settings".equals(name))<path d="M4 21v-7M4 10V3M12 21v-9M12 8V3M20 21v-5M20 12V3M1 14h6M9 8h6M17 16h6" />
	@elseif("sort".equals(name))<path d="m3 16 4 4 4-4" /><path d="M7 20V4" /><path d="M20 8h-5" /><path d="M15 10V6.5a2.5 2.5 0 0 1 5 0V10" /><path d="M15 14h5l-5 6h5" />
	@elseif("warning".equals(name))<path d="M10.3 3.9 1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z" /><path d="M12 9v4M12 17h.01" />
	@elseif("error".equals(name))<circle cx="12" cy="12" r="10" /><path d="m15 9-6 6M9 9l6 6" />
	@elseif("info".equals(name))<circle cx="12" cy="12" r="10" /><path d="M12 16v-4M12 8h.01" />
	@elseif("logout".equals(name))<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4" /><path d="m16 17 5-5-5-5" /><path d="M21 12H9" />
	@elseif("x".equals(name))<path d="M18 6 6 18M6 6l12 12" />
	@elseif("arrow-left".equals(name))<path d="m12 19-7-7 7-7" /><path d="M19 12H5" />
	@elseif("arrow-right".equals(name))<path d="M5 12h14" /><path d="m12 5 7 7-7 7" />
	@elseif("lock".equals(name))<rect x="3" y="11" width="18" height="11" rx="2" /><path d="M7 11V7a5 5 0 0 1 10 0v4" />
	@elseif("unlock".equals(name))<rect x="3" y="11" width="18" height="11" rx="2" /><path d="M7 11V7a5 5 0 0 1 9.9-1" />
	@elseif("undo".equals(name))<path d="M9 14 4 9l5-5" /><path d="M4 9h10.5a5.5 5.5 0 0 1 0 11H11" />
	@elseif("diff".equals(name))<path d="M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z" /><path d="M9 10h6M12 7v6M9 17h6" />
	@endif
</svg>
