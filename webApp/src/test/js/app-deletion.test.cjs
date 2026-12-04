/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
'use strict';
const assert = require('node:assert/strict');
const {webcrypto} = require('node:crypto');
const {readFileSync} = require('node:fs');
const {resolve} = require('node:path');
const {test} = require('node:test');
const vm = require('node:vm');

const source = file => readFileSync(resolve(__dirname, '../../wasmJsMain/resources', file), 'utf8');

function deferred() {
    let resolve;
    const promise = new Promise(done => { resolve = done; });
    return {promise, resolve};
}

function dispatch(target, type, fields) {
    target.dispatchEvent(Object.assign(new Event(type), fields));
}

// A microtask reply keeps the whole prepare handshake deterministic without a real worker or ports.
class ReplyChannel {
    port1 = {close() { this.onmessage = null; }};
    port2 = {postMessage: data => queueMicrotask(() => this.port1.onmessage?.({data})), close() {}};
}

test('deletion drains a pending receipt write, blocks late clicks and preserves the neighboring scope', {timeout: 5000}, async () => {
    const scope = 'https://fixture.test/app/';
    const scriptURL = scope + 'zhihu-notifications-sw.js';
    const clickDb = 'zhihu-notification-clicks-v1:/app/', otherDb = 'zhihu-notification-clicks-v1:/other/';
    const ownCache = 'zhihu++:app:v1:%2Fapp%2F:meta', otherCache = 'zhihu++:app:v1:%2Fother%2F:meta';
    const otherRows = new Map([['keep', true]]), otherEntries = new Map([['keep', 'synthetic metadata']]);
    const databases = new Map([[otherDb, otherRows]]);
    const stored = new Map([[ownCache, new Map()], [otherCache, otherEntries]]);
    const values = new Map();
    const started = deferred(), commit = deferred(), preparing = deferred();
    let opens = 0;
    const indexedDB = {
        async databases() { return [...databases.keys()].map(name => ({name})); },
        open(name) {
            opens++;
            const request = {};
            queueMicrotask(() => {
                if (!databases.has(name)) databases.set(name, new Map());
                const rows = databases.get(name);
                request.result = {
                    close() {},
                    transaction() {
                        const tx = {objectStore: () => ({put(value, key) {
                            started.resolve();
                            void commit.promise.then(() => { rows.set(key, value); tx.oncomplete(); });
                            return {result: key};
                        }})};
                        return tx;
                    },
                };
                request.onsuccess();
            });
            return request;
        },
        deleteDatabase(name) {
            const request = {};
            queueMicrotask(() => { databases.delete(name); request.onsuccess(); });
            return request;
        },
    };
    const caches = {
        async has(name) { return stored.has(name); },
        async keys() { return [...stored.keys()]; },
        async delete(name) { return stored.delete(name); },
        async open(name) {
            if (!stored.has(name)) stored.set(name, new Map());
            return {async put(url, response) { stored.get(name).set(url, await response.text()); }};
        },
    };
    const storage = {get length() { return values.size; }, key: i => [...values.keys()][i],
        getItem: key => values.get(key) ?? null, setItem: (key, value) => values.set(key, value), removeItem: key => values.delete(key)};

    const window = new EventTarget(), worker = new EventTarget(), serviceWorker = new EventTarget();
    const client = {id: 'app', type: 'window', frameType: 'top-level', url: scope,
        postMessage(data, ports) { dispatch(serviceWorker, 'message', {source: active, data, ports}); }};
    const active = {scriptURL, postMessage(data, ports) {
        dispatch(worker, 'message', {source: client, data, ports, waitUntil() { preparing.resolve(); }});
    }};
    const registration = {scope, active, async getNotifications() { return []; }, async unregister() { registered = false; return true; }};
    let registered = true, lifetime;
    serviceWorker.getRegistrations = async () => registered ? [registration] : [];
    worker.location = {href: scriptURL};
    worker.clients = {async matchAll() { return [client]; }};
    const globals = {URL, Response, caches, indexedDB, MessageChannel: ReplyChannel, setTimeout, clearTimeout};
    const workerContext = vm.createContext({...globals, self: worker, crypto: webcrypto,
        importScripts() { vm.runInContext(source('zhihu-app-cache.js'), workerContext); }});
    vm.runInContext(source('zhihu-notifications-sw.js'), workerContext);
    vm.runInNewContext(source('zhihu-app-deletion.js'), {...globals, window, location: {href: scope}, localStorage: storage, AbortController,
        document: {documentElement: {lang: 'en'}, addEventListener() {}, getElementById: () => null, body: {appendChild() {}},
            createElement: () => ({style: {}, setAttribute() {}, replaceChildren() {}, appendChild() {}})},
        BroadcastChannel: class { addEventListener() {} postMessage() {} },
        navigator: {
            serviceWorker,
            // One tab owns the shared lifetime lock; exclusive cleanup can run only once shutdown releases it.
            locks: {request(_name, options, run) {
                if (options.mode === 'shared') return lifetime = run({});
                return options.signal ? lifetime.then(() => run({})) : run({});
            }},
            storage: {async getDirectory() {
                return {async getDirectoryHandle() { throw new DOMException('No model directory in fixture', 'NotFoundError'); }};
            }},
        },
    });
    const gate = window.zhihuAppDeletion;
    assert.equal(await gate.ready, true);
    assert.equal(gate.launching(), true);
    let hostStopped = false;
    gate.attachHost(() => { hostStopped = !gate.canWrite(); });

    const receipt = 'zhihu-web-v1-' + 'a'.repeat(64);
    function click() {
        let job;
        dispatch(worker, 'notificationclick', {action: '', notification: {tag: receipt, data: {receipt}, close() {}},
            waitUntil(promise) { job = promise; }});
        assert.ok(job);
        return job;
    }
    const writing = click();
    await started.promise;
    const removal = gate.remove();
    try {
        assert.equal(await Promise.race([preparing.promise.then(() => true), removal.then(() => false)]), true);
        // Let any cleanup incorrectly bypassing the pending transaction run before allowing it to commit.
        await new Promise(resolve => setImmediate(resolve));
        assert.equal(hostStopped, true);
        assert.equal(databases.has(clickDb), true);
        assert.equal(stored.has(ownCache), true);
    } finally {
        commit.resolve();
        await Promise.all([writing, removal]);
    }

    assert.equal(storage.getItem('zhihu++:app-deletion:v1'), 'deleted:%2Fapp%2F');
    assert.equal(gate.canWrite(), false);
    assert.equal(stored.has(ownCache), false);
    assert.equal(databases.has(clickDb), false);
    await click();
    assert.equal(opens, 1);
    assert.equal(databases.has(clickDb), false);
    assert.equal(databases.get(otherDb)?.get('keep'), true);
    assert.equal(stored.get(otherCache)?.get('keep'), 'synthetic metadata');
});
