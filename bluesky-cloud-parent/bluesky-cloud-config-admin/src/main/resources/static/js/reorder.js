// bluesky-web-ui/js/reorder.js 복사본. 여기서 고치지 말고 원본을 고친 뒤 mvn test -Dtest=SharedUiCopyTest -Dui.sync=true
// 순서 바꾸기: [data-reorder-url] 목록의 바로 아래 [data-id] 항목을 ⠿ 손잡이로 끌거나(드래그 앤 드롭),
// 손잡이에 초점을 두고 위 · 아래 화살표로 옮긴다. 바뀐 순서는 ids=… 로 data-reorder-url 에 보낸다.
// 목록은 겹칠 수 있다(프로젝트 안 메인 메뉴) - 각 목록은 자기 바로 아래 항목만 다룬다.
// 같은 data-reorder-group 목록끼리는 항목을 넘겨 줄 수 있다(메뉴를 다른 메인 메뉴로, 사용자 결정 11-24): 끌어 놓거나, 목록 맨 위 · 아래에서
// 화살표를 한 번 더 누르면 이웃 목록으로 간다. 받은 목록이 자기 순서(옮겨 온 id 포함)를 보내면 서버가 옮기고, 화면은 다시 그린다
// (사용 화면 주소 · 지우기 막힘 등이 바뀐다). 막히면(주소 이름 겹침 등 409) 사유를 알리고 서버 상태로 되돌린다.
// 가로로 놓인 목록(flex 줄)은 끌 때 좌우로 자리를 재고, ← → 키로도 옮긴다.
(() => {
  const focusKey = 'reorder-focus';
  let dragged = null;
  let from = null;
  let fromNext = null;

  const items = (list) => [...list.children].filter((c) => c.dataset.id);
  const groupOf = (list) => list.dataset.reorderGroup || null;
  const groupLists = (group) => [...document.querySelectorAll('[data-reorder-group="' + group + '"]')];
  const horizontal = (list) => {
    const style = getComputedStyle(list);
    return style.display.includes('flex') && !style.flexDirection.startsWith('column');
  };

  // 주소가 비어 있으면 바로 저장하지 않고 목록에 reorder 이벤트만 낸다 - 폼 안 목록(검색칸)은 저장 단추를 누를 때 화면 순서대로 보내고,
  // 바로 저장할 화면은 이 이벤트를 받아 자기 방식(폼 제출 등)으로 보낸다
  const save = (list, moved, focusId) =>
    list.dataset.reorderUrl
      ? send(list, moved, focusId)
      : list.dispatchEvent(new CustomEvent('reorder', { bubbles: true }));
  const send = (list, moved, focusId) =>
    fetch(list.dataset.reorderUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams(items(list).map((item) => ['ids', item.dataset.id])),
    }).then(async (response) => {
      // 실패(세션 만료 · 주소 이름 겹침 등)면 서버 순서로 되돌려 보여 준다
      if (!response.ok) {
        if (response.status === 409) alert(await response.text());
        location.reload();
        return;
      }
      if (moved) {
        try { sessionStorage.setItem(focusKey, focusId); } catch (e) {}
        location.reload();
      }
    }).catch(() => location.reload()); // 서버에 닿지 못했다 - 저장 안 된 순서를 남겨 두지 않는다

  // 다른 목록으로 옮긴 뒤 다시 그렸으면 옮긴 항목 손잡이로 초점을 돌려 준다(키보드로 이어서 옮기게)
  try {
    const id = sessionStorage.getItem(focusKey);
    if (id) {
      sessionStorage.removeItem(focusKey);
      document.querySelector('[data-id="' + CSS.escape(id) + '"] .drag-handle')?.focus();
    }
  } catch (e) {}

  document.querySelectorAll('[data-reorder-url]').forEach((list) => {
    const ownItem = (el) => {
      const item = el && el.closest('[data-id]');
      return item && item.parentElement === list ? item : null;
    };
    const accepts = () => dragged && (from === list || (groupOf(list) && groupOf(list) === groupOf(from)));

    // 입력칸 · 글자를 끌지 않도록 손잡이를 누를 때만 끌 수 있게 한다
    list.addEventListener('pointerdown', (e) => {
      const handle = e.target.closest('.drag-handle');
      const item = handle && ownItem(handle);
      if (item) item.draggable = true;
    });
    list.addEventListener('dragstart', (e) => {
      const item = ownItem(e.target);
      if (!item || !item.draggable) return;
      e.stopPropagation();
      dragged = item;
      from = list;
      fromNext = item.nextSibling;
      e.dataTransfer.effectAllowed = 'move';
      item.classList.add('opacity-50');
      document.body.classList.add('reorder-dragging');
    });
    list.addEventListener('dragover', (e) => {
      if (!accepts()) return;
      e.preventDefault();
      e.stopPropagation();
      const over = ownItem(e.target);
      if (over) {
        if (over === dragged) return;
        const rect = over.getBoundingClientRect();
        const after = horizontal(list) ? e.clientX > rect.left + rect.width / 2 : e.clientY > rect.top + rect.height / 2;
        list.insertBefore(dragged, after ? over.nextSibling : over);
      } else if (dragged.parentElement !== list && items(list).length === 0) {
        // 빈 목록(메뉴가 없는 메인 메뉴): 끄는 동안 놓을 자리가 보인다(main.css .reorder-dragging)
        list.appendChild(dragged);
      }
    });

    list.addEventListener('keydown', (e) => {
      const handle = e.target.closest('.drag-handle');
      const item = handle && ownItem(handle);
      const key = (horizontal(list) && { ArrowLeft: 'ArrowUp', ArrowRight: 'ArrowDown' }[e.key]) || e.key;
      if (!item || (key !== 'ArrowUp' && key !== 'ArrowDown')) return;
      const prev = item.previousElementSibling;
      const next = item.nextElementSibling;
      let target = null;
      if (key === 'ArrowUp' && prev && prev.dataset.id) {
        list.insertBefore(item, prev);
      } else if (key === 'ArrowDown' && next && next.dataset.id) {
        list.insertBefore(next, item);
      } else if (groupOf(list)) {
        // 맨 위 · 아래에서 한 번 더: 이웃 목록(앞 목록의 끝 / 뒤 목록의 처음)으로
        const lists = groupLists(groupOf(list));
        target = lists[lists.indexOf(list) + (key === 'ArrowUp' ? -1 : 1)];
        if (!target) return;
        if (key === 'ArrowUp') target.appendChild(item);
        else target.insertBefore(item, target.firstChild);
      } else {
        return;
      }
      e.preventDefault();
      e.stopPropagation();
      handle.focus();
      if (target) save(target, true, item.dataset.id);
      else save(list);
    });
  });

  // 목록을 조금 벗어나 놓아도 놓은 것으로 친다 - 그래야 dragend 의 dropEffect 'none' 이 취소(Esc · 창 밖)만 뜻한다
  for (const type of ['dragover', 'drop']) {
    document.addEventListener(type, (e) => {
      if (dragged) e.preventDefault();
    });
  }

  // 끝난 곳은 놓은 목록 - 처음 목록과 다르면 옮긴 것. 취소했으면 처음 자리로 되돌리고 저장하지 않는다
  document.addEventListener('dragend', (e) => {
    if (!dragged) return;
    const item = dragged;
    const to = item.parentElement;
    item.classList.remove('opacity-50');
    item.draggable = false;
    document.body.classList.remove('reorder-dragging');
    dragged = null;
    if (e.dataTransfer.dropEffect === 'none') from.insertBefore(item, fromNext);
    else if (from === to) save(to);
    else save(to, true, item.dataset.id);
    from = null;
  });
})();
