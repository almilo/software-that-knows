// The answers: those of the file (data-answer of each item) and, over them, the new ones, which this
// browser keeps until they are in the file. An answer holds for the content that the person saw.
{
  // The states of an item, in the sequence of the process: name, meaning, who has the next step.
  const states = {
    open: ['Awaiting review', 'The item has no review result.', 'Reviewer'],
    question: ['Awaiting answer', 'The reviewer asked a question. The decision needs the answer.', 'Project team'],
    change: ['Awaiting change', 'The reviewer requested a change. The application does not have it yet.', 'Project team'],
    replied: ['Reply received', 'The project team answered the question, or explained why the change was not made. The reviewer can now decide.', 'Reviewer'],
    changed: ['Changed after review', 'The text, the rules or the results of the examples are not those that were reviewed. The earlier result does not apply to the new content.', 'Reviewer'],
    confirm: ['Confirmed', 'The reviewer confirmed that the item is correct, for exactly this content.', 'None'],
  };
  const results = { confirm: 'Confirmed', question: 'Question', change: 'Change requested' };

  const $ = id => document.getElementById(id);
  const key = 'acceptance Acceptance: ' + document.querySelector('h1').textContent;
  const items = [...document.querySelectorAll('.item')];
  let filter = null;
  let mine = {};
  try { mine = JSON.parse(localStorage.getItem(key)) ?? {}; } catch { }
  const keep = () => { try { localStorage.setItem(key, JSON.stringify(mine)); } catch { } };

  const filed = d => d.answer && { answer: d.answer, text: d.text, by: d.by, on: d.on, seen: d.seen, reply: d.reply };
  const answerOf = item => mine[item.dataset.item] ?? filed(item.dataset);
  function state(item) {
    const answer = answerOf(item);
    if (!answer) return 'open';
    if (answer.seen !== item.dataset.now) return 'changed';
    return answer.reply && answer.answer !== 'confirm' ? 'replied' : answer.answer;
  }
  const needsReview = item => states[state(item)][2] === 'Reviewer';

  function element(tag, properties, ...children) {
    const e = Object.assign(document.createElement(tag), properties);
    e.append(...children);
    return e;
  }

  function badge(e, state) {
    e.dataset.state = state;
    e.textContent = (e.dataset.name ? e.dataset.name + ': ' : '') + states[state][0];
    return e;
  }

  for (const item of items) {
    const text = element('textarea', { ariaLabel: 'Text of the review result', placeholder: 'Reason for the confirmation (optional), question, or requested change' });
    const give = answer => {
      const now = new Date();
      const on = [now.getFullYear(), now.getMonth() + 1, now.getDate()].map(n => String(n).padStart(2, '0')).join('-');
      mine[item.dataset.item] = { answer, text: text.value.trim(), by: $('by').value.trim(), on, seen: item.dataset.now };
      keep();
      text.value = '';
      item.open = false;
      draw();
      const next = [...items.slice(items.indexOf(item)), ...items].find(i => needsReview(i) && !i.hidden);
      if (next) { next.open = true; next.scrollIntoView(); next.querySelector('summary').focus({ preventScroll: true }); }
    };
    const button = (answer, label, required) => element('button', { textContent: label, className: answer === 'confirm' ? 'active' : '', onclick() {
      if (required && !text.value.trim()) { text.placeholder = required; text.focus(); } else give(answer);
    } });
    const remove = element('button', { textContent: 'Remove the new result', className: 'remove', onclick() {
      delete mine[item.dataset.item];
      keep();
      draw();
    } });
    item.querySelector('.content').append(element('div', { className: 'review' }, element('div', { className: 'given' }),
      element('p', {}, 'Is this item correct for the domain?'), text, element('div', { className: 'buttons' },
        button('confirm', 'Confirm'), button('question', 'Ask a question', 'A question needs a text: which information is missing for the decision?'),
        button('change', 'Request a change', 'A change request needs a text: what is the correct behavior?'), remove)));
  }

  $('states').append(element('tr', {}, ...['State', 'Meaning', 'Next step'].map(t => element('th', { textContent: t }))),
    ...Object.entries(states).map(([name, [label, meaning, who]]) => element('tr', {},
      element('td', {}, badge(element('span', { className: 'status' }), name)), element('td', { textContent: meaning }), element('td', { textContent: who }))));
  const filters = [[null, 'All'], ...Object.entries(states).map(([name, [label]]) => [name, label])].map(([name, label]) => {
    const b = element('button', { onclick() { filter = name; draw(); scrollTo(0, 0); } });
    return { b, name, label };
  });
  $('filters').append(...filters.map(f => f.b));

  function draw() {
    const count = name => name ? items.filter(i => state(i) === name).length : items.length;
    for (const { b, name, label } of filters) {
      b.textContent = `${label} (${count(name)})`;
      b.className = name === filter ? 'active' : '';
      b.ariaPressed = name === filter;
      b.hidden = name !== null && name !== filter && !count(name);
    }
    for (const item of items) {
      const answer = answerOf(item), now = state(item);
      item.hidden = filter !== null && now !== filter;
      badge(item.querySelector('.status'), now);
      item.querySelector('.given').replaceChildren(...(answer ? [
        element('p', {}, element('b', {}, 'Last result: '), [results[answer.answer], answer.by && 'by ' + answer.by, answer.on].filter(Boolean).join(', '),
          answer.text ? '. ' + answer.text : ''),
        ...(answer.reply ? [element('p', {}, element('b', {}, 'Reply: '), answer.reply)] : [])] : []));
      item.querySelector('.remove').hidden = !mine[item.dataset.item];
    }
    $('progress').textContent = `${count('confirm')} of ${items.length} items confirmed`;
    document.querySelector('#done i').style.width = 100 * count('confirm') / items.length + '%';
    for (const section of document.querySelectorAll('#acceptance section:not(#send)')) {
      const all = [...section.querySelectorAll('.item')];
      section.querySelector('h2 small').textContent = `${all.filter(i => state(i) === 'confirm').length} of ${all.length} confirmed`;
      section.hidden = all.every(i => i.hidden);
    }
    // The views Spec and Glossaries: the state of each requirement, and of each decision that a sentence comes from.
    for (const e of document.querySelectorAll('#spec a.status, #glossaries a.status')) badge(e, state($(e.hash.slice(1))));
    const notConfirmed = document.querySelectorAll('#spec .sentence:has(.status:not([data-state=confirm]))').length;
    $('basis').textContent = `Not confirmed: ${notConfirmed} sentence${notConfirmed === 1 ? '' : 's'}`;
    $('none').hidden = items.some(i => !i.hidden);
    $('answers').textContent = turtle();
    $('save').href = URL.createObjectURL(new Blob([turtle()], { type: 'text/turtle' }));
  }

  // All answers, as the file beside the model. A JSON string is also a string of Turtle.
  function turtle() {
    const all = new Map([...document.querySelectorAll('.item, .elsewhere')].map(item => [item.dataset.item, answerOf(item)]).concat(Object.entries(mine)));
    const given = [...all].filter(([, a]) => a).map(([about, a]) => {
      const text = (property, value) => value ? ` ;\n  ${property} ${JSON.stringify(value)}` : '';
      return `[] a app:Answer ; app:about <${about}> ; app:answer "${a.answer}"` + text('rdfs:comment', a.text) + text('app:reply', a.reply)
        + text('app:by', a.by) + ` ;\n  app:on "${a.on}"^^xsd:date ; app:seen "${a.seen}" .\n`;
    });
    return '# The answers of the acceptance page, one for each requirement or decision.\n\n'
      + '@prefix app: <https://example.org/app#> .\n@prefix rdfs: <http://www.w3.org/2000/01/rdf-schema#> .\n'
      + '@prefix xsd: <http://www.w3.org/2001/XMLSchema#> .\n\n' + given.join('\n');
  }

  try { $('by').value = localStorage.getItem('acceptance by') ?? ''; } catch { }
  $('by').addEventListener('input', () => { try { localStorage.setItem('acceptance by', $('by').value); } catch { } });
  $('copy').addEventListener('click', async () => {
    try { await navigator.clipboard.writeText(turtle()); $('copy').textContent = 'Copied'; }
    catch { $('answers').parentElement.open = true; getSelection().selectAllChildren($('answers')); $('copy').textContent = 'Selected: copy with the keyboard'; }
    setTimeout(() => $('copy').textContent = 'Copy the results', 3000);
  });
  $('save').hidden = location.protocol !== 'file:';
  // A link to an item opens it. The first time without one, the first item that needs a review is open.
  let shown = false;
  addEventListener('place', ({ detail: place }) => {
    if (!$('acceptance').contains(place)) return;
    if (place.matches('.item')) {
      if (place.hidden) { filter = null; draw(); }
      place.open = true;
    } else if (!shown) {
      const first = items.find(needsReview);
      if (first) first.open = true;
    }
    shown = true;
  });
  draw();
}
