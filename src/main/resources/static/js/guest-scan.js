const scanForm = document.getElementById('guest-scan');
if (scanForm && window.BarcodeDetector && navigator.mediaDevices?.getUserMedia) {
    const button = document.getElementById('start-camera');
    const status = document.getElementById('scan-status');
    const video = document.getElementById('scan-preview');
    const details = scanForm.closest('details');
    let camera;
    function stopCamera() {
        camera?.getTracks().forEach(track => track.stop());
        camera = null;
        video.srcObject = null;
        video.hidden = true;
        button.textContent = scanForm.dataset.use;
    }
    details.addEventListener('toggle', () => { if (!details.open) stopCamera(); });
    window.addEventListener('pagehide', stopCamera);
    button.hidden = false;
    button.addEventListener('click', async () => {
        if (camera) { stopCamera(); return; }
        button.disabled = true;
        try {
            const reader = new BarcodeDetector({ formats: ['qr_code'] });
            camera = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' }, audio: false });
            if (!details.open) { stopCamera(); return; }
            const stream = camera;
            video.srcObject = stream;
            video.hidden = false;
            await video.play();
            button.textContent = scanForm.dataset.stop;
            button.disabled = false;
            status.textContent = scanForm.dataset.point;
            while (camera === stream) {
                const matches = await reader.detect(video);
                const match = matches.find(item => /^CND-[a-f0-9]{64}$/.test(item.rawValue));
                if (match && camera === stream) {
                    scanForm.elements.code.value = match.rawValue;
                    stopCamera();
                    scanForm.requestSubmit();
                    return;
                }
                await new Promise(resolve => setTimeout(resolve, 200));
            }
        } catch {
            stopCamera();
            status.textContent = scanForm.dataset.unavailable;
        } finally {
            button.disabled = false;
        }
    });
}

