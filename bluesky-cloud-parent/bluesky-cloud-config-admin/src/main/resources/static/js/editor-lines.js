// 설정 편집기(textarea) 줄 칠하기 - Config Properties 편집(edit.jte)과 Pod 모듈 편집(modules.jte)이 같이 쓴다.
// textarea 바로 앞의 <pre class="config-backdrop"> 를 같은 글꼴 · 여백으로 뒤에 겹치고 스크롤을 맞춘다.
// 뒤판은 스크롤하지 않고 안쪽 글을 transform 으로 옮긴다: textarea 는 가로 스크롤바 · 마지막 빈 줄만큼 더 내려가는데
// 뒤판을 scrollTop 으로 따라가게 하면 끝에서 한 줄쯤 덜 내려가 칠한 줄이 아래로 밀렸다.
// paint(marks): 글이 바뀔 때마다 부른다(input 은 부르는 쪽이 듣는다). 줄마다 marks(line, index) 가 { className, by } 를 주면 그 줄을 칠한다(by 는 줄 끝 설명).
// 원래 글(data-original, 없으면 setOriginal 로 준 글)에 없던 줄은 config-edited 로 칠한다 - 새로 쓰거나 고친 줄.
// gutter: 편집기 왼쪽 바깥 칸에 marks 의 tag(짧은 표식)를 단다. 편집기 밖이라 가로로 스크롤해도 글과 겹치지 않고, 세로로만 따라간다(Pod 모듈 편집의 초안 위치).
window.editorLines = (textarea, { gutter = false } = {}) => {
	const backdrop = textarea.previousElementSibling;
	const style = getComputedStyle(textarea);
	for (const name of ["font", "letterSpacing", "lineHeight", "padding", "borderWidth", "borderRadius", "tabSize"]) {
		backdrop.style[name] = style[name];
	}
	backdrop.style.background = style.backgroundColor;
	textarea.style.background = "transparent";
	const inner = document.createElement("div");
	backdrop.replaceChildren(inner);
	const tags = document.createElement("div");
	if (gutter) {
		const column = document.createElement("div");
		column.className = "config-gutter";
		column.setAttribute("aria-hidden", "true");
		column.style.paddingTop = `${parseFloat(style.paddingTop) + parseFloat(style.borderTopWidth)}px`;
		column.style.font = style.font;
		column.style.lineHeight = style.lineHeight;
		column.append(tags);
		textarea.parentElement.classList.add("config-gutter-wrap");
		textarea.parentElement.prepend(column);
	}
	const sync = () => {
		inner.style.transform = `translate(${-textarea.scrollLeft}px, ${-textarea.scrollTop}px)`;
		tags.style.transform = `translateY(${-textarea.scrollTop}px)`;
	};
	textarea.addEventListener("scroll", sync);

	let original = textarea.dataset.original ?? textarea.value;
	// ConfigEditService.parse 와 같은 규칙으로 견준다: 키 앞뒤 · 값 앞 공백은 지우고 값 끝 공백은 둔다(서버는 끝 공백도 바뀐 값으로 담는다)
	const normal = (line) => {
		const at = line.indexOf("=");
		return at < 0 ? line.trim() : `${line.slice(0, at).trim()}=${line.slice(at + 1).trimStart()}`;
	};
	// 원래 글에 있는 줄은 그 수만큼만 '그대로' 로 친다(같은 줄을 하나 더 쓰면 그 줄은 새 줄)
	const editedLines = (lines) => {
		const left = new Map();
		for (const line of original.split("\n")) {
			const text = normal(line);
			if (text) left.set(text, (left.get(text) ?? 0) + 1);
		}
		return lines.map((line) => {
			const text = normal(line);
			if (!text || text.startsWith("#")) return false;
			const count = left.get(text) ?? 0;
			if (count > 0) left.set(text, count - 1);
			return count === 0;
		});
	};
	let marks = () => null;
	const paint = (next = marks) => {
		marks = next;
		const lines = textarea.value.split("\n");
		const edited = editedLines(lines);
		tags.replaceChildren(
			...lines.map((line, index) => {
				const tag = document.createElement("span");
				tag.textContent = marks(line, index)?.tag ?? " ";
				return tag;
			}),
		);
		inner.replaceChildren(
			...lines.map((line, index) => {
				const row = document.createElement("span");
				row.textContent = line || " "; // 줄이 블록이라 빈 줄도 높이를 가지게
				const mark = marks(line, index);
				if (mark) {
					row.className = mark.className;
					row.dataset.by = mark.by ?? "";
				}
				if (edited[index]) row.classList.add("config-edited");
				return row;
			}),
		);
		sync();
	};
	return {
		paint,
		setOriginal(text) {
			original = text;
			paint();
		},
	};
};
