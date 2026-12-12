/* Copyright (C) 2024-2026, zly2006. SPDX-License-Identifier: AGPL-3.0-only */
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';

const marker = 'qr-scanner/scanner.mjs';
function scannerImport(text) {
    const index = text.indexOf(marker);
    assert.notEqual(index, -1, 'Generated artifact does not contain the QR scanner entry');
    // Webpack development output may wrap module source in an escaped string. Do not execute it.
    return text.slice(index, index + 2400).replaceAll('\\n', '\n').replaceAll('\\"', '"');
}
function verify(glue, bundle) {
    const generated = scannerImport(glue);
    assert.match(generated, /import\(\/\*\s*webpackIgnore:\s*true\s*\*\/\s*url\.href\)/,
        'Kotlin output dropped the QR entry webpackIgnore annotation');
    const output = scannerImport(bundle);
    assert.match(output, /\bimport\s*\(\s*(?:\/\*[^]*?\*\/\s*)?[\w$]+\.href\s*\)/,
        'QR entry was not retained as a native URL import in the Webpack bundle');
    assert.doesNotMatch(output, /__webpack_require__[^;\n]*createQrScanner/,
        'QR entry was converted into a Webpack context lookup');
    assert.match(output, /\.createQrScanner\s*\(/, 'QR entry no longer invokes the scanner module');
}

if (process.argv[2] === '--self-check') {
    const preserved = `const url = new URL("${marker}", base); import(/* webpackIgnore: true */
        url.href).then(module => module.createQrScanner(labels, done));`;
    const broken = `const url = new URL('${marker}', base); __webpack_require__("./kotlin lazy recursive referencedExports: createQrScanner")(url.href).then(module => module.createQrScanner(labels, done));`;
    verify(preserved, preserved);
    verify(preserved, preserved.replaceAll('\n', '\\n').replaceAll('"', '\\"'));
    assert.throws(() => verify(preserved.replace('/* webpackIgnore: true */', ''), preserved));
    assert.throws(() => verify(preserved, broken));
    assert.throws(() => verify('', preserved));
    console.log('PASS QR import retention checker accepts native imports and rejects context lookup artifacts');
} else {
    assert.equal(process.argv.length, 4, 'Usage: node verify-qr-scanner-bundle.mjs <generated import-object.mjs> <webpack bundle.js>');
    verify(readFileSync(process.argv[2], 'utf8'), readFileSync(process.argv[3], 'utf8'));
    console.log('PASS generated Kotlin glue and Webpack bundle retain the QR native URL import');
}
