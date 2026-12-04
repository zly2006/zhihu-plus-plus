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

import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {test} from 'node:test';
import {runInNewContext} from 'node:vm';

const source = await readFile(new URL('./zhihu-web-bridge.user.js', import.meta.url), 'utf8');
const entry = 'http://127.0.0.1:8080/';
const accountUrl = 'https://www.zhihu.com/api/v4/me';
const uploadUrl = 'https://upload-oss.vzuu.com/fixture';

function install(href = entry, framed = false) {
    const page = new EventTarget(), requests = [];
    page.top = framed ? {} : page;
    runInNewContext(source, {
        window: page, unsafeWindow: page, location: new URL(href), URL, TextEncoder,
        document: {querySelector: () => null},
        GM_info: {scriptHandler: 'Tampermonkey', version: '5.5.1'},
        setTimeout: (fn, ms) => setTimeout(fn, ms).unref(), clearTimeout,
        GM_xmlhttpRequest(options) {
            const request = {options, aborted: false};
            requests.push(request);
            return {abort() { request.aborted = true; options.onabort(); }};
        },
    });
    return {page, requests};
}

function send(page, input) {
    const replies = [];
    page.zhihuBridge.request({url: accountUrl, method: 'GET', cookie: '', ...input}, reply => replies.push(reply));
    return replies;
}

test('the bridge rejects untrusted entries and URLs and confines account cookies to Zhihu', () => {
    assert.equal(install(entry + 'untrusted/').page.zhihuBridge, undefined);
    assert.equal(install(entry, true).page.zhihuBridge, undefined);

    const {page, requests} = install();
    const cookie = 'z_c0=synthetic-session';
    assert.equal(send(page, {url: 'https://www.zhihu.com.fixture.invalid/api/v4/me'})[0]?.kind, 'denied');
    assert.equal(send(page, {url: uploadUrl, cookie})[0]?.kind, 'denied');
    assert.equal(send(page, {url: uploadUrl, headers: {Cookie: cookie}})[0]?.kind, 'denied');
    assert.equal(requests.length, 0);

    const replies = send(page, {cookie});
    const {options} = requests[0];
    assert.equal(options.url, accountUrl);
    assert.equal(options.cookie, cookie);
    assert.equal(options.anonymous, true);
    assert.equal(options.redirect, 'manual');
    options.onload({status: 200, finalUrl: uploadUrl, responseHeaders: 'set-cookie: ' + cookie, responseText: 'synthetic account'});
    const [reply] = replies;
    assert.equal(reply.kind, 'denied');
    assert.ok(!reply.headers && !reply.bytes && !reply.text);
});

test('a submitted POST is uncertain after cancellation or transport failure and is never resent', async () => {
    const {page, requests} = install();
    const url = 'https://www.zhihu.com/api/v4/comment_v5/answers/1/comment';
    const cancelled = send(page, {url, method: 'POST'});
    const failed = send(page, {url, method: 'POST'});
    const [pending, broken] = requests;

    broken.options.onerror();
    page.dispatchEvent(new Event('pagehide'));
    assert.equal(pending.aborted, true);

    const late = {status: 200, finalUrl: url, responseText: 'synthetic receipt'};
    pending.options.onload(late);
    broken.options.onload(late);
    await new Promise(setImmediate);

    assert.deepEqual(cancelled.map(reply => reply.kind), ['uncertain']);
    assert.deepEqual(failed.map(reply => reply.kind), ['uncertain']);
    assert.equal(requests.length, 2);
});
