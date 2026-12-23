/* Browser checks for real Thymeleaf render-test output. Node 22+, installed Chrome.
 * Run mvn test -Dtest=UiPresentationTest first, then node src/test/acceptance/ui_presentation.mjs.
 * Synthetic models are test fixtures only. This does not certify database workflows.
 */
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { createServer } from 'node:http';
import { readFile, writeFile, mkdir } from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../..');
const output = path.join(root, 'target/ui-review');
const assets = path.join(root, 'src/main/resources/static');
await mkdir(output, { recursive: true });
const mime = { '.css': 'text/css', '.js': 'text/javascript', '.ttf': 'font/ttf', '.png': 'image/png', '.svg': 'image/svg+xml', '.html': 'text/html; charset=utf-8' };
const server = createServer(async (req, res) => {
    const pathname = new URL(req.url, 'http://localhost').pathname;
    const base = /\.(html)$/.test(pathname) ? output : assets;
    const file = path.resolve(base, '.' + pathname);
    if (!file.startsWith(base + path.sep)) { res.writeHead(403).end(); return; }
    try {
        const body = await readFile(file);
        res.setHeader('Content-Type', mime[path.extname(file)] || 'application/octet-stream');
        res.setHeader('Content-Security-Policy', "default-src 'self'; style-src 'self'; font-src 'self'; img-src 'self' data:; object-src 'none'; base-uri 'self'; frame-ancestors 'none'; form-action 'self'");
        res.end(body);
    } catch { res.writeHead(404).end(); }
});
await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
const base = `http://127.0.0.1:${server.address().port}`;
const profile = path.join(output, `chrome-${Date.now()}`);
const chrome = spawn(process.env.CHROME_BIN || 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe', [
    '--headless', '--disable-gpu', '--no-first-run', '--disable-background-networking', '--remote-debugging-port=0',
    `--user-data-dir=${profile}`, 'about:blank'
], { windowsHide: true, stdio: 'ignore' });
let socket;
try {
    let port;
    for (let attempt = 0; attempt < 100; attempt++) {
        try { port = (await readFile(path.join(profile, 'DevToolsActivePort'), 'utf8')).split('\n')[0]; break; }
        catch { await new Promise(resolve => setTimeout(resolve, 100)); }
    }
    assert(port, 'Chrome did not start');
    const tabs = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
    socket = new WebSocket(tabs[0].webSocketDebuggerUrl);
    await new Promise((resolve, reject) => { socket.addEventListener('open', resolve, { once: true }); socket.addEventListener('error', reject, { once: true }); });
    let seq = 0;
    const pending = new Map();
    const errors = [];
    socket.addEventListener('message', event => {
        const data = JSON.parse(event.data);
        if (data.method === 'Runtime.exceptionThrown') errors.push(data.params.exceptionDetails.text);
        if (data.method === 'Log.entryAdded' && data.params.entry.level === 'error') errors.push(`${data.params.entry.text} ${data.params.entry.url || ''}`);
        if (data.id && pending.has(data.id)) {
            const { resolve, reject, timeout } = pending.get(data.id); clearTimeout(timeout); pending.delete(data.id);
            data.error ? reject(new Error(JSON.stringify(data.error))) : resolve(data.result);
        }
    });
    const call = (method, params = {}) => new Promise((resolve, reject) => {
        const id = ++seq;
        const timeout = setTimeout(() => { pending.delete(id); reject(new Error(`CDP timeout: ${method}`)); }, 15000);
        pending.set(id, { resolve, reject, timeout }); socket.send(JSON.stringify({ id, method, params }));
    });
    const js = async expression => {
        const result = await call('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true });
        assert(!result.exceptionDetails, JSON.stringify(result.exceptionDetails)); return result.result.value;
    };
    await call('Page.enable'); await call('Runtime.enable'); await call('Log.enable');
    const report = [];
    for (const page of ['home-en', 'home-km', 'home-signed-in', 'login-en', 'login-km', 'dashboard-empty', 'dashboard-filtered', 'dashboard-populated', 'dashboard-km', 'super-en-empty', 'super-en-populated', 'super-km-empty', 'super-km-populated', 'attendance-en', 'attendance-km', 'seating-en', 'seating-km', 'tasks-en', 'tasks-km', 'planning-en', 'planning-km', 'guests-en', 'guests-km', 'invitations-en', 'invitations-km', 'memories-en', 'memories-km', 'payments-en', 'payments-km']) {
        for (const width of [375, 390, 768, 1024, 1440]) {
            await call('Emulation.setDeviceMetricsOverride', { width, height: 1000, deviceScaleFactor: 1, mobile: false });
            await call('Page.navigate', { url: `${base}/${page}.html` });
            for (let attempt = 0; attempt < 100; attempt++) {
                if (await js(`location.pathname === '/${page}.html' && document.readyState === 'complete'`)) break;
                await new Promise(resolve => setTimeout(resolve, 50));
            }
            await js('document.fonts.ready');
            assert.equal(await js("[...document.querySelectorAll('link[rel=stylesheet]')].every(link => link.sheet !== null)"), true, `${page}: a stylesheet failed to load`);
            if (!page.startsWith('login')) {
                const expectedSidebar = page.startsWith('home') && page !== 'home-signed-in' ? 0 : 1;
                assert.equal(await js("document.querySelectorAll('.sidebar,.sa-sidebar').length"), expectedSidebar, `${page}: exactly one sidebar`);
                assert.equal(await js("document.querySelectorAll('main .sidebar,main .sa-sidebar,main .event-tabs,main .dashboard-directory').length"), 0, `${page}: no competing navigation in main`);
            }
            const dimensions = await js('({width:innerWidth,scroll:document.documentElement.scrollWidth})');
            assert(dimensions.scroll <= dimensions.width + 1, `${page} overflows at ${width}: ${dimensions.scroll}`);
            assert.equal(await js("document.body.innerText.includes('??')"), false, `${page}: unresolved translations`);
            assert.equal(await js("[...document.images].filter(img => img.getAttribute('src')).every(img => img.complete && img.naturalWidth > 0)"), true, `${page}: broken image`);
            assert.equal(await js("getComputedStyle(document.body).getPropertyValue('--rose').trim()"), '#7b243d');
            if (!page.startsWith('login') && width > 850) {
                assert.equal(await js("getComputedStyle(document.querySelector('[data-navigation-toggle]')).display"), 'none');
            }
            if (!page.startsWith('login') && width <= 850) {
                assert.equal(await js("document.querySelector('[data-navigation-toggle]').getAttribute('aria-expanded')"), 'false');
                await js("document.querySelector('[data-navigation-toggle]').click()");
                assert.equal(await js("document.querySelector('[data-navigation-toggle]').getAttribute('aria-expanded')"), 'true');
                await call('Input.dispatchKeyEvent', { type: 'keyDown', key: 'Tab' });
                assert.equal(await js("document.getElementById(document.querySelector('[data-navigation-toggle]').getAttribute('aria-controls')).contains(document.activeElement)"), true, `${page}: focus must stay in the mobile navigation`);
                await call('Input.dispatchKeyEvent', { type: 'keyDown', key: 'Escape' });
                assert.equal(await js("document.querySelector('[data-navigation-toggle]').getAttribute('aria-expanded')"), 'false');
            }
            if (page.startsWith('login')) {
                assert.equal(await js("document.querySelector('#login-username').type"), 'email');
                assert.equal(await js("document.querySelector('.auth-form').checkValidity()"), false);
                await js("document.querySelector('[data-password-toggle]').click()");
                assert.equal(await js("document.querySelector('#login-password').type"), 'text');
                await js("document.querySelector('[data-password-toggle]').click()");
                assert.equal(await js("document.querySelector('#login-password').type"), 'password');
            }
            if (page === 'dashboard-filtered') assert.equal(await js("document.querySelector('.dash-filter input[name=q]').value"), 'missing');
            if (page === 'dashboard-populated' || page === 'dashboard-km') {
                assert.equal(await js("document.querySelectorAll('.dashboard-directory,.dash-card,[data-dash-search]').length"), 0);
                assert.equal(await js("[...document.querySelectorAll('.quick-actions')].every(group => group.querySelectorAll('a').length <= 3)"), true);
                if (width > 850) {
                    await js("document.querySelector('[data-sidebar-collapse]').click()");
                    assert.equal(await js("getComputedStyle(document.querySelector('.app-shell')).gridTemplateColumns.startsWith('76px')"), true);
                    assert.equal(await js("[...document.querySelectorAll('.sidebar a')].every(a => a.getAttribute('aria-label'))"), true);
                    await js("document.querySelector('[data-sidebar-collapse]').click()");
                }
            }
            if (page.startsWith('attendance')) assert.equal(await js("document.querySelector('.attendance-summary progress').value"), 27);
            if (page.startsWith('seating')) assert.equal(await js("document.querySelector('.seating-table progress').value"), 6);
            if (page.startsWith('tasks')) {
                assert.equal(await js("document.querySelectorAll('.task-column').length"), 4);
                assert.equal(await js("document.querySelector('.task-completion progress').value"), 0);
            }
            if (page.startsWith('guests')) {
                assert.equal(await js("document.querySelector('#guest-editor form').getAttribute('action')"), '/events/42/guests/save');
                assert.equal(await js("document.querySelector('#guest-editor form').checkValidity()"), false);
            }
            if (page.startsWith('payments')) assert.equal(await js("document.querySelectorAll('.payment-providers input[name=enabled]:disabled').length"), 2);
            assert.equal(await js("[...document.querySelectorAll('main a[href^=\"#\"]')].filter(a => a.hash.length > 1).every(a => document.getElementById(decodeURIComponent(a.hash.slice(1))))"), true, `${page}: broken in-page link`);
            if (page.startsWith('home')) {
                assert.equal(await js("document.querySelectorAll('.w-product').length"), 8);
                assert.equal(await js("document.querySelectorAll('.w-person').length"), 4);
                assert.equal(await js("document.querySelectorAll('.w-steps > li').length"), 4);
                assert.equal(await js("document.querySelectorAll('.w-faq-list details').length"), 4);
                assert.equal(await js("document.querySelectorAll('img[src*=\"/events/\"],video').length"), 0, 'Public previews must not fetch private media');
                assert.equal(await js("getComputedStyle(document.querySelector('.w-scene')).backgroundImage.includes('cambodian-wedding-scenes.png')"), true);
                assert.equal(await js("document.querySelector('.wedding-home .btn-primary').pathname"), page === 'home-signed-in' ? '/dashboard' : '/register');
                await js("document.querySelector('.w-faq-list summary').click()");
                assert.equal(await js("document.querySelector('.w-faq-list details').open"), true);
                assert.equal(await js("[...document.querySelectorAll('.wedding-home a[href^=\"#\"]')].every(a => document.querySelector(a.getAttribute('href')))"), true);
            }
            if (page.startsWith('super')) {
                assert.equal(await js("document.querySelectorAll('.sa-metric').length"), 8);
                assert.equal(await js("document.querySelectorAll('.sa-chart rect').length"), 42);
                assert.equal(await js("[...document.querySelectorAll('.sa-chart rect')].every(r => Number.isFinite(Number(r.getAttribute('height'))) && Number(r.getAttribute('height')) >= 0)"), true);
                assert.equal(await js("document.querySelectorAll('.super-dashboard a[href^=\"/events/\"],.super-dashboard img,.super-dashboard video').length"), 0);
                assert.equal(await js("document.querySelector('.sa-global-search input[name=section]').value"), 'users');
                await js("document.querySelector('.sa-profile summary').click()");
                assert.equal(await js("document.querySelector('.sa-profile').open"), true);
                await call('Input.dispatchKeyEvent', { type: 'keyDown', key: 'Escape' });
                assert.equal(await js("document.querySelector('.sa-profile').open"), false);
                await js("document.querySelector('.sa-chart-values summary').click()");
                assert.equal(await js("document.querySelectorAll('.sa-chart-values tbody tr').length"), 14);
                await js("document.querySelector('.sa-chart-values summary').click()");
                if (width > 850) {
                    await js("document.querySelector('[data-admin-collapse]').click()");
                    assert.equal(await js("document.querySelector('[data-admin-collapse]').getAttribute('aria-expanded')"), 'false');
                    assert.equal(await js("getComputedStyle(document.querySelector('.app-shell')).gridTemplateColumns.startsWith('76px')"), true);
                    await js("document.querySelector('[data-admin-collapse]').click()");
                }
            }
            const image = await call('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true });
            await writeFile(path.join(output, `${page}-${width}.png`), Buffer.from(image.data, 'base64'));
            report.push({ page, width, overflow: false, errors: errors.length });
        }
    }
    // Mobile navigation must remain available when JavaScript is disabled.
    await call('Emulation.setDeviceMetricsOverride', { width: 375, height: 1000, deviceScaleFactor: 1, mobile: false });
    await call('Emulation.setScriptExecutionDisabled', { value: true });
    await call('Page.navigate', { url: `${base}/dashboard-populated.html` });
    for (let attempt = 0; attempt < 100; attempt++) {
        if (await js("location.pathname === '/dashboard-populated.html' && document.readyState === 'complete'")) break;
        await new Promise(resolve => setTimeout(resolve, 50));
    }
    assert.equal(await js("getComputedStyle(document.querySelector('#workspace-navigation')).display !== 'none'"), true);
    await call('Emulation.setScriptExecutionDisabled', { value: false });
    // Public content and native FAQs remain usable without JavaScript.
    await call('Emulation.setScriptExecutionDisabled', { value: true });
    await call('Page.navigate', { url: `${base}/home-en.html` });
    for (let attempt = 0; attempt < 100; attempt++) {
        if (await js("location.pathname === '/home-en.html' && document.readyState === 'complete'")) break;
        await new Promise(resolve => setTimeout(resolve, 50));
    }
    assert.equal(await js("[...document.querySelectorAll('[data-w-reveal]')].every(el => getComputedStyle(el).opacity === '1')"), true);
    assert.equal(await js("getComputedStyle(document.querySelector('#top-navigation')).display !== 'none'"), true);
    await call('Emulation.setScriptExecutionDisabled', { value: false });
    await call('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-reduced-motion', value: 'reduce' }] });
    await call('Page.reload');
    for (let attempt = 0; attempt < 100; attempt++) {
        if (await js("document.readyState === 'complete' && matchMedia('(prefers-reduced-motion: reduce)').matches")) break;
        await new Promise(resolve => setTimeout(resolve, 50));
    }
    assert.equal(await js("getComputedStyle(document.documentElement).scrollBehavior"), 'auto');
    assert.equal(await js("getComputedStyle(document.querySelector('[data-w-reveal]')).animationName"), 'none');
    assert.deepEqual(errors, [], 'Browser JavaScript exceptions');
    await writeFile(path.join(output, 'browser-results.json'), JSON.stringify({ fixtureModels: true, checks: report }, null, 2));
    console.log(`PASS: ${report.length} rendered-page/viewport combinations; navigation, form validation, password visibility and translations.`);
    console.log(`Screenshots and results: ${output}`);
} finally {
    socket?.close(); chrome.kill(); server.close();
}
