// The views. The address has the place (#a-… is an item, #n-… a sentence, #g-… a definition): so a
// link can go from one view to another, and Back returns. Each view gets the place first, to open it or to mark it.
{
  const go = () => {
    const place = document.getElementById(location.hash.slice(1)) ?? document.getElementById('spec');
    const view = place.closest('main > div');
    for (const e of document.querySelectorAll('[data-in]')) e.hidden = e.dataset.in !== view.id;
    for (const a of document.querySelectorAll('nav a')) a.toggleAttribute('aria-current', a.hash === '#' + view.id);
    if (view.id === 'glossaries') {
      const part = place.closest('section') ?? view.querySelector('section');
      for (const section of view.children) section.hidden = section !== part;
      for (const a of document.querySelectorAll('#glossary-parts a')) a.toggleAttribute('aria-current', a.hash === '#' + part.id);
    }
    dispatchEvent(new CustomEvent('place', { detail: place }));
    // The view Spec scrolls to a sentence itself, together with its sources.
    if (place === view || place.matches('#glossaries > section')) scrollTo(0, 0); else if (!place.matches('.sentence')) place.scrollIntoView();
  };
  // A glossary fills the window below the header of the page.
  const header = document.querySelector('header');
  const measure = () => document.documentElement.style.setProperty('--header', `${header.offsetHeight}px`);
  new ResizeObserver(measure).observe(header);
  addEventListener('hashchange', go);
  measure();
  go();
}
