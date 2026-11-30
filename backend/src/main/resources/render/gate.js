// Render gate (QUALITY-GATES §4): runs inside the page after fonts load. Returns problems; empty means pass.
(format) => {
  const problems = [];
  // a face that failed to load means the browser fell back to a system font
  document.fonts.forEach((f) => { if (f.status === 'error') problems.push({ code: 'FONT_MISSING', detail: f.family }); });
  const families = new Set();
  document.fonts.forEach((f) => { if (f.status === 'loaded') families.add(f.family.replace(/"/g, '')); });
  // no face loaded at all means the font stylesheet itself is missing (a logo-only page loads just one face)
  if (families.size === 0) problems.push({ code: 'FONT_MISSING', detail: 'no font loaded' });
  const W = document.body.clientWidth, H = document.body.clientHeight;
  for (const el of document.querySelectorAll('.t')) {
    if (el.offsetParent === null || getComputedStyle(el).visibility === 'hidden') continue;
    const r = el.getBoundingClientRect();
    const label = (el.textContent || '').trim().slice(0, 30);
    const size = parseFloat(getComputedStyle(el).fontSize);
    if (size < 24) problems.push({ code: 'TEXT_TOO_SMALL', detail: `${label} ${size}px` });
    if (el.scrollWidth > el.clientWidth + 2) problems.push({ code: 'TEXT_OVERFLOW', detail: label });
    if (r.left < 0 || r.top < 0 || r.right > W + 1 || r.bottom > H + 1) problems.push({ code: 'TEXT_OUTSIDE', detail: label });
  }
  // boxes that clip their content
  for (const box of document.querySelectorAll('.box')) {
    if (box.scrollHeight > box.clientHeight + 2) problems.push({ code: 'BOX_OVERFLOW', detail: box.className });
  }
  return problems;
}
