// The links of the page: a sentence has the ids of its sources (data-src) and of the statements it was
// written from (data-t); a passage has the ids of its sources; a statement has its id.
(() => {
  const all = (root, selector) => [...root.querySelectorAll(selector)];
  const list = (el, key) => (el.dataset[key] || '').split(' ').filter(Boolean);
  const shared = (a, b) => a.some(x => b.includes(x));
  const name = id => document.querySelector(`#source-names [data-id="${CSS.escape(id)}"]`)?.textContent ?? id;
  const explanation = term => document.querySelector(`#modeling-glossary [data-id="${CSS.escape(term)}"]`).textContent;
  const view = document.getElementById('spec');
  const bar = document.getElementById('bar');
  let kept = null;      // what a click keeps lit
  let example = false;  // kept by the page, not by the reader: the first movement releases it
  let over = null;
  const margin = 60;    // between the top of a box and the element that it scrolls to

  const turtleMode = () => view.classList.contains('turtle-mode');
  const isSentence = el => el.classList.contains('sentence');
  // Only in Spec: a definition of a glossary has all that it is about beside it.
  const item = target => target.closest?.(':is(#spec, #acceptance) :is(.generated .sentence, .docs [data-src], .turtle [data-t])') ?? null;

  // What an item is linked to, on the other side of its requirement. A sentence that uses a part of a
  // statement uses the statement.
  function linked(el) {
    const pair = el.closest('.pair');
    if (isSentence(el)) return turtleMode()
      ? all(pair, '.turtle [data-t]').filter(e => list(el, 't').includes(e.dataset.t))
      : all(pair, '.docs [data-src]').filter(e => shared(list(e, 'src'), list(el, 'src')));
    const statements = [el, ...all(el, '[data-t]')].map(e => e.dataset.t);
    return all(pair, '.generated .sentence').filter(s => el.closest('.turtle')
      ? shared(list(s, 't'), statements)
      : shared(list(s, 'src'), list(el, 'src')));
  }
  // The part of the window between the header and the bar, and the part of it that shows a box.
  function shownPart(box) {
    const { top, bottom } = box.getBoundingClientRect(), page = shownPage();
    return { top: Math.max(top, page.top), bottom: Math.min(bottom, page.bottom) };
  }
  function shownPage() {
    return { top: document.querySelector('header').getBoundingClientRect().bottom, bottom: bar.hidden ? innerHeight : bar.getBoundingClientRect().top };
  }
  const isIn = (el, { top, bottom }) => {
    const place = el.getBoundingClientRect();
    return place.top >= top && (place.bottom <= bottom || (place.top <= top + margin && place.top + margin / 2 <= bottom));
  };
  function reveal(el, movePage) {
    if (!isIn(el, shownPart(el.closest('.left, .generated')))) scrollTo(el, movePage);
  }
  // The box scrolls first. The page scrolls only if the box cannot show the element in the window, and
  // only after a click: the page must not move below a pointer that only passes.
  function scrollTo(el, movePage) {
    const box = el.closest('.left, .generated'), part = shownPart(box);
    const top = part.bottom - part.top > 2 * margin ? part.top : box.getBoundingClientRect().top;
    box.scrollBy({ top: el.getBoundingClientRect().top - top - margin, behavior: 'instant' });
    const place = el.getBoundingClientRect(), page = shownPage();
    if (movePage && !isIn(el, page)) window.scrollBy({ top: Math.min(place.top - page.top - margin, Math.max(place.bottom - page.bottom, 0) + 10), behavior: 'instant' });
  }
  function clear() { all(document, '.hit').forEach(e => e.classList.remove('hit')); }
  function light(el, movePage) {
    clear();
    const hits = linked(el);
    [el, ...hits].forEach(e => e.classList.add('hit'));
    if (hits.length) reveal(hits[0], movePage);
  }
  function release() {
    kept?.classList.remove('kept');
    kept = null;
    example = false;
    bar.hidden = true;
    clear();
  }
  function keep(el, movePage) {
    release();
    kept = el;
    el.classList.add('kept');
    showBar(el, linked(el));
    reveal(el, movePage);
    light(el, movePage);
  }
  function showBar(el, hits) {
    bar.replaceChildren();
    const plural = (n, noun) => `${n} ${noun}${n === 1 ? '' : 's'}`;
    if (isSentence(el)) {
      const sources = list(el, 'src');
      bar.append(sources.length ? `This sentence has ${plural(sources.length, 'source')}: ` : 'This sentence has no source of its own. ');
      sources.forEach(id => bar.append(button(name(id), () => jump(el, id))));
    } else {
      const what = el.closest('.turtle') ? 'statement' : 'passage';
      bar.append(hits.length ? `This ${what} is used by ${plural(hits.length, 'sentence')}. ` : `No sentence of this requirement uses this ${what}. `);
    }
    bar.append(button('Release', release));
    if (el.closest('.turtle')) bar.append(explanations(el));
    bar.hidden = false;
  }
  // The terms of a statement, without those of the statements inside it.
  function explanations(statement) {
    const terms = all(statement, '.modeling-term').filter(e => e.closest('[data-t]') === statement).map(e => e.dataset.term);
    const items = [...new Set(terms)].map(term => {
      const item = document.createElement('li'), name = document.createElement('code');
      name.textContent = term;
      item.append(name, ' ', explanation(term));
      return item;
    });
    const ul = document.createElement('ul');
    ul.className = 'explained';
    ul.append(...items);
    return ul;
  }
  function button(text, action) {
    const b = document.createElement('button');
    b.textContent = text;
    b.addEventListener('click', action);
    return b;
  }
  function jump(sentence, id) {
    mode('docs');
    const passage = all(sentence.closest('.pair'), '.docs [data-src]').find(e => list(e, 'src').includes(id));
    if (!passage) return;
    scrollTo(passage, true);
  }
  function mode(value) {
    if (turtleMode() === (value === 'turtle')) return;
    view.classList.toggle('turtle-mode', value === 'turtle');
    all(document, '[data-mode]').forEach(b => b.classList.toggle('active', b.dataset.mode === value));
    // A kept passage or statement is on the side that is now hidden.
    if (kept && !isSentence(kept)) release();
    else if (kept) light(kept, true); else clear();
  }

  document.addEventListener('mouseover', e => {
    const el = item(e.target);
    if (el === over) return;
    over = el;
    if (kept && !(example && el)) return;
    if (kept) release();
    if (el) light(el); else clear();
  });
  document.addEventListener('click', e => {
    const el = item(e.target);
    if (!el || e.target.closest('a, button')) return;
    if (el === kept) release(); else keep(el, true);
  });
  document.addEventListener('keydown', e => { if (e.key === 'Escape') release(); });
  all(document, '[data-mode]').forEach(b => b.addEventListener('click', () => mode(b.dataset.mode)));

  all(view, '[data-term]').forEach(e => { e.title = explanation(e.dataset.term); });

  // A link to a sentence shows its sources. The first time without one, the view shows an example: the
  // first sentence that comes from a passage in a whole document.
  let shown = false;
  addEventListener('place', ({ detail: place }) => {
    bar.hidden = !kept || !view.contains(place);
    if (!view.contains(place)) return;
    if (isSentence(place)) { place.scrollIntoView({ block: 'center' }); keep(place, true); }
    else if (!shown) {
      const sentences = all(view, '.generated .sentence');
      const first = sentences.find(s => linked(s).some(e => e.tagName !== 'BLOCKQUOTE')) ?? sentences.find(s => linked(s).length);
      if (first) { keep(first, false); example = true; }
    }
    shown = true;
  });
})();
