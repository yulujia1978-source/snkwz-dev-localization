const toggle = document.querySelector('#trip-toggle');
toggle.addEventListener('click', () => {
  const saved = toggle.getAttribute('aria-pressed') !== 'true';
  toggle.setAttribute('aria-pressed', String(saved));
  toggle.textContent = saved ? 'Itinerary saved' : 'Save itinerary';
});
