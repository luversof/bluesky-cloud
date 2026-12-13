// bluesky-web-ui/js/ui.js 복사본. 여기서 고치지 말고 원본을 고친 뒤 mvn test -Dtest=SharedUiCopyTest -Dui.sync=true
// 공통 UI 동작(bluesky-web-ui 원본). 컴포넌트(jte/_components)가 다는 data-* 표식에 반응한다 - 화면마다 스크립트를 따로 두지 않는다.
// 앱 전용 동작은 앱의 다른 파일에 둔다(dynamiccrud2 는 js/dc2.js). 테마 저장 키는 <html data-theme-key> (없으면 theme)

// [data-confirm] 단추: 확인을 받은 뒤에만 폼을 보낸다(_components/iconDelete 등)
document.addEventListener('click', (event) => {
  const button = event.target.closest('[data-confirm]');
  if (button && !confirm(button.dataset.confirm)) {
    event.preventDefault();
  }
});

// 처리 중 표시: 누른 단추에 aria-busy(회전 표시는 main.css 의 [aria-busy=true]) + 다시 누르기 막기.
// - 폼 제출(새 화면으로 가는 것): 입력 검사를 통과하고 확인([data-confirm])도 받은 submit 만. 단추를 disabled 로 하면 단추의
//   name · value 가 빠지므로 막지 않고 표시 + 같은 폼 두 번 제출만 막는다. 뒤로 가기로 돌아오면(bfcache) 풀어 준다.
// - htmx 요청(테스트 단추 등): 요청을 보낸 단추, 폼이면 누른 단추에 표시하고 끝나면 푼다. 입력칸(자동완성)이 보낸 요청은 표시하지 않는다.
(() => {
  const busy = (button, on) => {
    if (!button || !button.matches('button, input[type=submit]')) return;
    if (on) {
      button.setAttribute('aria-busy', 'true');
      button.setAttribute('aria-disabled', 'true');
    } else {
      button.removeAttribute('aria-busy');
      button.removeAttribute('aria-disabled');
    }
  };
  document.addEventListener('submit', (event) => {
    const form = event.target;
    if (event.defaultPrevented || form.hasAttribute('hx-post') || form.hasAttribute('hx-get')) return;
    // dialog 를 닫는 제출(method=dialog, 취소 단추 formmethod=dialog)은 화면을 떠나지 않으므로 막지 않는다
    if ((event.submitter?.getAttribute('formmethod') || form.getAttribute('method')) === 'dialog') return;
    if (form.dataset.submitting) {
      event.preventDefault();
      return;
    }
    form.dataset.submitting = 'true';
    busy(event.submitter, true);
  });
  window.addEventListener('pageshow', (event) => {
    if (!event.persisted) return;
    document.querySelectorAll('form[data-submitting]').forEach((form) => delete form.dataset.submitting);
    document.querySelectorAll('[aria-busy=true]').forEach((button) => busy(button, false));
  });
  const requester = (detail) => detail.requestConfig?.triggeringEvent?.submitter || detail.elt;
  document.addEventListener('htmx:beforeRequest', (event) => busy(requester(event.detail), true));
  document.addEventListener('htmx:afterRequest', (event) => busy(requester(event.detail), false));
})();

// 입력칸에 딸린 ⓘ(_components/help forId): 단추는 Tab 순서에서 빠져 있어 설명을 그 칸의 aria-describedby 로 잇는다(화면 낭독기가 칸에서 읽는다).
// 레이어로 들어온 조각(htmx)에도
(() => {
  const link = (root) =>
    root.querySelectorAll?.('.help-tip[data-describes]').forEach((tip) => {
      const control = document.getElementById(tip.dataset.describes);
      if (!control) return;
      const ids = (control.getAttribute('aria-describedby') || '').split(/\s+/).filter(Boolean);
      if (!ids.includes(tip.id)) control.setAttribute('aria-describedby', [...ids, tip.id].join(' '));
    });
  link(document);
  document.addEventListener('htmx:afterSwap', (event) => link(event.detail.target));
})();

// 접히는 카드 제목 줄의 ⓘ 를 눌러도 카드가 접히지 않게(설명은 초점으로 뜬다)
document.addEventListener('click', (event) => {
  if (event.target.closest('summary .help-btn')) event.preventDefault();
});

// 접고 펼치는 제목 줄(summary)을 빠르게 두 번 누르면 글자가 단어째 선택되던 것(config-admin 모듈 편집, 사용자 지적 12-13).
// 두 번째 누름부터 선택만 막는다 - 접고 펼치기(click)와 끌어서 고르기는 그대로
document.addEventListener('mousedown', (event) => {
  if (event.detail > 1 && event.target.closest('summary')) event.preventDefault();
});

