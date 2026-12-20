/* Real HTTP/browser acceptance against the isolated application started by verify-database-ui.py. */
import assert from 'node:assert/strict';
import { mkdir, writeFile } from 'node:fs/promises';
import path from 'node:path';
import { browser } from './browser_cdp.mjs';
const base = process.env.MEMORY_UI_BASE;
const email = process.env.MEMORY_UI_EMAIL;
const password = process.env.MEMORY_UI_PASSWORD;
const event = process.env.MEMORY_UI_EVENT;
const output = path.resolve(process.env.MEMORY_UI_OUTPUT || 'target/database-compatibility/browser');
assert(base && email && password && event, 'Run this check through ops/verify-database-ui.py.');
await mkdir(output, { recursive: true });
const chrome = await browser(path.join(output, `chrome-${Date.now()}`));
try {
    const { call, js, wait } = chrome;
    await call('Page.navigate', { url: base + '/login' });
    await wait("document.readyState==='complete' && !!document.querySelector('#login-username')");
    await js(`document.querySelector('#login-username').value=${JSON.stringify(email)}; document.querySelector('#login-password').value=${JSON.stringify(password)}; document.querySelector('.auth-form').requestSubmit()`);
    await wait("location.pathname==='/dashboard' && document.readyState==='complete'");
    const route = `/events/${event}/memories`;
    await call('Page.navigate', { url: base + route });
    await wait("document.readyState==='complete' && !!document.querySelector('.memories-page')");

    // Produce a real, playable WebM clip locally without camera, microphone or user media.
    const encoded = await js(`(async()=>{
        const canvas=document.createElement('canvas'); canvas.width=96; canvas.height=64;
        const paint=canvas.getContext('2d'); const stream=canvas.captureStream(10);
        const recorder=new MediaRecorder(stream,{mimeType:'video/webm;codecs=vp8'});
        const chunks=[]; recorder.ondataavailable=e=>{if(e.data.size)chunks.push(e.data)};
        const done=new Promise(resolve=>recorder.onstop=resolve); recorder.start();
        for(let i=0;i<10;i++){paint.fillStyle=i%2?'#8a2846':'#ae8546';paint.fillRect(0,0,96,64);await new Promise(resolve=>setTimeout(resolve,100))}
        recorder.stop(); await done; stream.getTracks().forEach(track=>track.stop());
        const bytes=new Uint8Array(await new Blob(chunks).arrayBuffer());
        return btoa(String.fromCharCode(...bytes));
    })()`);
    const video = path.join(output, 'ceremony-test.webm');
    await writeFile(video, Buffer.from(encoded, 'base64'));
    const photo = path.join(output, 'ceremony-test.png');
    const png = await js("(()=>{const c=document.createElement('canvas');c.width=96;c.height=64;const x=c.getContext('2d');x.fillStyle='#8a2846';x.fillRect(0,0,96,64);return c.toDataURL('image/png').split(',')[1]})()");
    await writeFile(photo, Buffer.from(png, 'base64'));

    async function upload(filename, caption) {
        await js("document.querySelector('.memories-page > details').open=true");
        const document = await call('DOM.getDocument');
        const input = await call('DOM.querySelector', { nodeId: document.root.nodeId, selector: 'input[type=file]' });
        await call('DOM.setFileInputFiles', { nodeId: input.nodeId, files: [filename] });
        await js(`document.querySelector('input[name=caption]').value=${JSON.stringify(caption)}; document.querySelector('form[enctype]').requestSubmit()`);
        await wait(`document.readyState==='complete' && [...document.querySelectorAll('.memory-card h2')].some(h=>h.textContent===${JSON.stringify(caption)})`);
    }
    await upload(photo, 'Browser photo memory');
    await wait("document.querySelector('.memory-card img')?.naturalWidth===96");
    await upload(video, 'Browser video memory');
    await wait("document.querySelector('video')?.readyState>=1");
    assert.equal(await js("document.querySelector('video').videoWidth"), 96);
    await js("document.querySelector('video').muted=true; document.querySelector('video').play()");
    await wait("document.querySelector('video').currentTime>0");

    // A separate unauthenticated request must never receive the uploaded bytes.
    const media = await js("document.querySelector('video source').getAttribute('src')");
    const anonymous = await fetch(base + media, { redirect: 'manual' });
    assert([302,303].includes(anonymous.status));
    const range = await js(`fetch(${JSON.stringify(media)},{headers:{Range:'bytes=0-9'}}).then(async r=>({status:r.status,size:(await r.arrayBuffer()).byteLength,cache:r.headers.get('Cache-Control')}))`);
    assert.equal(range.status, 206); assert.equal(range.size, 10); assert(range.cache.includes('no-store'));
    const card = ".memory-card:has(video)";
    await js(`document.querySelector('${card} details').open=true; document.querySelector('${card} input[name=caption]').value='Updated browser video'; document.querySelector('${card} details form').requestSubmit()`);
    await wait("document.readyState==='complete' && document.querySelector('.memory-card h2')?.textContent==='Updated browser video'");

    for (const width of [375,768,1440]) {
        await call('Emulation.setDeviceMetricsOverride', { width, height: 1000, deviceScaleFactor: 1, mobile: false });
        await js('document.fonts.ready');
        assert.equal(await js('document.documentElement.scrollWidth<=innerWidth+1'), true);
        assert.equal(await js("[...document.querySelectorAll('link[rel=stylesheet]')].every(l=>l.sheet!==null)"), true);
        const image = await call('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true });
        await writeFile(path.join(output, `memories-${width}.png`), Buffer.from(image.data, 'base64'));
    }
    await js(`document.querySelector('${card} form[data-confirm]').requestSubmit()`);
    await wait("document.readyState==='complete' && !document.querySelector('video')");
    assert.notEqual(await js(`fetch(${JSON.stringify(media)}).then(r=>r.status)`), 200);
    assert.deepEqual(chrome.errors, []);
    await writeFile(path.join(output, 'results.json'), JSON.stringify({ photoUpload: true, videoUpload: true, videoPlayback: true, rangedRead: true, captionUpdate: true, removal: true, anonymousDenied: true, viewportWidths: [375,768,1440] }, null, 2));
    console.log('PASS private memory browser workflow: real photo/video upload, playback, range read, caption edit, removal and anonymous denial.');
} finally { await chrome.close(); }
