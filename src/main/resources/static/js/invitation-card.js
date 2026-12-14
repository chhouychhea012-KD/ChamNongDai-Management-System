document.getElementById('download-card')?.addEventListener('click', () => {
    const card = document.implementation.createHTMLDocument(document.title);
    card.documentElement.lang = document.documentElement.lang;
    const meta = card.createElement('meta');
    meta.setAttribute('charset', 'utf-8');
    card.head.prepend(meta);
    const style = card.createElement('style');
    const palette = { PLUM: '#773d67', FOREST: '#315c49', INDIGO: '#3e487a' };
    const color = palette[document.body.dataset.accent] || (document.body.classList.contains('garden') ? '#315c49' : '#773d67');
    style.textContent = 'body{max-width:36rem;margin:3rem auto;padding:1.5rem;font:1.15rem/1.7 serif;border-top:5px solid ' + color +
        '}h1{line-height:1.2}dt{font-weight:bold}dd{margin:0}p{white-space:pre-line}@page{size:A5;margin:15mm}';
    card.head.append(style);
    for (const source of document.querySelectorAll('main > .brand, main > h1, main > .hosts, main > .salutation, main > .message, main > dl')) {
        card.body.append(card.importNode(source, true));
    }
    const file = URL.createObjectURL(new Blob(['<!doctype html>', card.documentElement.outerHTML], { type: 'text/html;charset=utf-8' }));
    const link = document.createElement('a');
    link.href = file;
    link.download = 'invitation.html';
    link.click();
    setTimeout(() => URL.revokeObjectURL(file), 5000);
});
