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
const mime = { '.css': 'text/css', '.js': 'text/javascript', '.ttf': 'font/ttf', '.png': 'image/png', '.html': 'text/html; charset=utf-8' };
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
    for (const page of ['home-en', 'home-km', 'login-en', 'login-km', 'dashboard-empty', 'dashboard-filtered', 'dashboard-populated', 'dashboard-km']) {
        for (const width of [375, 768, 1440]) {
            await call('Emulation.setDeviceMetricsOverride', { width, height: 1000, deviceScaleFactor: 1, mobile: false });
            await call('Page.navigate', { url: `${base}/${page}.html` });
            for (let attempt = 0; attempt < 100; attempt++) {
                if (await js(`location.pathname === '/${page}.html' && document.readyState === 'complete'`)) break;
                await new Promise(resolve => setTimeout(resolve, 50));
            }
            await js('document.fonts.ready');
            assert.equal(await js("[...document.querySelectorAll('link[rel=stylesheet]')].every(link => link.sheet !== null)"), true, `${page}: a stylesheet failed to load`);
            const dimensions = await js('({width:innerWidth,scroll:document.documentElement.scrollWidth})');
            assert(dimensions.scroll <= dimensions.width + 1, `${page} overflows at ${width}: ${dimensions.scroll}`);
            assert.equal(await js("document.body.innerText.includes('??')"), false, `${page}: unresolved translations`);
            assert.equal(await js("getComputedStyle(document.body).getPropertyValue('--rose').trim()"), '#8a2846');
            if (!page.startsWith('login') && width > 850) {
                assert.equal(await js("getComputedStyle(document.querySelector('[data-navigation-toggle]')).display"), 'none');
            }
            if (!page.startsWith('login') && width <= 850) {
                assert.equal(await js("document.querySelector('[data-navigation-toggle]').getAttribute('aria-expanded')"), 'false');
                await js("document.querySelector('[data-navigation-toggle]').click()");
                assert.equal(await js("document.querySelector('[data-navigation-toggle]').getAttribute('aria-expanded')"), 'true');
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
            if (page === 'dashboard-filtered') assert.equal(await js("document.querySelector('.dashboard-filter').open"), true);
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
    assert.deepEqual(errors, [], 'Browser JavaScript exceptions');
    await writeFile(path.join(output, 'browser-results.json'), JSON.stringify({ fixtureModels: true, checks: report }, null, 2));
    console.log(`PASS: ${report.length} rendered-page/viewport combinations; navigation, form validation, password visibility and translations.`);
    console.log(`Screenshots and results: ${output}`);
} finally {
    socket?.close(); chrome.kill(); server.close();
}