// 접히는 카드 · 화면 안내의 접힘 상태 기억([data-remember-open="키"], _components/card · guide rememberKey): 이 브라우저에만(localStorage).
// 저장소를 못 쓰면(사생활 모드 등) 처음 상태 그대로. 레이어로 들어온 조각(htmx)에도 적용한다
(() => {
  const storeKey = (details) => 'card-open:' + details.dataset.rememberOpen;
  const restore = (root) =>
    root.querySelectorAll?.('details[data-remember-open]').forEach((details) => {
      try {
        const saved = localStorage.getItem(storeKey(details));
        if (saved !== null) details.open = saved === 'true';
      } catch (e) {
        /* 저장소를 못 쓰면 처음 상태 */
      }
    });
  restore(document);
  document.addEventListener('htmx:afterSwap', (event) => restore(event.detail.target));
  // toggle 은 올라가지 않으므로 잡는 단계에서 듣는다
  document.addEventListener(
    'toggle',
    (event) => {
      const details = event.target;
      if (!details.matches?.('details[data-remember-open]')) return;
      try {
        localStorage.setItem(storeKey(details), String(details.open));
      } catch (e) {
        /* 기억만 못 할 뿐 */
      }
    },
    true,
  );
})();

// combobox(_components/combobox): 입력하면 후보 목록(li[role=option][data-value])을 입력칸 바로 아래에 보이고,
// 고르면 보이는 칸에 이름 · hidden 에 값을 넣는다. 목록에서 고르지 않은 글자로는 제출하지 못한다(보이는 칸의 입력 검사).
// data-local 이면 받아 온 목록 안에서 입력으로 거르고, 아니면 서버가 거른 목록(htmx)을 그대로 보인다.
(() => {
  const parts = (box) => ({
    input: box.querySelector('[data-combobox-input]'),
    value: box.querySelector('[data-combobox-value]'),
    list: box.querySelector('[data-combobox-list]'),
  });
  const options = (list) => [...list.querySelectorAll('li[role=option]:not([hidden])')];
  const setValid = (box) => {
    const { input, value } = parts(box);
    // 필수가 아닌 칸("+ 추가" 처럼 고르면 바로 무언가 하는 칸)은 남은 글자로 폼 제출을 막지 않는다
    // 찾기 조건 칸(data-must-pick)은 비워 둘 수 있지만 친 글자는 목록에서 골라야 한다
    const mustPick = input.required || input.hasAttribute('data-must-pick');
    input.setCustomValidity(!mustPick || value.value || !input.value ? '' : document.body.dataset.msgPick);
  };
  const open = (box) => {
    const { input, list } = parts(box);
    // 후보가 아직 오지 않았으면 빈 상자를 띄우지 않는다
    if (!list.querySelector('li:not([hidden])')) {
      close(box);
      return;
    }
    list.hidden = false;
    input.setAttribute('aria-expanded', 'true');
  };
  const close = (box) => {
    const { input, list } = parts(box);
    list.hidden = true;
    input.setAttribute('aria-expanded', 'false');
    input.removeAttribute('aria-activedescendant');
    list.querySelectorAll('[aria-selected=true]').forEach((li) => li.setAttribute('aria-selected', 'false'));
  };
  const filter = (box) => {
    const { input, list } = parts(box);
    const keyword = input.value.trim().toLowerCase();
    if (box.dataset.local !== undefined) filterLocal(box, list, keyword);
    boldMatches(list, options(list), keyword);
  };
  const filterLocal = (box, list, keyword) => {
    let shown = 0;
    list.querySelectorAll('li[role=option]').forEach((li) => {
      // 이름(data-label)으로만 거른다 - 작은 설명(인덱스 이름 등)에 걸려 엉뚱한 후보가 남지 않게
      li.hidden = keyword !== '' && !(li.dataset.label || li.textContent).toLowerCase().includes(keyword);
      if (!li.hidden) shown++;
    });
    let empty = list.querySelector('[data-combobox-empty]');
    if (!empty) {
      empty = document.createElement('li');
      empty.dataset.comboboxEmpty = '';
      empty.className = 'combobox-empty';
      empty.textContent = box.dataset.emptyText || document.body.dataset.msgNoCandidates;
      list.append(empty);
    }
    empty.hidden = shown > 0 || list.querySelector('li[role=option]') === null;
  };
  const choose = (box, li) => {
    const { input, value } = parts(box);
    input.value = li.dataset.label || li.textContent.trim();
    value.value = li.dataset.value;
    setValid(box);
    close(box);
    // 다음 칸(예: 테이블 목록)이 이 값을 보고 다시 불러오게 알린다
    value.dispatchEvent(new Event('change', { bubbles: true }));
  };
  const move = (box, step) => {
    const { input, list } = parts(box);
    const items = options(list);
    if (items.length === 0) return;
    open(box);
    const current = items.findIndex((li) => li.getAttribute('aria-selected') === 'true');
    const next = items[(current + step + items.length) % items.length];
    items.forEach((li) => li.setAttribute('aria-selected', String(li === next)));
    if (!next.id) next.id = list.id + '-' + Math.random().toString(36).slice(2, 8);
    input.setAttribute('aria-activedescendant', next.id);
    next.scrollIntoView({ block: 'nearest' });
  };

  document.addEventListener('input', (event) => {
    const box = event.target.closest('[data-combobox]');
    if (!box || !event.target.matches('[data-combobox-input]')) return;
    parts(box).value.value = '';
    setValid(box);
    filter(box);
    open(box);
  });
  document.addEventListener('focusin', (event) => {
    const box = event.target.closest('[data-combobox]');
    if (box && event.target.matches('[data-combobox-input]') && parts(box).list.childElementCount > 0) {
      filter(box);
      open(box);
    }
  });
  document.addEventListener('focusout', (event) => {
    const box = event.target.closest('[data-combobox]');
    if (!box || !event.target.matches('[data-combobox-input]')) return;
    // 글자를 정확히 다 쳤으면 고른 것으로 본다
    const { input, value, list } = parts(box);
    if (!value.value && input.value) {
      const exact = [...list.querySelectorAll('li[role=option]')].find(
        (li) => (li.dataset.label || li.textContent.trim()) === input.value.trim(),
      );
      if (exact) choose(box, exact);
    }
    close(box);
  });
  document.addEventListener('keydown', (event) => {
    const box = event.target.closest('[data-combobox]');
    if (!box || !event.target.matches('[data-combobox-input]')) return;
    const { list } = parts(box);
    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      event.preventDefault();
      move(box, event.key === 'ArrowDown' ? 1 : -1);
    } else if (event.key === 'Enter' && !list.hidden) {
      // 짚은 후보가 없으면 보이는 첫 후보를 고른다. 고를 것이 있으면 Enter 가 폼을 보내지 않는다
      const active = list.querySelector('li[aria-selected=true]') || options(list).find((li) => li.getAttribute('aria-disabled') !== 'true');
      if (active) {
        event.preventDefault();
        choose(box, active);
      }
    } else if (event.key === 'Escape' && !list.hidden) {
      event.preventDefault();
      close(box);
    }
  });
  // 마우스로 고를 때 입력칸이 먼저 초점을 잃어 목록이 닫히지 않게 mousedown 에서 고른다
  document.addEventListener('mousedown', (event) => {
    const li = event.target.closest('[data-combobox-list] li[role=option]');
    if (!li || li.getAttribute('aria-disabled') === 'true') return;
    event.preventDefault();
    choose(li.closest('[data-combobox]'), li);
  });
  document.addEventListener('htmx:afterSwap', (event) => {
    const list = event.detail.target;
    if (!list.matches || !list.matches('[data-combobox-list]')) return;
    const box = list.closest('[data-combobox]');
    const { input, value } = parts(box);
    if (box.dataset.local !== undefined) {
      // 앞 칸이 바뀌어 목록을 새로 받았다 - 고른 값을 비운다
      input.value = '';
      value.value = '';
      setValid(box);
    }
    filter(box);
    if (document.activeElement === input) open(box);
  });
})();

