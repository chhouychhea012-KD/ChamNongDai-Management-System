/* Server-rendered data; no parallel client data store or financial calculations. */
(() => {
    const page = document.querySelector('.super-dashboard');
    if (!page) return;
    const collapse = document.querySelector('[data-admin-collapse]');
    if (collapse) {
        collapse.hidden = false;
        collapse.addEventListener('click', () => {
            const compact = document.body.classList.toggle('sa-compact');
            collapse.setAttribute('aria-expanded', String(!compact));
        });
    }
    const profile = document.querySelector('.sa-profile');
    document.addEventListener('keydown', event => {
        if (event.key === 'Escape' && profile?.open) {
            profile.open = false;
            profile.querySelector('summary').focus();
        }
    });
    document.addEventListener('click', event => {
        if (profile?.open && !profile.contains(event.target)) profile.open = false;
    });
    document.querySelector('[data-admin-refresh]')?.addEventListener('click', event => {
        if (event.ctrlKey || event.metaKey || event.shiftKey || event.altKey || event.button !== 0) return;
        const status = page.querySelector('[data-admin-status]');
        if (status) status.textContent = status.dataset.loading;
        page.setAttribute('aria-busy', 'true');
    });
    window.addEventListener('pageshow', () => page.removeAttribute('aria-busy'));
})();
