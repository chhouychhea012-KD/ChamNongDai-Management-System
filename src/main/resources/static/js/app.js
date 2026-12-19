document.querySelectorAll('.sidebar a,.event-tabs a,.top-links > a').forEach(a => {
    if (a.pathname === location.pathname) {
        a.classList.add('active');
        a.setAttribute('aria-current', 'page');
        // Reveal a nested current destination without requiring JavaScript to navigate.
        const group = a.closest('.event-menu');
        if (group) group.querySelector('summary').classList.add('active');
    }
});
const navigationToggle = document.querySelector('[data-navigation-toggle]');
if (navigationToggle) {
    const smallScreen = window.matchMedia('(max-width: 850px)');
    const syncNavigation = () => {
        document.body.classList.remove('navigation-open');
        navigationToggle.setAttribute('aria-expanded', String(!smallScreen.matches));
    };
    document.body.classList.add('navigation-ready');
    navigationToggle.hidden = false;
    syncNavigation();
    smallScreen.addEventListener('change', syncNavigation);
    navigationToggle.addEventListener('click', () => {
        const open = document.body.classList.toggle('navigation-open');
        navigationToggle.setAttribute('aria-expanded', String(open));
    });
    document.addEventListener('keydown', event => {
        if (event.key === 'Escape' && document.body.classList.contains('navigation-open')) {
            syncNavigation();
            navigationToggle.focus();
        }
    });
}
document.querySelectorAll('.event-menu').forEach(menu => {
    menu.addEventListener('toggle', () => {
        if (menu.open) document.querySelectorAll('.event-menu').forEach(other => {
            if (other !== menu) other.open = false;
        });
    });
    menu.addEventListener('keydown', event => {
        if (event.key === 'Escape') { menu.open = false; menu.querySelector('summary').focus(); }
    });
});
document.querySelectorAll('.table-responsive').forEach(region => {
    if (!region.hasAttribute('tabindex')) region.tabIndex = 0;
    if (!region.hasAttribute('role')) region.setAttribute('role', 'region');
    if (!region.hasAttribute('aria-label') && !region.hasAttribute('aria-labelledby')) {
        const heading = region.closest('.panel')?.querySelector('h2,h3');
        region.setAttribute('aria-label', heading?.textContent.trim() || document.title);
    }
});
document.querySelectorAll('[data-print]').forEach(b => b.addEventListener('click', () => window.print()));
const estimate = document.querySelector('#estimate');
if (estimate) {
    const form = estimate.closest('form');
    const rows = form.querySelector('#extra-payment-lines');
    const addLine = form.querySelector('#add-payment-line');
    const template = form.querySelector('#extra-payment-template');
    const syncRow = row => {
        const currency = row.querySelector('[name=lineCurrency]').value;
        const account = row.querySelector('[name=lineAccount]');
        for (const option of account.options) {
            option.hidden = Boolean(option.dataset.currency && option.dataset.currency !== currency);
            option.disabled = option.hidden;
        }
        if (account.selectedOptions[0]?.disabled) account.value = '';
        const amount = row.querySelector('[name=lineAmount]');
        amount.step = currency === 'KHR' ? '1' : '0.01';
        amount.min = amount.step;
    };
    const renderPreview = () => {
        let equivalent = 0;
        for (const [currency, decimals] of [['Usd', 2], ['Khr', 0]]) {
            let total = 0;
            for (const method of ['cash', 'digital']) {
                const field = method + currency;
                let amount = Number(form.elements[field].value) || 0;
                if (method === 'digital') {
                    for (const row of rows.querySelectorAll('[data-payment-line]')) {
                        if (row.querySelector('[name=lineCurrency]').value === currency.toUpperCase())
                            amount += Number(row.querySelector('[name=lineAmount]').value) || 0;
                    }
                }
                document.getElementById('preview-' + field).textContent = amount.toFixed(decimals);
                total += amount;
            }
            document.getElementById('preview-total' + currency).textContent = total.toFixed(decimals);
            equivalent += currency === 'Usd' ? total : total / Number(estimate.dataset.fx);
        }
        estimate.textContent = '$' + equivalent.toFixed(2);
        if (addLine) {
            const baseCount = ['digitalUsd', 'digitalKhr'].filter(key => Number(form.elements[key].value) > 0).length;
            addLine.disabled = rows.childElementCount + baseCount >= 10;
        }
    };
    rows.querySelectorAll('[data-payment-line]').forEach(syncRow);
    addLine?.addEventListener('click', () => {
        rows.append(template.content.cloneNode(true));
        syncRow(rows.lastElementChild);
        rows.lastElementChild.querySelector('select').focus();
        renderPreview();
    });
    rows.addEventListener('click', event => {
        const button = event.target.closest('[data-remove-line]');
        if (button) { button.closest('[data-payment-line]').remove(); renderPreview(); }
    });
    rows.addEventListener('change', event => {
        if (event.target.name === 'lineCurrency') {
            syncRow(event.target.closest('[data-payment-line]'));
            renderPreview();
        }
    });
    form.addEventListener('input', renderPreview);
    renderPreview();
}
document.querySelectorAll('form[data-capture-form]').forEach(form => {
    let pending;
    let sending = false;
    const status = form.querySelector('[data-capture-status]');
    form.addEventListener('submit', async event => {
        event.preventDefault();
        if (sending) return;
        sending = true;
        const button = event.submitter;
        if (!pending) {
            pending = new URLSearchParams(new FormData(form, button));
            // Keep the exact request body for an uncertain outcome, including repeated payment lines and the original key.
            for (const input of form.querySelectorAll('input:not([type=hidden]), select, textarea, button[type=button]'))
                input.disabled = true;
        }
        form.setAttribute('aria-busy', 'true');
        status.textContent = document.body.dataset.saving;
        const cancel = new AbortController();
        const timeout = setTimeout(() => cancel.abort(), 30000);
        try {
            const response = await fetch(form.action, {
                method: 'POST', body: pending, credentials: 'same-origin',
                headers: { 'X-Capture-Navigation': '1' }, signal: cancel.signal
            });
            const location = response.headers.get('X-Capture-Location');
            if (response.status === 204 && location) {
                const destination = new URL(location, window.location.href);
                if (destination.origin === window.location.origin) {
                    window.location.assign(destination.href);
                    return;
                }
            }
            status.textContent = response.status === 403 || response.redirected ? form.dataset.session : form.dataset.retry;
        } catch {
            status.textContent = form.dataset.retry;
        } finally {
            clearTimeout(timeout);
            sending = false;
            form.removeAttribute('aria-busy');
        }
    });
});

