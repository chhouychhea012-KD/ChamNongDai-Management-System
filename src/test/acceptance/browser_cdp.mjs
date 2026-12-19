/* Small headless-browser driver for local acceptance checks; no npm dependencies. */
import { spawn } from 'node:child_process';
import { readFile } from 'node:fs/promises';
import path from 'node:path';
export async function browser(profile) {
    const child = spawn(process.env.CHROME_BIN || 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe', [
        '--headless', '--disable-gpu', '--no-first-run', '--disable-background-networking', '--remote-debugging-port=0',
        '--autoplay-policy=no-user-gesture-required', `--user-data-dir=${profile}`, 'about:blank'
    ], { windowsHide: true, stdio: 'ignore' });
    let socket;
    try {
        let port;
        for (let i = 0; i < 150; i++) {
            try { port = (await readFile(path.join(profile, 'DevToolsActivePort'), 'utf8')).split('\n')[0]; break; }
            catch { await new Promise(resolve => setTimeout(resolve, 100)); }
        }
        if (!port) throw new Error('Headless Chrome did not start.');
        const pages = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
        socket = new WebSocket(pages.find(page => page.type === 'page').webSocketDebuggerUrl);
        await new Promise((resolve, reject) => { socket.addEventListener('open', resolve, { once: true }); socket.addEventListener('error', reject, { once: true }); });
        let sequence = 0;
        const pending = new Map(), errors = [];
        socket.addEventListener('message', event => {
            const data = JSON.parse(event.data);
            if (data.method === 'Runtime.exceptionThrown') errors.push(data.params.exceptionDetails.text);
            if (data.method === 'Page.javascriptDialogOpening') call('Page.handleJavaScriptDialog', { accept: true }).catch(() => {});
            if (pending.has(data.id)) {
                const item = pending.get(data.id); clearTimeout(item.timer); pending.delete(data.id);
                data.error ? item.reject(new Error(data.error.message)) : item.resolve(data.result);
            }
        });
        const call = (method, params = {}) => new Promise((resolve, reject) => {
            const id = ++sequence;
            const timer = setTimeout(() => { pending.delete(id); reject(new Error(`Browser timeout: ${method}`)); }, 20000);
            pending.set(id, { resolve, reject, timer }); socket.send(JSON.stringify({ id, method, params }));
        });
        const js = async expression => {
            const result = await call('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true });
            if (result.exceptionDetails) throw new Error('Browser script evaluation failed.');
            return result.result.value;
        };
        const wait = async expression => {
            for (let i = 0; i < 150; i++) {
                try { if (await js(expression)) return; } catch { /* navigation can replace execution contexts */ }
                await new Promise(resolve => setTimeout(resolve, 100));
            }
            throw new Error('Timed out waiting for the expected page state.');
        };
        await call('Page.enable'); await call('Runtime.enable');
        return { call, js, wait, errors, close: async () => {
            try { await call('Browser.close'); } catch { /* browser may already have exited */ }
            socket.close(); child.kill();
        } };
    } catch (error) { socket?.close(); child.kill(); throw error; }
}
