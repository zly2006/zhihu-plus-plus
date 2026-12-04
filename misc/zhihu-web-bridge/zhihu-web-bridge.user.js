// ==UserScript==
// @name              Zhihu++ 浏览器桥
// @name:en           Zhihu++ Browser Bridge
// @namespace         https://github.com/zly2006/zhihu-plus-plus
// @version           1.0.0
// @description       GM HTTP transport for the shared Zhihu++ Ktor client. Login and business logic run in the app.
// @description:zh-CN 为知乎++共享 Ktor 客户端提供跨域请求和知乎 Cookie 接口，登录及业务逻辑由应用执行。
// @license           AGPL-3.0-only
// @homepageURL       https://github.com/zly2006/zhihu-plus-plus
// @supportURL        https://github.com/zly2006/zhihu-plus-plus/issues
// @downloadURL       https://zly2006.github.io/zhihu-plus-plus/zhihu-web-bridge.user.js
// @updateURL         https://zly2006.github.io/zhihu-plus-plus/zhihu-web-bridge.user.js
// @match             http://127.0.0.1/*
// @match             https://zly2006.github.io/zhihu-plus-plus/*
// @noframes
// @run-at            document-start
// @sandbox           JavaScript
// @grant             unsafeWindow
// @grant             GM_info
// @grant             GM_xmlhttpRequest
// @grant             GM_cookie
// @grant             GM.cookie
// @connect           zhihu.com
// @connect           zhihu-pics-upload.zhimg.com
// @connect           upload-oss.vzuu.com
// ==/UserScript==

/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

