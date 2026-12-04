/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/** All pixels stay local. The owning page fetches versioned decoder bytes before creating its worker. */
export function createQrScanner(labels, onResult) {
    let dialog = null, video = null, status = null, input = null, stream = null;
    let worker = null, workerUrl = null, request = null, decoderLoad = null, abort = null;
    let interval = null, generation = 0, closed = false, busy = false, cameraButton = null, stopButton = null;
    const canvas = document.createElement('canvas');
    const context = canvas.getContext('2d', {willReadFrequently: true});
    const message = text => { if (status) status.textContent = text; };
    const cameraSupported = () => !!(globalThis.isSecureContext && navigator.mediaDevices?.getUserMedia);
    const stopCamera = () => {
        generation++;
        if (interval !== null) clearTimeout(interval);
        interval = null;
        if (stream) stream.getTracks().forEach(track => { track.onended = null; track.stop(); });
        stream = null;
        if (video) { video.pause(); video.srcObject = null; video.hidden = true; }
        if (cameraButton) cameraButton.disabled = !cameraSupported();
        if (stopButton) stopButton.disabled = true;
    };
    const disposeDecoder = () => {
        abort?.abort(); abort = null; decoderLoad = null;
        if (worker) worker.terminate();
        worker = null;
        if (workerUrl) URL.revokeObjectURL(workerUrl);
        workerUrl = null;
        if (request) { clearTimeout(request.timer); request.reject(new Error('cancelled')); request = null; }
    };
    const close = () => {
        if (closed) return;
        closed = true;
        stopCamera(); disposeDecoder();
        if (input) { input.onchange = null; input.remove(); input = null; }
        if (dialog) { dialog.close(); dialog.remove(); dialog = null; }
        document.removeEventListener('visibilitychange', hidden);
        window.removeEventListener('pagehide', close);
    };
    const hidden = () => {
        if (document.hidden) { stopCamera(); disposeDecoder(); message(labels.cameraFailed); }
    };
    const loadDecoder = () => {
        if (worker) return Promise.resolve();
        if (decoderLoad) return decoderLoad;
        abort = new AbortController();
        const signal = abort.signal;
        decoderLoad = (async () => {
            const url = new URL('jsQR.js', import.meta.url);
            if (url.origin !== location.origin) throw new Error('decoder');
            const response = await fetch(url, {mode: 'same-origin', credentials: 'omit', redirect: 'error',
                cache: 'no-store', referrerPolicy: 'no-referrer', signal});
            if (!response.ok) throw new Error('decoder');
            const code = await response.arrayBuffer();
            if (code.byteLength === 0 || code.byteLength > 512 * 1024) throw new Error('decoder');
            signal.throwIfAborted();
            if (closed) throw new Error('cancelled');
            const handler = `\nself.onmessage = ({data}) => {
                try {
                    const {pixels, width, height} = data;
                    if (width < 1 || height < 1 || width * height > 4194304 || pixels.length !== width * height * 4) throw new Error();
                    const result = jsQR(pixels, width, height, {inversionAttempts: 'attemptBoth'});
                    self.postMessage({text: result?.data || ''});
                } catch { self.postMessage({error: true}); }
            };`;
            workerUrl = URL.createObjectURL(new Blob([code, handler], {type: 'text/javascript'}));
            worker = new Worker(workerUrl, {name: 'zhihu-qr-decoder'});
            worker.onmessage = event => {
                const pending = request; request = null;
                if (!pending) return;
                clearTimeout(pending.timer);
                if (event.data?.error) pending.reject(new Error('decode'));
                else pending.resolve(typeof event.data?.text === 'string' ? event.data.text : '');
            };
            worker.onerror = () => { disposeDecoder(); message(labels.decoderFailed); };
        })().catch(error => { decoderLoad = null; throw error; });
        return decoderLoad;
    };
    const decode = async (source, width, height) => {
        if (!context || !width || !height || width * height > 32_000_000) throw new Error('decode');
        await loadDecoder();
        if (closed || request) throw new Error('cancelled');
        const scale = Math.min(1, 2048 / Math.max(width, height));
        canvas.width = Math.max(1, Math.round(width * scale));
        canvas.height = Math.max(1, Math.round(height * scale));
        context.drawImage(source, 0, 0, canvas.width, canvas.height);
        const pixels = context.getImageData(0, 0, canvas.width, canvas.height).data;
        return new Promise((resolve, reject) => {
            request = {resolve, reject, timer: setTimeout(() => { disposeDecoder(); message(labels.decoderFailed); }, 15000)};
            worker.postMessage({pixels, width: canvas.width, height: canvas.height}, [pixels.buffer]);
        });
    };
    const accept = text => {
        if (typeof text !== 'string' || text.length > 8192 || /[\s\x00-\x1f\x7f-\x9f]/u.test(text)) return false;
        try {
            const url = new URL(text);
            // Validate the raw path too: URL normalization must not turn extra segments into a valid token.
            const rawPath = /^https:\/\/www\.zhihu\.com(?::443)?(\/[^?#]*)$/i.exec(text)?.[1];
            if (url.origin !== 'https://www.zhihu.com' || url.username || url.password || url.search || url.hash ||
                !/^\/account\/scan\/login\/[A-Za-z0-9_-]{1,256}\/?$/.test(rawPath || '')) return false;
            close(); onResult(text); return true;
        } catch { return false; }
    };
    const readFile = async file => {
        stopCamera();
        disposeDecoder();
        const visit = generation;
        if (!file || closed) return;
        if (file.size === 0 || file.size > 32 * 1024 * 1024 || !file.type.startsWith('image/')) {
            message(labels.failed); return;
        }
        message(labels.imageLoading);
        let image = null;
        try {
            image = await createImageBitmap(file);
            if (visit !== generation || closed) return;
            const text = await decode(image, image.width, image.height);
            if (visit === generation && !closed && !accept(text)) message(labels.failed);
        } catch (error) {
            if (!closed && visit === generation) message(error?.message === 'decoder' ? labels.decoderFailed : labels.failed);
        } finally { image?.close(); }
    };
    const startCamera = async () => {
        stopCamera();
        if (!cameraSupported()) { message(labels.cameraUnavailable); return; }
        const visit = generation;
        cameraButton.disabled = true;
        message(labels.scanning);
        try {
            // This call runs directly from the user's camera button, not from page startup.
            const incoming = await navigator.mediaDevices.getUserMedia({audio: false, video: {facingMode: {ideal: 'environment'}}});
            if (closed || visit !== generation || document.hidden) { incoming.getTracks().forEach(track => track.stop()); return; }
            stream = incoming;
            stream.getTracks().forEach(track => { track.onended = () => { stopCamera(); message(labels.cameraFailed); }; });
            video.srcObject = stream; video.hidden = false;
            await video.play();
            if (closed || visit !== generation) return;
            stopButton.disabled = false;
            const frame = async () => {
                if (closed || visit !== generation || !stream) return;
                if (!busy && video.readyState >= 2) {
                    busy = true;
                    try {
                        const text = await decode(video, video.videoWidth, video.videoHeight);
                        if (!closed && visit === generation) accept(text);
                    } catch {
                        if (!closed && visit === generation) { stopCamera(); message(labels.decoderFailed); }
                    } finally { busy = false; }
                }
                if (!closed && visit === generation) interval = setTimeout(frame, 200);
            };
            frame();
        } catch {
            if (!closed && visit === generation) { stopCamera(); message(labels.cameraFailed); }
        }
    };
    const button = (text, action) => {
        const element = document.createElement('button'); element.type = 'button'; element.textContent = text;
        element.onclick = action;
        return element;
    };
    dialog = document.createElement('dialog');
    dialog.className = 'zhihu-dialog';
    dialog.setAttribute('aria-label', labels.title);
    const title = document.createElement('h2'); title.className = 'zhihu-dialog-title'; title.textContent = labels.title;
    const hint = document.createElement('p'); hint.className = 'zhihu-dialog-body'; hint.textContent = labels.hint;
    status = document.createElement('p'); status.className = 'zhihu-dialog-status';
    status.setAttribute('role', 'status'); status.setAttribute('aria-live', 'polite');
    video = document.createElement('video'); video.muted = true; video.playsInline = true; video.hidden = true;
    video.className = 'zhihu-dialog-preview';
    video.setAttribute('aria-label', labels.scanning);
    input = document.createElement('input'); input.type = 'file'; input.accept = 'image/*'; input.hidden = true;
    input.onchange = () => { const file = input.files?.[0]; input.value = ''; if (file) readFile(file); };
    const actions = document.createElement('div'); actions.className = 'zhihu-dialog-actions';
    cameraButton = button(labels.camera, startCamera); cameraButton.className = 'zhihu-dialog-primary';
    cameraButton.disabled = !cameraSupported();
    stopButton = button(labels.stop, () => { stopCamera(); disposeDecoder(); message(labels.hint); }); stopButton.disabled = true;
    actions.append(button(labels.image, () => { stopCamera(); input.click(); }), cameraButton, stopButton, button(labels.cancel, close));
    dialog.append(title, hint, video, status, actions, input);
    dialog.oncancel = event => { event.preventDefault(); close(); };
    dialog.addEventListener('close', close);
    document.addEventListener('visibilitychange', hidden);
    window.addEventListener('pagehide', close);
    document.body.append(dialog);
    try { dialog.showModal(); } catch (error) { close(); throw error; }
    if (!cameraSupported()) message(labels.cameraUnavailable);
    return {close};
}