document.querySelectorAll('form[data-single-submit]').forEach(form => {
    form.addEventListener('submit', event => {
        if (form.dataset.submitting === 'true') {
            event.preventDefault();
            return;
        }
        form.dataset.submitting = 'true';
        const button = event.submitter;
        if (button) {
            button.setAttribute('aria-disabled', 'true');
            button.textContent = document.body.dataset.saving;
        }
    });
});

document.querySelectorAll('form[data-confirm]').forEach(form => {
    form.addEventListener('submit', event => {
        if (!window.confirm(form.dataset.confirm)) event.preventDefault();
    });
});

document.querySelectorAll('[data-password-toggle]').forEach(button => {
    const input = document.getElementById(button.dataset.passwordToggle);
    if (!input) return;
    button.addEventListener('click', () => {
        const visible = input.type === 'text';
        input.type = visible ? 'password' : 'text';
        button.setAttribute('aria-pressed', String(!visible));
    });
});


document.getElementById('copy-invitation')?.addEventListener('click', async event => {
    const link = document.getElementById('issued-invitation');
    const button = event.currentTarget;
    try {
        await navigator.clipboard.writeText(link.href);
        document.getElementById('copy-status').textContent = button.dataset.copied;
    } catch {
        const field = document.createElement('input');
        field.value = link.href;
        field.readOnly = true;
        field.setAttribute('aria-label', button.textContent.trim());
        button.replaceWith(field);
        field.select();
    }
});
