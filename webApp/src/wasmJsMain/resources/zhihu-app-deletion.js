/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
'use strict';
(() => {
    const base = new URL('./', location.href);
    // Business stores predate path isolation. This control state must cover every Zhihu++ tab on the origin.
    const marker = 'zhihu++:app-deletion:v1';
    // Shared stores are frozen origin-wide; completion only certifies this deployment's private caches/notifications.
    const completedMarker = 'deleted:' + encodeURIComponent(base.pathname);
    const controlCache = 'zhihu++:app-deletion-control:v1';
    const controlUrl = new URL('/__zhihu_app_deletion_control__', base).href;
    const lifetimeLock = 'zhihu++:app-lifetime:v1';
    const workerUrl = new URL('zhihu-notifications-sw.js', base).href;
    let frozen = false, launched = false, host, stopping, releaseLifetime, deleting;
    let hostReady;
    const attached = new Promise(resolve => { hostReady = resolve; });
    const text = (zh, en) => /^zh(?:-|$)/i.test(document.documentElement.lang) ? zh : en;
    const disabled = () => {
        try { return frozen || localStorage.getItem(marker) !== null; } catch { return true; }
    };
    const deadline = (promise, code, ms = 15000) => {
        let timer;
        return Promise.race([promise, new Promise((_, reject) => { timer = setTimeout(() => reject(new Error(code)), ms); })])
            .finally(() => clearTimeout(timer));
    };
    const channel = typeof BroadcastChannel === 'function' ? new BroadcastChannel(marker) : null;
    const stop = () => {
        frozen = true;
        if (!stopping) stopping = (async () => {
            if (launched && !host) await attached;
            if (host) await host();
            releaseLifetime?.();
        })().catch(error => { stopping = null; throw error; });
        return stopping;
    };
    const labels = {
        coordination: ['标签页与后台任务', 'Tabs and background tasks'],
        accounts: ['账号与登录凭据', 'Accounts and sign-in credentials'],
        settings: ['设置、草稿和通知偏好', 'Settings, drafts and notification preferences'],
        history: ['阅读历史和首页缓存', 'Reading history and home feed cache'],
        rules: ['过滤规则数据库', 'Content filter database'],
        content: ['本地内容数据库', 'Local content database'],
        models: ['NLP 模型索引', 'NLP model index'],
        files: ['NLP 模型文件', 'NLP model files'],
        runtime: ['NLP 运行库缓存', 'NLP runtime cache'],
        notifications: ['通知、点击回执和通知状态', 'Notifications, click receipts and notification state'],
        application: ['应用下载与缓存元数据', 'App downloads and cache metadata'],
        worker: ['应用 Service Worker', 'App service worker'],
        control: ['停用控制标记', 'Disabled control marker'],
    };
    function landing(failed = [], busy = false) {
        document.getElementById('app')?.setAttribute('hidden', '');
        document.getElementById('boot-status')?.remove();
        let section = document.getElementById('app-deleted');
        if (!section) {
            section = document.createElement('section'); section.id = 'app-deleted';
            section.style.cssText = 'position:fixed;inset:0;z-index:2147483647;overflow:auto;padding:24px;box-sizing:border-box;background:Canvas;color:CanvasText;color-scheme:light dark;font:16px/1.6 system-ui,sans-serif';
            section.setAttribute('role', 'status'); section.setAttribute('aria-live', 'polite');
            document.body.appendChild(section);
        }
        section.replaceChildren();
        const add = (tag, value) => { const node = document.createElement(tag); node.textContent = value; section.appendChild(node); return node; };
        let complete = false;
        try { complete = localStorage.getItem(marker) === completedMarker; } catch { /* Remain disabled. */ }
        add('h1', busy ? text('正在删除知乎++本地数据…', 'Deleting Zhihu++ local data…') : complete && !failed.length ? text('知乎++已删除', 'Zhihu++ deleted') : text('知乎++已停用，删除尚未完成', 'Zhihu++ disabled — deletion incomplete'));
        add('p', text('账号、登录凭据、设置、草稿、历史、过滤规则、模型和本地内容由同站点的知乎++共享。删除不能原子回滚；失败也不会重新启用或自动刷新。', 'Accounts, sign-in credentials, settings, drafts, history, filters, models and local content are shared by Zhihu++ installations on this origin. Deletion cannot be rolled back atomically; failure never re-enables or reloads the app.'));
        add('p', complete && !failed.length
            ? text('已验证本应用业务存储及下载缓存已删除；仅保留不含用户数据的停用控制标记。刷新不会启动应用。', 'App business storage and downloaded caches have been removed and verified. Only disabled control markers without user data remain. Refreshing will not start the app.')
            : text('请先关闭同来源的其他知乎++旧版、冻结或休眠标签页，再重试删除本网站的数据。未收到已知应用标签的停止确认时不会继续删除；未注册的新旧部署无法全部自动识别。', 'Close other old, frozen or sleeping Zhihu++ tabs on this origin, then retry deleting this deployment. Known app tabs must confirm their stop; unregistered deployments cannot all be identified automatically.'));
        add('p', text('官网 Cookie、服务器数据和已导出到磁盘的文件不会删除。网站不能撤销浏览器通知权限或移除已安装的 PWA 图标，请在浏览器/系统设置中手动处理。', 'Zhihu website cookies, server data and files already exported to disk are untouched. Websites cannot revoke browser notification permission or remove installed PWA icons; manage those in browser/system settings.'));
        if (failed.length) add('p', text('未完成类别：', 'Incomplete categories: ') + failed.map(key => text(...(labels[key] || labels.coordination))).join(' / '));
        if (!busy) {
            const button = add('button', complete && !failed.length ? text('明确重新启用知乎++', 'Re-enable Zhihu++') : text('重试删除', 'Retry deletion'));
            button.type = 'button'; button.style.cssText = 'padding:10px 20px;font:inherit;cursor:pointer';
            button.onclick = () => { if (complete && !failed.length) void enable(); else void remove(); };
        }
    }
    async function freezeAndShow() {
        if (!disabled()) return;
        landing([], true);
        try { await deadline(stop(), 'coordination'); landing(); } catch { landing(['coordination']); }
    }
    channel?.addEventListener('message', event => { if (event.data === 'stop') void freezeAndShow(); });
    window.addEventListener('storage', event => { if (event.key === marker && event.newValue !== null) void freezeAndShow(); });
    // Every storage entry point also checks the marker synchronously, before BFCache resume callbacks can write.
    window.addEventListener('pageshow', () => { if (disabled()) void freezeAndShow(); }, true);
    document.addEventListener('resume', () => { if (disabled()) void freezeAndShow(); }, true);
    navigator.serviceWorker?.addEventListener('message', async event => {
        if (event.data?.type !== 'zhihu-app-stop-v1' || !event.ports[0] || !disabled()) return;
        const url = event.source?.scriptURL;
        if (!url || !(await appScopes()).some(scope => new URL('zhihu-notifications-sw.js', scope).href === url)) return;
        const port = event.ports[0];
        stop().then(() => { port.postMessage({protocol: 1, scope: base.href, stopped: true}); port.close(); landing(); }, () => { port.postMessage({protocol: 1, scope: base.href, stopped: false}); port.close(); });
    });
    const ready = (async () => {
        if (disabled()) { landing(); return false; }
        if (!navigator.locks) return true; // Running is allowed, destructive operations remain unavailable.
        return new Promise((resolve, reject) => {
            navigator.locks.request(lifetimeLock, {mode: 'shared'}, async () => {
                if (disabled()) { landing(); resolve(false); return; }
                await new Promise(release => { releaseLifetime = release; resolve(true); });
            }).catch(reject);
        });
    })();
    async function appScopes() {
        return (await navigator.serviceWorker.getRegistrations()).filter(reg => {
            const scope = new URL(reg.scope);
            const workers = [reg.active, reg.waiting, reg.installing].filter(Boolean);
            return scope.origin === base.origin && scope.href === new URL('./', scope).href && workers.length > 0 &&
                workers.every(worker => worker.scriptURL === new URL('zhihu-notifications-sw.js', scope).href);
        }).map(reg => reg.scope);
    }
    async function rpc(worker, action) {
        const scopes = await appScopes();
        return deadline(new Promise((resolve, reject) => {
            const message = new MessageChannel();
            const timer = setTimeout(() => { message.port1.close(); reject(new Error('coordination')); }, 14000);
            message.port1.onmessage = event => {
                clearTimeout(timer); message.port1.close();
                if (event.data?.protocol === 1 && event.data.ok === true) resolve(); else reject(new Error('coordination'));
            };
            worker.postMessage({type: 'zhihu-app-delete-v1', action, scopes}, [message.port2]);
        }), 'coordination');
    }
    async function registration() {
        const registrations = await navigator.serviceWorker.getRegistrations();
        const reg = registrations.find(value => value.scope === base.href);
        if (!reg) return null;
        if ([reg.active, reg.waiting, reg.installing].some(worker => worker && worker.scriptURL !== workerUrl)) throw new Error('coordination');
        return reg;
    }
    async function observer() {
        let reg = await registration();
        if (!reg) reg = await navigator.serviceWorker.register(workerUrl, {scope: base.href, updateViaCache: 'none'});
        if (!reg.active) await deadline(new Promise((resolve, reject) => {
            const worker = reg.installing || reg.waiting;
            if (!worker) { reject(new Error('coordination')); return; }
            const changed = () => {
                if (worker.state === 'activated') { worker.removeEventListener('statechange', changed); resolve(); }
                else if (worker.state === 'redundant') { worker.removeEventListener('statechange', changed); reject(new Error('coordination')); }
            };
            worker.addEventListener('statechange', changed); changed();
        }), 'coordination');
        if (!reg.active || reg.active.scriptURL !== workerUrl || reg.waiting || reg.installing) throw new Error('coordination');
        return reg;
    }
    async function exclusive(action) {
        const controller = new AbortController();
        const timer = setTimeout(() => controller.abort(), 15000);
        try {
            return await navigator.locks.request(lifetimeLock, {signal: controller.signal}, async () => { clearTimeout(timer); return action(); });
        } finally { clearTimeout(timer); }
    }
    function eraseKeys(matches) {
        const keys = Array.from({length: localStorage.length}, (_, index) => localStorage.key(index)).filter(key => key && matches(key));
        for (const key of keys) localStorage.removeItem(key);
        for (let i = 0; i < localStorage.length; i++) if (matches(localStorage.key(i))) throw new Error('remaining');
    }
    async function eraseDatabase(name) {
        await deadline(new Promise((resolve, reject) => {
            const request = indexedDB.deleteDatabase(name);
            request.onsuccess = () => resolve();
            request.onerror = request.onblocked = () => reject(new Error('blocked'));
        }), 'blocked');
        if (indexedDB.databases && (await indexedDB.databases()).some(db => db.name === name)) throw new Error('remaining');
    }
    async function eraseCaches(prefix) {
        for (const name of await caches.keys()) if (name.startsWith(prefix)) await caches.delete(name);
        if ((await caches.keys()).some(name => name.startsWith(prefix))) throw new Error('remaining');
    }
    async function eraseComposeResources() {
        // CMP 1.13 ResourceWebCache.web.kt shares this cache across applications; ownership is the request URL, not the cache name.
        const name = 'compose_web_resources_cache';
        if (!await caches.has(name)) return;
        const owned = request => {
            const url = new URL(request.url);
            if (url.origin !== base.origin || !url.pathname.startsWith(base.pathname)) return false;
            const path = url.pathname.slice(base.pathname.length);
            return /^composeResources\/.+/.test(path) || /^app-resources\/[1-9][0-9]*-[A-Za-z0-9][A-Za-z0-9._-]{0,63}\/composeResources\/.+/.test(path);
        };
        const cache = await caches.open(name);
        for (const request of await cache.keys()) if (owned(request)) await cache.delete(request);
        const remaining = await cache.keys();
        if (remaining.some(owned)) throw new Error('remaining');
        if (remaining.length === 0) {
            await caches.delete(name);
            if (await caches.has(name)) {
                const recreated = await caches.open(name);
                if ((await recreated.keys()).some(owned)) throw new Error('remaining');
            }
        }
    }
    async function eraseModels() {
        if (!navigator.storage?.getDirectory) throw new Error('unavailable');
        const root = await navigator.storage.getDirectory();
        try {
            const directory = await root.getDirectoryHandle('zhihu-offline-nlp-v1');
            // The worker holds a per-model Web Lock through download/verification and closes its OPFS handle before releasing it.
            for await (const name of directory.keys()) {
                const controller = new AbortController();
                const timer = setTimeout(() => controller.abort(), 15000);
                try { await navigator.locks.request('zhihu++:offline-nlp:v1:' + name, {signal: controller.signal}, () => directory.removeEntry(name, {recursive: true})); }
                finally { clearTimeout(timer); }
            }
            await root.removeEntry('zhihu-offline-nlp-v1', {recursive: true});
        } catch (error) { if (error.name !== 'NotFoundError') throw error; }
        try { await root.getDirectoryHandle('zhihu-offline-nlp-v1'); } catch (error) { if (error.name === 'NotFoundError') return; throw error; }
        throw new Error('remaining');
    }
    async function purge(reg) {
        const failed = [];
        const category = async (name, action) => { try { await action(); } catch { failed.push(name); } };
        await category('accounts', () => eraseKeys(key => key === 'zhihu++:accounts:v1'));
        await category('settings', () => eraseKeys(key => key.startsWith('zhihu++:settings:') || key.startsWith('zhihu++:notifications:')));
        await category('history', () => eraseKeys(key => key === 'zhihu++:file:history.json' || /^zhihu\+\+:file:home_feed_startup_cache_(server|android|local|mixed)_(guest|[0-9a-f]{32})\.json$/.test(key)));
        await category('rules', () => eraseDatabase('zhihu-plus-content-filter'));
        await category('content', () => eraseDatabase('zhihu-plus-local-content'));
        await category('models', () => eraseDatabase('zhihu++:offline-nlp:v1'));
        await category('files', eraseModels);
        await category('runtime', () => eraseCaches('zhihu++:offline-nlp-runtime:'));
        await category('notifications', async () => {
            for (const notification of await reg.getNotifications()) if (/^zhihu-web-v1-[0-9a-f]{64}$/.test(notification.tag)) notification.close();
            if ((await reg.getNotifications()).some(item => /^zhihu-web-v1-[0-9a-f]{64}$/.test(item.tag))) throw new Error('remaining');
            const prefix = 'zhihu-system-notifications:v1:' + base.pathname + ':';
            eraseKeys(key => key === prefix + 'state' || key === prefix + 'read-revision' || key.startsWith(prefix + 'probe:'));
            await eraseDatabase('zhihu-notification-clicks-v1:' + base.pathname);
        });
        await category('application', async () => {
            await eraseCaches('zhihu++:app:v1:' + encodeURIComponent(base.pathname) + ':');
            await eraseComposeResources();
        });
        // Unregister only this exact registration, after its producer tasks have acknowledged their drain.
        if (!failed.length) await category('worker', async () => {
            await reg.unregister();
            if (await registration()) throw new Error('remaining');
        });
        if (!failed.length) await category('control', () => {
            localStorage.setItem(marker, completedMarker);
            if (localStorage.getItem(marker) !== completedMarker) throw new Error('remaining');
        });
        return failed;
    }
    async function remove() {
        if (deleting) return deleting;
        deleting = (async () => {
            if (!navigator.locks || !channel || !navigator.serviceWorker || !globalThis.caches || !globalThis.indexedDB) { landing(['coordination']); return; }
            await navigator.locks.request(marker + ':coordinator', {ifAvailable: true}, async lock => {
                if (!lock) { landing(['coordination']); return; }
                try {
                    localStorage.setItem(marker, 'disabled');
                    frozen = true;
                    // SWs cannot read localStorage. This cache contains only the constant disabled bit, never metadata or user data.
                    const control = await caches.open(controlCache);
                    await control.put(controlUrl, new Response('disabled'));
                    channel.postMessage('stop');
                    landing([], true);
                    await deadline(stop(), 'coordination');
                    const reg = await observer();
                    await rpc(reg.active, 'prepare');
                    const failed = await exclusive(async () => {
                        // A second client census closes the race with pages opened during the first handshake.
                        await rpc(reg.active, 'prepare');
                        return purge(reg);
                    });
                    landing(failed);
                } catch { landing(['coordination']); }
            });
        })().catch(() => landing(['coordination'])).finally(() => { deleting = null; });
        return deleting;
    }
    async function enable() {
        try {
            if (localStorage.getItem(marker) !== completedMarker) throw new Error('incomplete');
            await navigator.locks.request(marker + ':coordinator', {ifAvailable: true}, async lock => {
                if (!lock) throw new Error('busy');
                await exclusive(async () => {
                    await caches.delete(controlCache);
                    if (await caches.has(controlCache)) throw new Error('remaining');
                    localStorage.removeItem(marker);
                    location.reload(); // Only this explicit user action may bootstrap again.
                });
            });
        } catch {
            // Removing two control markers is not atomic either; a failed re-enable must go back through deletion verification.
            try { localStorage.setItem(marker, 'disabled'); } catch { /* Storage denial itself keeps canWrite false. */ }
            try { await (await caches.open(controlCache)).put(controlUrl, new Response('disabled')); } catch { /* Report, never reload. */ }
            landing(['control']);
        }
    }
    const available = !!(navigator.locks && channel && navigator.serviceWorker && globalThis.caches && globalThis.indexedDB && navigator.storage?.getDirectory);
    window.zhihuAppDeletion = Object.freeze({ready, available, canWrite: () => !disabled(), remove,
        launching() { if (disabled()) return false; launched = true; return true; },
        attachHost(callback) { if (host) throw new Error('Deletion host already attached'); host = callback; hostReady(); },
    });
})();
