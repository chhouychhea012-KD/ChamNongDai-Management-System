// One primary sidebar. Section links sharing a route get a single active destination.
const markCurrentDestination = () => {
    document.querySelectorAll('.sidebar a,.top-links > a').forEach(link => {
        let matches = link.pathname === location.pathname;
        if (matches && link.closest('.sidebar')) {
            const candidates = [...link.closest('.sidebar').querySelectorAll('a')].filter(other => other.pathname === location.pathname);
            const exact = candidates.find(other => other.hash && other.hash === location.hash);
            const preferred = exact || candidates.find(other => other.hasAttribute('data-nav-default')) || candidates.find(other => !other.hash);
            matches = link === preferred;
        }
        link.classList.toggle('active', matches);
        if (matches) link.setAttribute('aria-current','page'); else link.removeAttribute('aria-current');
    });
};
markCurrentDestination();
window.addEventListener('hashchange',markCurrentDestination);
const navigationToggle = document.querySelector('[data-navigation-toggle]');
if (navigationToggle) {
    const smallScreen = window.matchMedia('(max-width: 850px)');
    const syncNavigation = () => {
        document.body.classList.remove('navigation-open');
        navigationToggle.setAttribute('aria-expanded', String(!smallScreen.matches));
        const navigation = document.getElementById(navigationToggle.getAttribute('aria-controls'));
        if (navigation) navigation.inert = smallScreen.matches;
        const workspace = document.querySelector('#page-content');
        if (workspace) workspace.inert = false;
    };
    document.body.classList.add('navigation-ready');
    navigationToggle.hidden = false;
    syncNavigation();
    smallScreen.addEventListener('change', syncNavigation);
    navigationToggle.addEventListener('click', () => {
        const open = document.body.classList.toggle('navigation-open');
        navigationToggle.setAttribute('aria-expanded', String(open));
        const navigation = document.getElementById(navigationToggle.getAttribute('aria-controls'));
        if (navigation) navigation.inert = !open && smallScreen.matches;
        const workspace = document.querySelector('#page-content');
        if (workspace) workspace.inert = open && smallScreen.matches;
        if (open) [...(navigation || document).querySelectorAll('a,button:not([hidden])')]
            .find(control => control.getClientRects().length)?.focus();
    });
    document.addEventListener('keydown', event => {
        if (event.key === 'Escape' && document.body.classList.contains('navigation-open')) {
            syncNavigation();
            navigationToggle.focus();
        }
        if (event.key === 'Tab' && smallScreen.matches && document.body.classList.contains('navigation-open')) {
            const navigation = document.getElementById(navigationToggle.getAttribute('aria-controls'));
            const stops = [...(navigation || document).querySelectorAll('a[href],button:not([disabled]):not([hidden]),input:not([type=hidden])')].filter(el => el.getClientRects().length);
            const first = stops[0], last = stops[stops.length - 1];
            if (!navigation?.contains(document.activeElement)) { event.preventDefault(); (event.shiftKey ? last : first)?.focus(); }
            if (event.shiftKey && document.activeElement === first) { event.preventDefault(); last?.focus(); }
            if (!event.shiftKey && document.activeElement === last) { event.preventDefault(); first?.focus(); }
        }
    });
    document.addEventListener('click', event => {
        if (smallScreen.matches && document.body.classList.contains('navigation-open') &&
            !event.target.closest('#workspace-navigation,#top-navigation,[data-navigation-toggle]')) syncNavigation();
    });
}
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
    const search = document.querySelector('[data-media-search]');
    if (filters) {
        filters.hidden = false;
        if (search) search.closest('label').hidden = false;
        const update = () => {
            const kind = filters.querySelector('.active')?.dataset.filter || 'ALL';
            const query = search?.value.trim().toLocaleLowerCase() || '';
            let visible = 0;
            document.querySelectorAll('.memory-item').forEach(item => {
                item.hidden = (kind !== 'ALL' && item.dataset.kind !== kind) || !item.textContent.toLocaleLowerCase().includes(query);
                if (!item.hidden) visible++;
            });
            const empty = document.querySelector('.media-no-results');
            if (empty) empty.hidden = visible > 0;
            filters.querySelectorAll('[data-filter]').forEach(button => button.setAttribute('aria-pressed', String(button.classList.contains('active'))));
        };
        filters.addEventListener('click', event => {
            const chosen = event.target.closest('[data-filter]');
            if (!chosen) return;
            filters.querySelectorAll('[data-filter]').forEach(other => other.classList.toggle('active', other === chosen));
            update();
        });
        search?.addEventListener('input', update);
        const selectGallery = () => {
            const kind = location.hash === '#photos' ? 'PHOTO' : location.hash === '#videos' ? 'VIDEO' : null;
            if (kind) filters.querySelectorAll('[data-filter]').forEach(button => button.classList.toggle('active', button.dataset.filter === kind));
            update();
        };
        window.addEventListener('hashchange', selectGallery);
        selectGallery();
    }
})();

// Desktop sidebar collapse; the choice is remembered in this browser only.
(() => {
    const button = document.querySelector('[data-sidebar-collapse]');
    if (!button) return;
    const key = 'chamnongdai.sidebar';
    document.querySelectorAll('.sidebar a').forEach(link => {
        const label = link.textContent.trim();
        if (label) { link.setAttribute('aria-label', label); link.title = label; }
    });
    const apply = collapsed => {
        document.body.classList.toggle('sidebar-collapsed', collapsed);
        button.setAttribute('aria-pressed', String(collapsed));
        const label = collapsed ? button.dataset.labelExpand : button.dataset.labelCollapse;
        button.setAttribute('aria-label', label);
        button.title = label;
    };
    let saved = false;
    try { saved = localStorage.getItem(key) === 'collapsed'; } catch (unavailable) { saved = false; }
    button.hidden = false;
    apply(saved);
    button.addEventListener('click', () => {
        const collapsed = !document.body.classList.contains('sidebar-collapsed');
        apply(collapsed);
        try { localStorage.setItem(key, collapsed ? 'collapsed' : 'expanded'); } catch (unavailable) { /* not remembered */ }
    });
})();

// Forms marked data-autosubmit apply their filters as soon as a choice changes.
document.querySelectorAll('form[data-autosubmit]').forEach(form => {
    if (form.closest('.sidebar-context')) form.querySelector('button[type=submit],button:not([type])')?.setAttribute('hidden','');
    form.addEventListener('change', event => {
        if (event.target.name === 'q') return;
        form.requestSubmit();
    });
});

// Long settings, administration and operational pages get direct section links.
// These only link to existing content; no form or security control is hidden.
document.querySelectorAll('.product-page').forEach(page => {
    if (page.querySelector('.section-jumps,.dash,.task-board')) return;
    const headings = [...page.querySelectorAll('section > h2')].filter(heading => !heading.closest('details'));
    if (headings.length < 4) return;
    const navigation = document.createElement('nav');
    navigation.className = 'section-jumps generated-section-jumps';
    navigation.setAttribute('aria-label', document.body.dataset.sectionNavigation || document.title);
    headings.forEach((heading, index) => {
        const section = heading.parentElement;
        if (!section.id) section.id = 'product-section-' + index;
        const link = document.createElement('a');
        link.href = '#' + section.id;
        link.textContent = heading.textContent.trim();
        navigation.append(link);
    });
    const heading = page.querySelector('.page-heading,.memories-hero,.event-nav,h1');
    if (heading) heading.after(navigation); else page.prepend(navigation);
});