// 추가형 목록([data-picklist]): 항목([data-pick-key])은 고르지 않은 것도 숨긴 채(입력 disabled) 그려 두고,
// 안의 combobox 에서 고르면 그 항목을 보이며 맨 끝으로, × ([data-pick-remove]) 를 누르면 숨기고 후보로 되돌린다.
// 모두 지우기([data-pick-clear])는 둘 이상 골랐을 때만 보인다.
// 폼으로 가는 순서는 화면 순서다(⠿ 로 바꾼 순서 포함).
(() => {
  const escapeKey = (key) => (window.CSS && CSS.escape ? CSS.escape(key) : key.replace(/"/g, '\\"'));
  const setEnabled = (item, enabled) =>
    item.querySelectorAll('input, select').forEach((el) => {
      el.disabled = !enabled;
    });
  const refreshEmpty = (picklist) => {
    const items = picklist.querySelector('[data-picklist-items]');
    const empty = picklist.querySelector('[data-picklist-empty]');
    const picked = items.querySelectorAll('[data-pick-key]:not([hidden])').length;
    if (empty) empty.hidden = picked > 0;
    const clear = picklist.querySelector('[data-pick-clear]');
    if (clear) clear.hidden = picked < 2;
  };

  document.addEventListener('change', (event) => {
    const value = event.target;
    const picklist = value.closest && value.closest('[data-picklist]');
    if (!picklist || !value.matches('[data-combobox-value]') || !value.value) return;
    const box = value.closest('[data-combobox]');
    const items = picklist.querySelector('[data-picklist-items]');
    const item = items.querySelector('[data-pick-key="' + escapeKey(value.value) + '"]');
    box.querySelector('[data-combobox-list] li[data-value="' + escapeKey(value.value) + '"]')?.remove();
    box.querySelector('[data-combobox-input]').value = '';
    value.value = '';
    if (!item) return;
    item.hidden = false;
    setEnabled(item, true);
    items.append(item);
    refreshEmpty(picklist);
    // 항목에 정할 것(select)이 있으면 그리로 옮긴다. 없으면 이어서 찾아 고를 수 있게 초점을 검색칸에 둔다(Enter · 마우스 모두 검색칸에 있다)
    item.querySelector('select')?.focus();
  });

  const remove = (picklist, item) => {
    item.hidden = true;
    setEnabled(item, false);
    // 후보 목록으로 되돌린다(_components/pickOption 과 같은 모양)
    const list = picklist.querySelector('[data-combobox-list]');
    const li = document.createElement('li');
    li.setAttribute('role', 'option');
    li.setAttribute('aria-selected', 'false');
    li.dataset.value = item.dataset.pickKey;
    li.dataset.label = item.dataset.pickLabel;
    li.textContent = item.dataset.pickLabel;
    if (item.dataset.pickSub) {
      const sub = document.createElement('span');
      sub.className = 'combobox-sub';
      sub.textContent = ' ' + item.dataset.pickSub;
      li.append(sub);
    }
    list.prepend(li);
  };

  document.addEventListener('click', (event) => {
    const button = event.target.closest('[data-pick-remove], [data-pick-clear]');
    const picklist = button && button.closest('[data-picklist]');
    if (!picklist) return;
    // 모두 지울 때는 뒤에서부터: 후보 맨 앞에 넣으므로 순서가 그대로 남는다
    const items = button.matches('[data-pick-clear]')
      ? [...picklist.querySelectorAll('[data-pick-key]:not([hidden])')].reverse()
      : [button.closest('[data-pick-key]')];
    items.forEach((item) => remove(picklist, item));
    refreshEmpty(picklist);
    picklist.querySelector('[data-combobox-input]')?.focus();
  });
})();

// 라이트 · 다크 테마([data-theme-toggle]). 고른 값은 이 브라우저에만 남긴다(저장이 막혀도 화면은 동작)
function syncThemeButtons() {
  const dark = document.documentElement.dataset.theme === 'dark';
  document.querySelectorAll('[data-theme-toggle]').forEach((button) => {
    button.setAttribute('aria-pressed', String(dark));
  });
}
document.addEventListener('click', (event) => {
  if (!event.target.closest('[data-theme-toggle]')) return;
  const next = document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark';
  document.documentElement.dataset.theme = next;
  try {
    localStorage.setItem(document.documentElement.dataset.themeKey || 'theme', next);
  } catch (e) {
    // 저장소를 못 쓰면 이번 화면에서만 바뀐다
  }
  syncThemeButtons();
});
syncThemeButtons();

// 도움말(_components/help): 설명이 뜰 때 오른쪽(화면 · 가로 스크롤 상자)으로 넘치면 왼쪽으로 펼친다(.help-end 와 같은 모양).
// 자리가 화면 폭 · 배치에 따라 달라져(오른쪽 끝 버튼, 줄의 마지막 입력칸) 화면마다 alignEnd 를 정할 수 없어서 뜰 때마다 잰다.
const placeHelp = (event) => {
  const help = event.target.closest?.('.help');
  if (!help || help.classList.contains('help-end')) return;
  const tip = help.querySelector('.help-tip');
  help.classList.remove('help-flip');
  const box = help.closest('.overflow-x-auto');
  const right = box ? box.getBoundingClientRect().right : document.documentElement.clientWidth;
  if (tip.getBoundingClientRect().right > right) help.classList.add('help-flip');
};
document.addEventListener('mouseover', placeHelp);
document.addEventListener('focusin', placeHelp);

// 모두 펼치기 · 접기(_components/allToggle): 하나라도 펼쳐져 있으면 모두 접고, 다 접혀 있으면 모두 펼친다.
// data-all-scope 가 있는 단추만(dynamiccrud2 사이드바의 data-all-toggle 은 그 화면 스크립트가 다룬다)
(() => {
  const buttons = [...document.querySelectorAll('[data-all-toggle][data-all-scope]')];
  if (buttons.length === 0) return;
  const items = (button) => [...button.closest(button.dataset.allScope).querySelectorAll(button.dataset.allItems)].filter((d) => !d.hidden);
  const sync = (button) => {
    const anyOpen = items(button).some((d) => d.open);
    button.toggleAttribute('data-all-closed', !anyOpen);
    const label = anyOpen ? button.dataset.labelCollapse : button.dataset.labelExpand;
    button.setAttribute('aria-label', label);
    button.title = label;
  };
  buttons.forEach((button) => {
    button.addEventListener('click', () => {
      const open = !items(button).some((d) => d.open);
      items(button).forEach((d) => (d.open = open));
      sync(button);
    });
    sync(button);
  });
  // details 의 toggle 은 버블링하지 않아 capture 로 받는다(하나씩 열고 닫거나 검색이 열어도 맞춘다)
  document.addEventListener('toggle', () => buttons.forEach(sync), true);
})();

// elements 안에서 query(소문자)와 같은 글자를 굵게(<b data-hit>) 감싼다. root 안의 앞선 굵은 표시는 먼저 푼다
function boldMatches(root, elements, query) {
  root.querySelectorAll('b[data-hit]').forEach((b) => {
    const parent = b.parentNode;
    b.replaceWith(...b.childNodes);
    parent.normalize();
  });
  if (query === '') return;
  elements.forEach((element) => {
    const walker = document.createTreeWalker(element, NodeFilter.SHOW_TEXT);
    const texts = [];
    while (walker.nextNode()) texts.push(walker.currentNode);
    texts.forEach((text) => {
      for (let at; (at = text.data.toLowerCase().indexOf(query)) >= 0; ) {
        const hit = text.splitText(at);
        text = hit.splitText(query.length);
        const b = document.createElement('b');
        b.dataset.hit = '';
        hit.replaceWith(b);
        b.append(hit);
      }
    });
  });
}

// 값을 주소의 name 에 남긴다(빈 값이면 뺀다). 방문 기록은 늘리지 않는다
function keepInUrl(name, value) {
  const url = new URL(location.href);
  if (value === '') url.searchParams.delete(name);
  else url.searchParams.set(name, value);
  history.replaceState(history.state, '', url);
}

// 표 줄 검색(data-row-filter="표 고르개"): 칸 글자에 검색어가 있는 줄만 보이고, 남은 줄 수 · 없음 안내를 맞춘다.
// 맞은 글자는 굵게 하고, 접힌 <details> 안에 있으면 펼친다(검색어를 지우면 다시 접는다).
// data-row-query="이름" 을 달면 검색어를 주소의 그 이름에 남겨, 새로고침하거나 주소로 열어도 같은 결과가 나온다.
// 건수 문구는 검색칸의 data-row-count-all("{n}건") · data-row-count-some("{shown}건 (전체 {n}건 중)")
document.querySelectorAll('[data-row-filter]').forEach((input) => {
  const table = document.querySelector(input.dataset.rowFilter);
  const rows = [...table.querySelectorAll('tbody tr[data-row]')];
  const count = document.querySelector(`[data-row-count="${input.dataset.rowFilter}"]`);
  const empty = table.querySelector('[data-row-empty]');
  const apply = () => {
    const query = input.value.trim().toLowerCase();
    rows.forEach((row) => (row.hidden = query !== '' && !row.textContent.toLowerCase().includes(query)));
    const shown = rows.filter((row) => !row.hidden).length;
    const text = (template) => (template || '{shown}/{n}').replace('{n}', rows.length).replace('{shown}', shown);
    if (count) count.textContent = rows.length === 0 ? '' : text(query === '' ? input.dataset.rowCountAll : input.dataset.rowCountSome);
    if (empty) empty.hidden = rows.length === 0 || shown > 0;
  };
  const search = () => {
    apply();
    boldMatches(table, rows.filter((row) => !row.hidden), input.value.trim().toLowerCase());
    table.querySelectorAll('tr[data-row] details').forEach((details) => {
      details.open = details.querySelector(':scope > :not(summary) b[data-hit], :scope > b[data-hit]') !== null;
    });
  };
  const name = input.dataset.rowQuery;
  input.addEventListener('input', () => {
    search();
    if (name) keepInUrl(name, input.value.trim());
  });
  const saved = name && new URLSearchParams(location.search).get(name);
  if (saved) {
    input.value = saved;
    search();
  } else apply();
});
