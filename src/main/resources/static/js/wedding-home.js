/* Progressive decoration only. Links, navigation and FAQs work without this file. */
(() => {
    const page = document.querySelector('.wedding-home');
    if (!page || !('IntersectionObserver' in window)) return;
    const motion = window.matchMedia('(prefers-reduced-motion: reduce)');
    if (motion.matches || document.body.dataset.reducedMotion === 'true') return;
    const observer = new IntersectionObserver(entries => {
        for (const entry of entries) {
            if (entry.isIntersecting) {
                entry.target.classList.add('w-in-view');
                observer.unobserve(entry.target);
            }
        }
    }, { threshold: 0.12 });
    page.querySelectorAll('[data-w-reveal]').forEach(card => observer.observe(card));
    motion.addEventListener('change', event => {
        if (event.matches) {
            observer.disconnect();
            page.querySelectorAll('.w-in-view').forEach(card => card.classList.remove('w-in-view'));
        }
    });
})();
