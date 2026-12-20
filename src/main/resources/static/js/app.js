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
document.querySelectorAll('[data-countdown]').forEach(element => {
    const target = new Date(element.dataset.countdown + 'T00:00:00');
    if (Number.isNaN(target.getTime())) return;
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    const days = Math.round((target - today) / 86400000);
    if (days > 1) element.textContent = days + ' ' + element.dataset.labelDays;
    else if (days === 1) element.textContent = '1 ' + element.dataset.labelDay;
    else if (days === 0) element.textContent = element.dataset.labelToday;
});
(() => {
    const form = document.querySelector('form[data-memory-upload]');
    if (form) {
        const input = form.querySelector('input[type=file]');
        const caption = form.querySelector('input[name=caption]');
        const status = form.querySelector('.memory-status');
        const progress = form.querySelector('.memory-progress');
        const button = form.querySelector('.memory-submit');
        const selected = form.querySelector('.memory-selected');
        const selectedImage = form.querySelector('.memory-selected-image');
        const selectedName = form.querySelector('.memory-selected-name');
        const allowed = ['image/jpeg', 'image/png', 'video/mp4', 'video/webm'];
        const say = (text, error) => {
            status.textContent = text || '';
            status.classList.toggle('is-error', Boolean(error));
        };
        const reset = () => {
            selected.hidden = true;
            selectedImage.hidden = true;
            selectedImage.removeAttribute('src');
            selectedName.textContent = '';
        };
        input.addEventListener('change', () => {
            say('');
            reset();
            const file = input.files[0];
            if (!file) return;
            if (!allowed.includes(file.type)) {
                input.value = '';
                say(form.dataset.errorType, true);
                return;
            }
            if (file.size > Number(form.dataset.maxBytes)) {
                input.value = '';
                say(form.dataset.errorSize, true);
                return;
            }
            selected.hidden = false;
            selectedName.textContent = file.name + ' · ' + (file.size / 1048576).toFixed(1) + ' MB';
            if (!caption.value.trim()) caption.value = file.name.replace(/\.[^.]+$/, '').slice(0, 160);
            if (file.type.startsWith('image/') && file.size <= 8388608) {
                const reader = new FileReader();
                reader.onload = () => {
                    selectedImage.src = reader.result;
                    selectedImage.hidden = false;
                };
                reader.readAsDataURL(file);
            }
        });
        form.addEventListener('submit', event => {
            if (!window.XMLHttpRequest || !window.FormData) return;
            event.preventDefault();
            if (form.dataset.busy === 'true') return;
            if (!form.reportValidity()) return;
            form.dataset.busy = 'true';
            button.disabled = true;
            progress.hidden = false;
            progress.value = 0;
            say(form.dataset.uploading);
            const request = new XMLHttpRequest();
            const finish = message => {
                form.dataset.busy = 'false';
                button.disabled = false;
                progress.hidden = true;
                say(message, true);
            };
            request.upload.addEventListener('progress', progressEvent => {
                if (progressEvent.lengthComputable) progress.value = Math.round(progressEvent.loaded * 100 / progressEvent.total);
            });
            request.addEventListener('error', () => finish(form.dataset.failed));
            request.addEventListener('load', () => {
                const target = request.responseURL ? new URL(request.responseURL, window.location.href) : null;
                if (target && target.pathname.endsWith('/login')) {
                    window.location.assign(target.href);
                    return;
                }
                if (request.status >= 200 && request.status < 300 && target && target.pathname === new URL(form.action, window.location.href).pathname) {
                    progress.value = 100;
                    say(form.dataset.done);
                    window.setTimeout(() => window.location.reload(), 700);
                    return;
                }
                let message = '';
                try {
                    const page = new DOMParser().parseFromString(request.responseText, 'text/html');
                    message = (page.querySelector('.alert-danger') || {}).textContent || '';
                } catch (failure) {
                    message = '';
                }
                finish(message.trim() || form.dataset.failed);
            });
            request.open('POST', form.action);
            request.send(new FormData(form));
        });
    }
    const dialog = document.getElementById('memory-dialog');
    const items = () => Array.from(document.querySelectorAll('.memory-item:not([hidden]) .memory-tile'));
    if (dialog && typeof dialog.showModal === 'function') {
        const stage = dialog.querySelector('.memory-dialog-stage');
        const label = dialog.querySelector('.memory-dialog-caption');
        let index = 0;
        const show = position => {
            const tiles = items();
            if (!tiles.length) return;
            index = (position + tiles.length) % tiles.length;
            const tile = tiles[index];
            stage.replaceChildren();
            let media;
            if (tile.dataset.kind === 'VIDEO') {
                media = document.createElement('video');
                media.controls = true;
                media.playsInline = true;
                media.autoplay = true;
            } else {
                media = document.createElement('img');
                media.alt = tile.dataset.caption || '';
            }
            media.src = tile.href;
            stage.append(media);
            label.textContent = tile.dataset.caption || '';
            if (!dialog.open) dialog.showModal();
        };
        document.querySelectorAll('.memory-tile').forEach(tile => {
            tile.addEventListener('click', event => {
                event.preventDefault();
                show(items().indexOf(tile));
            });
        });
        dialog.querySelector('[data-dialog-close]').addEventListener('click', () => dialog.close());
        dialog.querySelector('[data-dialog-prev]').addEventListener('click', () => show(index - 1));
        dialog.querySelector('[data-dialog-next]').addEventListener('click', () => show(index + 1));
        dialog.addEventListener('close', () => stage.replaceChildren());
        dialog.addEventListener('click', event => { if (event.target === dialog) dialog.close(); });
        dialog.addEventListener('keydown', event => {
            if (event.key === 'ArrowLeft') show(index - 1);
            if (event.key === 'ArrowRight') show(index + 1);
        });
    }
    const filters = document.querySelector('.memory-filters');
    if (filters) {
        filters.hidden = false;
        filters.addEventListener('click', event => {
            const chosen = event.target.closest('[data-filter]');
            if (!chosen) return;
            filters.querySelectorAll('[data-filter]').forEach(other => other.classList.toggle('active', other === chosen));
            document.querySelectorAll('.memory-item').forEach(item => {
                item.hidden = chosen.dataset.filter !== 'ALL' && item.dataset.kind !== chosen.dataset.filter;
            });
        });
    }
})();
