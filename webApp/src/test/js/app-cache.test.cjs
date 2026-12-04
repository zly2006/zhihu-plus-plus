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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
'use strict';
const assert = require('node:assert/strict');
const {createHash, webcrypto} = require('node:crypto');
const {readFileSync} = require('node:fs');
const {resolve} = require('node:path');
const {test} = require('node:test');
const {runInNewContext} = require('node:vm');

const source = readFileSync(resolve(__dirname, '../../wasmJsMain/resources/zhihu-app-cache.js'), 'utf8');
const sha256 = value => createHash('sha256').update(value).digest('hex');

test('a digest mismatch cannot launch or serve a cached application', {timeout: 5000}, async () => {
    const scope = 'https://fixture.test/app/';
    const base = 'app-resources/1-1/';
    const entry = 'main.js', script = 'globalThis.fixture = 1;', changed = 'globalThis.fixture = 2;';
    const version = {schema: 1, versionCode: 1, versionName: '1', buildId: sha256(script).slice(0, 20)};
    const files = {'index.html': '<!doctype html>', [entry]: script};
    const assets = Object.entries(files).map(([path, body]) => ({path, bytes: Buffer.byteLength(body), sha256: sha256(body), group: 'core'}));
    const manifest = JSON.stringify({...version, base, entry, assets});
    const pointer = {...version, manifest: base + 'app-assets.json', sha256: sha256(manifest)};
    const routes = new Map([
        [scope + 'web-version.json', JSON.stringify(pointer)],
        [scope + pointer.manifest, manifest],
        ...Object.entries(files).map(([path, body]) => [scope + base + path, body]),
    ]);
    const stored = new Map(), credentials = [];
    const caches = {
        async keys() { return [...stored.keys()]; },
        async delete(name) { return stored.delete(name); },
        async open(name) {
            if (!stored.has(name)) stored.set(name, new Map());
            const entries = stored.get(name);
            return {
                async keys() { return [...entries.keys()].map(url => new Request(url)); },
                async match(url) {
                    const value = entries.get(url);
                    if (value) return new Response(value.body, {headers: value.headers});
                },
                async put(url, response) { entries.set(url, {body: await response.arrayBuffer(), headers: response.headers}); },
                async delete(request) { return entries.delete(request.url); },
            };
        },
    };
    const context = {
        URL, Response, AbortController, TextDecoder, Uint8Array, crypto: webcrypto, caches, setTimeout, clearTimeout,
        async fetch(url, options) {
            credentials.push(options.credentials);
            if (!routes.has(url)) throw new TypeError('No fixture response');
            return new Response(routes.get(url));
        },
    };
    runInNewContext(source, context);
    const Store = context.ZhihuAppCacheStore;
    assert.equal((await new Store(scope).command('original', 'begin')).launch?.entry, entry);

    // Keep Content-Length intact so only verifying the bytes detects the corruption.
    const url = scope + base + entry;
    const cached = [...stored.values()].find(entries => entries.has(url));
    cached.get(url).body = Buffer.from(changed);
    routes.set(url, changed);

    const restarted = new Store(scope);
    const rejected = await restarted.command('restart', 'begin');
    assert.equal(rejected.launch, null);
    assert.equal(rejected.snapshot.error?.code, 'integrity');
    assert.equal((await restarted.serve(new Request(url), 'restart'))?.status, 503);
    assert.ok(credentials.length > 0 && credentials.every(value => value === 'omit'));
});