(() => {
    'use strict';
    const page = unsafeWindow, entry = new URL(location.href);
    const trustedEntry = () => page.top === page && location.origin === entry.origin && location.pathname === entry.pathname &&
        !entry.username && !entry.password &&
        ((entry.origin === 'http://127.0.0.1:8080' && ['/', '/index.html'].includes(entry.pathname)) ||
            (entry.origin === 'https://zly2006.github.io' && ['/zhihu-plus-plus/', '/zhihu-plus-plus/index.html'].includes(entry.pathname)));
    if (!trustedEntry()) return;
    const trustedPage = () => {
        try { return trustedEntry() && page.zhihuBridge === installedBridge && page.zhihuAppDeletion?.canWrite() !== false; }
        catch { return false; }
    };

    const isZhihuHost = host => host === 'zhihu.com' || host.endsWith('.zhihu.com');
    const uploadHosts = new Set(['zhihu-pics-upload.zhimg.com', 'upload-oss.vzuu.com']);
    const cookieUrl = 'https://www.zhihu.com/';
    const active = new Set(), limit = 64 * 1024 * 1024;
    let sequence = 0;
    const manager = typeof GM_info === 'object' ? GM_info : null;
    const version = /^(\d+)\.(\d+)/u.exec(manager?.version ?? '');
    const scriptCat = manager?.scriptHandler === 'ScriptCat';
    const readIssue = !manager ? 'manager-info-missing'
        : !['Tampermonkey', 'ScriptCat'].includes(manager.scriptHandler) ? 'manager-unsupported'
        : !version ? 'manager-version-unknown'
        : (scriptCat ? +version[1] === 0 && +version[2] < 17 : +version[1] < 5 || +version[1] === 5 && +version[2] < 4) ? 'redirect-unsupported'
        : typeof GM_xmlhttpRequest !== 'function' ? 'request-api-missing' : null;
    const cookieApi = typeof GM === 'object' && GM !== null && typeof GM.cookie?.list === 'function' && typeof GM.cookie?.set === 'function' ? {
        list: details => GM.cookie.list(details),
        set: details => GM.cookie.set(details),
    } : typeof GM_cookie !== 'undefined' && typeof GM_cookie?.list === 'function' && typeof GM_cookie?.set === 'function' ? {
        list: details => new Promise((resolve, reject) => GM_cookie.list(details, (value, error) => error ? reject(error) : resolve(value))),
        set: details => new Promise((resolve, reject) => GM_cookie.set(details, error => error ? reject(error) : resolve())),
    } : null;
    const cookieIssue = scriptCat ? 'session-isolation-unsupported' : !cookieApi ? 'cookie-api-missing' : null;
    const check = valid => { if (!valid) throw new Error('denied'); };
    const copy = value => typeof cloneInto === 'function' ? cloneInto(value, page) : value;
    const exported = fn => typeof exportFunction === 'function' ? exportFunction(fn, page) : fn;

    function sameResource(raw, url) {
        // Only the HTTPS authority and implicit root slash may differ. Never decode or reserialize the signed path/query.
        const parts = typeof raw === 'string' && /^https:\/\/([a-z0-9.-]+)(?::443)?([/?][^\s\#]*)?$/i.exec(raw);
        if (!parts || parts[1].toLowerCase() !== url.hostname) return false;
        const target = parts[2] ?? '';
        return (target.startsWith('/') ? target : '/' + target) === url.href.slice(url.origin.length);
    }

    const headerLine = /^[!#$%&'*+.^_`|~\w-]+:/mu;
    const jsonContentType = /^content-type:[ \t]*application\/(?:[\w.+-]+\+)?json[ \t]*(?:;|\r?$)/imu;
    const bufferLength = Object.getOwnPropertyDescriptor(ArrayBuffer.prototype, 'byteLength').get;

    function rejectionJson(body, event) {
        const record = value => {
            if (!value || typeof value !== 'object') return false;
            const proto = Object.getPrototypeOf(value);
            return proto === null || Object.getPrototypeOf(proto) === null;
        };
        const member = (obj, key) => Object.getOwnPropertyDescriptor(obj, key)?.value;
        const string = value => typeof value === 'string' && value.length > 0;
        check(body !== event && record(body));
        const error = member(body, 'error');
        check((string(member(body, 'name')) && string(member(body, 'message'))) || (error !== event && record(error) &&
            (string(member(error, 'message')) || Number.isFinite(member(error, 'code')))));

        // A parsed JSON tree has only data properties; never run getters/toJSON or serialize a manager event.
        const seen = new WeakSet();
        let size = 0;
        function data(value) {
            if (typeof value === 'string') { check((size += value.length) <= limit); return value; }
            if (value === null || typeof value === 'boolean' || Number.isFinite(value)) return value;
            const array = Array.isArray(value);
            check(value !== event && (array || record(value)) && !seen.has(value) && !('toJSON' in value));
            seen.add(value);
            const keys = Object.keys(value), copy = array ? [] : Object.create(null);
            if (array) check(keys.length === value.length && keys.every((key, i) => key === String(i)));
            check(Reflect.ownKeys(value).length === keys.length + (array ? 1 : 0));
            for (const key of keys) {
                check((size += array ? 1 : key.length + 1) <= limit);
                copy[key] = data(member(value, key));
            }
            return copy;
        }
        return JSON.stringify(data(body));
    }

    function terminalResponse(response, phase, url, method, stream) {
        const noResponse = {kind: 'unavailable', detail: 'network-error'};
        const snapshot = phase === 'state';
        let status, finalUrl;
        try {
            status = response?.status;
            const ready = response?.readyState;
            const terminal = Number.isInteger(status) && status >= (snapshot ? 400 : 200) && status <= 599 &&
                (ready === 4 || !snapshot && ready === undefined);
            if (!terminal && !snapshot) return noResponse;
            finalUrl = response?.finalUrl;
            if (finalUrl !== undefined && finalUrl !== '' && !sameResource(finalUrl, url)) return {kind: 'denied', detail: 'unexpected-response-url'};
            if (!terminal) return noResponse;
        } catch { return noResponse; }
        try {
            const headers = response.responseHeaders ?? '';
            check(typeof headers === 'string');
            if (snapshot && !headerLine.test(headers)) return noResponse;
            let raw, rawFailed = false, bytes = null, text;
            try { raw = response.response; } catch { rawFailed = true; }
            if (!stream && raw && raw !== response && typeof raw === 'object') {
                try { bufferLength.call(raw); bytes = raw; } catch {} // Native brand, including other realms' buffers.
            }
            if (!bytes?.byteLength) {
                try { text = response.responseText; } catch (error) { if (raw == null) throw error; }
                if (typeof text === 'string' && text.length) bytes = null;
                else if (typeof raw === 'string') text = raw;
                else if (rawFailed) throw new Error('unreadable-response');
                else if (!bytes && status >= 400 && raw && typeof raw === 'object' &&
                    (jsonContentType.test(headers) || response.responseType === 'json')) {
                    text = rejectionJson(raw, response);
                    if (stream) check(text.length <= limit && new Blob([text]).size <= limit);
                }
            }
            // Supported managers use manual redirect. A missing finalUrl or error callback alone is not evidence of HTTP.
            if ((phase === 'error' || !finalUrl) && !headerLine.test(headers) &&
                !bytes?.byteLength && !(typeof text === 'string' && text.length)) return noResponse;
            check(phase !== 'error' || status >= 300); // An interrupted successful transfer is not a receipt.
            if (!bytes) {
                if (raw == null && text == null && (method === 'HEAD' || [204, 205, 304].includes(status) ||
                    /^content-length:[ \t]*0[ \t]*\r?$/imu.test(headers) ||
                    (status >= 300 && status < 400 && /^location:[ \t]*\S/imu.test(headers)))) text = '';
                check(typeof text === 'string' && text.length <= limit && (text.length || raw == null || typeof raw === 'string'));
                if (!stream) bytes = new TextEncoder().encode(text).buffer;
            }
            check(!bytes || bytes.byteLength <= limit);
            if (snapshot) {
                if (!(bytes?.byteLength || (stream && text.length))) return noResponse;
                if (bytes && bytes === raw) bytes = ArrayBuffer.prototype.slice.call(bytes, 0);
            }
            return {kind: 'http', status, headers, bytes, text: stream ? text : ''};
        } catch { return {kind: 'invalid-response', status, detail: 'unreadable-response'}; }
    }

    function log(id, method, url, outcome, started) {
        try {
            if (document.querySelector('meta[name="zhihu-cache-mode"]')?.content !== 'debug') return;
            const host = isZhihuHost(url.hostname) ? 'zhihu.com' : url.hostname;
            console.info(`[zhihu++/bridge] #${id} ${method} https://${host}/[redacted]`,
                {outcome, elapsedMs: Date.now() - started});
        } catch {}
    }

    function request(input, callback) {
        let handle, settled = false, submitted = false, timer, url, method, id, doneError;
        const started = Date.now();
        const emit = event => callback(copy(event));
        const finish = event => {
            if (settled) return;
            settled = true;
            doneError = null;
            clearTimeout(timer);
            active.delete(abort);
            if (!trustedPage()) event = {kind: submitted ? 'uncertain' : 'denied', detail: 'entry-changed'};
            if (submitted && event.kind !== 'http' && event.kind !== 'invalid-response') event.kind = 'uncertain';
            let outgoing;
            try { outgoing = copy(event); }
            catch {
                event = {kind: 'invalid-response', status: event.status, detail: 'unreadable-response'};
                outgoing = copy(event);
            }
            if (url && id) log(id, method, url, event.kind === 'http' ? event.status : event.kind, started);
            callback(outgoing);
        };
        const stop = event => { try { finish(event); } finally { handle?.abort(); } };
        const abort = () => stop({kind: 'cancelled'});
        try {
            check(trustedPage() && typeof callback === 'function' && input && typeof input === 'object');
            if (readIssue) { finish({kind: 'unsupported', detail: readIssue}); return copyHandle(abort); }
            const target = input.url;
            url = new URL(target);
            check(url.protocol === 'https:' && (isZhihuHost(url.hostname) || uploadHosts.has(url.hostname)) &&
                !url.username && !url.password && !url.hash && (!url.port || url.port === '443') && sameResource(target, url));
            method = input.method;
            check(['GET', 'HEAD', 'POST', 'PUT', 'PATCH', 'DELETE', 'OPTIONS'].includes(method));
            const headers = Object.fromEntries(Object.entries(input.headers ?? {}).map(([name, value]) => {
                check(/^[!#$%&'*+.^_`|~\w-]+$/u.test(name) && typeof value === 'string' && !/[\r\n\0]/u.test(value));
                check(!/^(?:host|cookie|set-cookie|connection|content-length|proxy-.*)$/iu.test(name));
                return [name, value];
            }));
            check(typeof input.cookie === 'string' && input.cookie.length <= 65536 && !/[\r\n\0]/u.test(input.cookie));
            const cookie = input.cookie;
            check(!cookie || isZhihuHost(url.hostname));
            if (cookie && scriptCat) { finish({kind: 'unsupported', detail: cookieIssue}); return copyHandle(abort); }
            const body = input.body;
            check(body == null || Object.prototype.toString.call(body) === '[object ArrayBuffer]' && body.byteLength <= limit);
            const stream = input.stream === true;
            const timeout = Number.isFinite(input.timeout) && input.timeout > 0 ? input.timeout : 60000;
            id = ++sequence;
            active.add(abort);
            log(id, method, url, 'request', started);
            const complete = (response, phase) => {
                if (settled) return;
                if (!trustedPage()) return abort();
                if (phase === 'state') {
                    if (doneError?.kind === 'denied') return;
                    const candidate = terminalResponse(response, phase, url, method, stream);
                    doneError = candidate.kind === 'http' || candidate.kind === 'denied' ? candidate : null;
                } else if (doneError?.kind === 'denied' || (phase === 'error' && response === undefined && doneError)) {
                    finish(doneError);
                } else finish(terminalResponse(response, phase, url, method, stream));
            };
            timer = setTimeout(() => stop({kind: 'unavailable', detail: 'timeout'}), timeout);
            submitted = !['GET', 'HEAD', 'OPTIONS'].includes(method);
            handle = GM_xmlhttpRequest({
                method, url: url.href, headers, cookie: cookie || undefined,
                ...(body == null || body.byteLength === 0 ? {} : {data: new Blob([body])}),
                anonymous: true, redirect: 'manual', nocache: true, timeout,
                responseType: stream ? 'text' : 'arraybuffer',
                onabort: () => finish({kind: 'cancelled', detail: 'cancelled'}),
                onreadystatechange: response => complete(response, 'state'),
                onerror: response => complete(response, 'error'),
                onload: response => complete(response, 'load'),
                ontimeout: () => finish({kind: 'unavailable', detail: 'timeout'}),
                onprogress: response => {
                    if (settled || doneError?.kind === 'denied') return;
                    if (!trustedPage()) return abort();
                    if (response.loaded > limit) return abort();
                    const finalUrl = response.finalUrl;
                    if (finalUrl === undefined || finalUrl === '') return;
                    if (!sameResource(finalUrl, url)) return stop({kind: 'denied', detail: 'unexpected-response-url'});
                    if (stream && Number.isInteger(response.status) && response.status >= 200 && response.status < 300) {
                        const text = response.responseText;
                        if (typeof text === 'string') {
                            if (text.length > limit) return abort();
                            emit({kind: 'stream', status: response.status, headers: response.responseHeaders ?? '', text});
                        }
                    }
                },
            });
            if (settled) handle?.abort();
        } catch { finish({kind: 'denied', detail: 'invalid-request'}); }
        return copyHandle(abort);
    }

    function copyHandle(abort) {
        const handle = typeof cloneInto === 'function' ? cloneInto({}, page) : {};
        handle.abort = exported(abort);
        return handle;
    }

    function cookies(action, values, callback) {
        (async () => {
            check(trustedPage());
            if (cookieIssue) return callback(false, cookieIssue);
            if (action === 'list') {
                const records = await cookieApi.list({url: cookieUrl});
                check(trustedPage() && Array.isArray(records));
                const result = Object.fromEntries(records.filter(c => c.domain === 'www.zhihu.com' || c.domain === '.www.zhihu.com' || c.domain === '.zhihu.com' || c.domain === 'zhihu.com')
                    .map(c => [c.name, c.value]));
                callback(true, JSON.stringify(result));
            } else {
                check(action === 'set' && values && typeof values === 'object' && !Array.isArray(values));
                const entries = Object.entries(values);
                check(entries.length <= 64);
                for (const [name, value] of entries) {
                    check(/^[!#$%&'*+.^_`|~\w-]{1,128}$/u.test(name) && typeof value === 'string' && value.length <= 16384 && !/[\x00-\x20\x7f;,]/u.test(value));
                }
                for (const [name, value] of entries) {
                    check(trustedPage());
                    await cookieApi.set({url: cookieUrl, name, value, path: '/', secure: true, httpOnly: name === 'z_c0'});
                }
                check(trustedPage());
                callback(true, '');
            }
        })().catch(() => callback(false, 'cookie-operation-failed'));
    }

    const bridge = typeof cloneInto === 'function' ? cloneInto({}, page) : {};
    bridge.status = exported(() => { check(trustedPage()); return JSON.stringify({protocol: 2, readIssue, cookieIssue}); });
    bridge.request = exported(request);
    bridge.cookies = exported(cookies);
    Object.defineProperty(page, 'zhihuBridge', {value: Object.freeze(bridge), configurable: true});
    const installedBridge = page.zhihuBridge;
    window.addEventListener('pagehide', () => { for (const abort of [...active]) abort(); });
})();
