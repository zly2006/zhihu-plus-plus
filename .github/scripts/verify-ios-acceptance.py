#!/usr/bin/env python3
# Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
# Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
#
# This program is free software: you can redistribute it and/or modify
# it under the terms of the GNU Affero General Public License as published by
# the Free Software Foundation (version 3 only).
#
# This program is distributed in the hope that it will be useful,
# but WITHOUT ANY WARRANTY; without even the implied warranty of
# MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
# GNU Affero General Public License for more details.
#
# You should have received a copy of the GNU Affero General Public License
# along with this program.  If not, see <https://www.gnu.org/licenses/>.
"""Opt-in hosted builds and acceptance; only simulator-test launches an isolated Simulator."""

import argparse
import json
import os
import platform
import plistlib
import re
import shlex
import shutil
import signal
import subprocess
import sys
import tarfile
import tempfile
import time
import xml.etree.ElementTree as ET
from contextlib import suppress
from hashlib import file_digest
from pathlib import Path, PurePosixPath
from zipfile import ZipFile

TEST_TARGET = 'IOSAcceptanceTests'
BUNDLE_ID = 'com.github.zly2006.zhihu.ios'
KATEX_MAIN_FONT = Path('composeResources/com.hrm.latex.fonts.katex.resources/font/katex_main_regular.ttf')
SWIFT_TEST = r'''
import XCTest

final class IOSAcceptanceTests: XCTestCase {
    private let app = XCUIApplication(bundleIdentifier: "com.github.zly2006.zhihu.ios")

    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    private func evidence(_ name: String, screenshot: Bool = false) {
        let tree = XCTAttachment(string: app.debugDescription)
        tree.name = name + "-accessibility"
        tree.lifetime = .keepAlways
        add(tree)
        if screenshot {
            let image = XCTAttachment(screenshot: app.screenshot())
            image.name = name
            image.lifetime = .keepAlways
            add(image)
        }
    }

    private func node(_ tag: String) -> XCUIElement {
        let matches = app.descendants(matching: .any).matching(identifier: tag)
        let element = matches.firstMatch
        let exists = element.exists || element.waitForExistence(timeout: 20)
        if !exists { evidence("missing-" + tag, screenshot: true) }
        XCTAssertTrue(exists, "Missing accessibility identifier: \(tag)")
        let count = matches.count
        if count != 1 { evidence("ambiguous-" + tag, screenshot: true) }
        XCTAssertEqual(count, 1, "Ambiguous accessibility identifier: \(tag)")
        return element
    }

    private func wait(_ predicate: NSPredicate, for element: XCUIElement, timeout: TimeInterval, message: String) {
        // 已满足的状态不进入轮询；完整无障碍树只在失败或显式检查点采集。
        let satisfied = predicate.evaluate(with: element) ||
            XCTWaiter.wait(for: [XCTNSPredicateExpectation(predicate: predicate, object: element)], timeout: timeout) == .completed
        if !satisfied { evidence("failed-state", screenshot: true) }
        XCTAssertTrue(satisfied, message)
    }

    private func state(_ tag: String, _ value: String) {
        let element = node(tag)
        let predicate = NSPredicate { _, _ in
            element.exists && (element.label + " " + String(describing: element.value ?? "")).contains(value)
        }
        wait(predicate, for: element, timeout: 15, message: "Missing accessibility state \(value) for \(tag)")
    }

    private func tap(_ tag: String) {
        let element = node(tag)
        let hittable = NSPredicate { _, _ in element.exists && element.isHittable }
        wait(hittable, for: element, timeout: 15, message: "Semantic target is not hittable: \(tag)")
        element.tap()
    }

    func testGuestNavigation() {
        app.launchArguments += ["-AppleLanguages", "(zh-Hans)", "-AppleLocale", "zh_CN"]
        app.launch()
        defer {
            evidence("final", screenshot: true)
            app.terminate()
        }
        for index in 1...3 {
            let tag = "login_notice_step_\(index)"
            // The expanded row contains links; toggle through its real title instead of the whole row's center.
            let titleTag = tag + "_title"
            state(tag, "已收起")
            tap(titleTag)
            state(tag, "已展开")
            if index == 1 { evidence("notice-expanded", screenshot: true) }
            tap(titleTag)
            state(tag, "已收起")
        }
        let confirm = node("login_notice_confirm")
        let initiallyEnabled = confirm.isEnabled
        if initiallyEnabled { evidence("notice-confirm-enabled-too-early", screenshot: true) }
        XCTAssertFalse(initiallyEnabled)
        tap("login_notice_agreement")
        let enabled = NSPredicate(format: "enabled == true")
        wait(enabled, for: confirm, timeout: 10, message: "Notice confirmation did not become enabled")
        tap("login_notice_confirm")
        tap("login_guest")
        tap("home_account_button")
        tap("accountSettings.appearance")
        _ = node("appearance_settings_back_button")
        evidence("guest-appearance", screenshot: true)
        tap("appearance_settings_back_button")
        let gone = NSPredicate(format: "exists == false")
        let back = app.descendants(matching: .any).matching(identifier: "appearance_settings_back_button").firstMatch
        wait(gone, for: back, timeout: 10, message: "Appearance back button did not disappear")
        // The home account sheet dismisses before opening Appearance; back restores its home entry.
        let account = node("home_account_button")
        let restored = NSPredicate { _, _ in account.exists && account.isHittable }
        wait(restored, for: account, timeout: 15, message: "Appearance back did not restore the hittable home account entry")
        evidence("guest-returned", screenshot: true)
    }
}
'''


def add_test_target(project, source):
    """A fixed UI-test overlay, with no production build-setting changes."""
    objects = project['objects']
    owner = objects[project['rootObject']]
    app_ids = [key for key in owner['targets'] if objects[key].get('productType') == 'com.apple.product-type.application']
    if len(app_ids) != 1 or objects[app_ids[0]]['name'] != 'ZhihuPlusPlus':
        raise RuntimeError('Expected the single ZhihuPlusPlus application target')
    app_id = app_ids[0]
    ids = [f'FA{i:022X}' for i in range(10)]
    if any(key in objects for key in ids):
        raise RuntimeError('Temporary XCTest object IDs collide with the application project')
    target, product, file_ref, build_file, sources, frameworks, config, configs, dependency, proxy = ids
    objects.update({
        target: dict(isa='PBXNativeTarget', name=TEST_TARGET, productName=TEST_TARGET,
                     productType='com.apple.product-type.bundle.ui-testing', productReference=product,
                     buildConfigurationList=configs, buildPhases=[sources, frameworks], buildRules=[], dependencies=[dependency]),
        product: dict(isa='PBXFileReference', explicitFileType='wrapper.cfbundle', path=TEST_TARGET + '.xctest', sourceTree='BUILT_PRODUCTS_DIR'),
        file_ref: dict(isa='PBXFileReference', lastKnownFileType='sourcecode.swift', path=str(source), sourceTree='<absolute>'),
        build_file: dict(isa='PBXBuildFile', fileRef=file_ref),
        sources: dict(isa='PBXSourcesBuildPhase', buildActionMask=2147483647, files=[build_file], runOnlyForDeploymentPostprocessing=0),
        frameworks: dict(isa='PBXFrameworksBuildPhase', buildActionMask=2147483647, files=[], runOnlyForDeploymentPostprocessing=0),
        config: dict(isa='XCBuildConfiguration', name='Debug', buildSettings={
            'SDKROOT': 'iphonesimulator', 'SUPPORTED_PLATFORMS': 'iphonesimulator', 'ARCHS': 'arm64',
            'IPHONEOS_DEPLOYMENT_TARGET': '16.0', 'TARGETED_DEVICE_FAMILY': '1,2', 'SWIFT_VERSION': '5.0',
            'CLANG_ENABLE_MODULES': 'YES', 'GENERATE_INFOPLIST_FILE': 'YES',
            'PRODUCT_NAME': '$(TARGET_NAME)', 'PRODUCT_BUNDLE_IDENTIFIER': BUNDLE_ID + '.acceptance',
            'TEST_TARGET_NAME': 'ZhihuPlusPlus',
            'LD_RUNPATH_SEARCH_PATHS': ['$(inherited)', '@executable_path/Frameworks', '@loader_path/Frameworks'],
        }),
        configs: dict(isa='XCConfigurationList', buildConfigurations=[config], defaultConfigurationIsVisible=0, defaultConfigurationName='Debug'),
        dependency: dict(isa='PBXTargetDependency', target=app_id, targetProxy=proxy),
        proxy: dict(isa='PBXContainerItemProxy', containerPortal=project['rootObject'], proxyType=1, remoteGlobalIDString=app_id, remoteInfo='ZhihuPlusPlus'),
    })
    owner['targets'].append(target)
    owner.setdefault('attributes', {}).setdefault('TargetAttributes', {})[target] = {'TestTargetID': app_id}
    objects[owner['mainGroup']]['children'].append(file_ref)
    objects[owner['productRefGroup']]['children'].append(product)
    return target


def add_test_action(scheme, target, project_path):
    # SRCROOT points at production sources; scheme buildables must still resolve to the temporary project.
    container = 'container:' + project_path.as_posix()
    for buildable in scheme.iter('BuildableReference'):
        buildable.set('ReferencedContainer', container)
    reference = dict(BuildableIdentifier='primary', BlueprintIdentifier=target, BuildableName=TEST_TARGET + '.xctest',
                     BlueprintName=TEST_TARGET, ReferencedContainer=container)
    entries = scheme.find('BuildAction/BuildActionEntries')
    if entries is None or scheme.find('TestAction') is not None:
        raise RuntimeError('Unexpected production scheme; refuse to replace existing tests')
    entry = ET.SubElement(entries, 'BuildActionEntry', buildForTesting='YES', buildForRunning='NO', buildForProfiling='NO', buildForArchiving='NO', buildForAnalyzing='NO')
    ET.SubElement(entry, 'BuildableReference', reference)
    action = ET.SubElement(scheme, 'TestAction', buildConfiguration='Debug', shouldUseLaunchSchemeArgsEnv='YES')
    testable = ET.SubElement(ET.SubElement(action, 'Testables'), 'TestableReference', skipped='NO', parallelizable='NO')
    ET.SubElement(testable, 'BuildableReference', reference)


def verify_summary(summary):
    if any(summary.get(key) != value for key, value in {'totalTestCount': 1, 'passedTests': 1, 'failedTests': 0, 'skippedTests': 0}.items()):
        raise RuntimeError('XCTest must execute and pass the one guest-navigation test, with no skipped tests')


def live_progress(line):
    """Only diagnostics and progress, never Xcode's exported environment or command invocations."""
    text = line.strip()
    if re.fullmatch(r'> Task :[\w.:-]+(?: (?:UP-TO-DATE|FROM-CACHE|NO-SOURCE|SKIPPED|FAILED))?', text):
        return text
    if re.match(r'^(?:error:|e: |xcodebuild: error:|[^\s=]+:\d+(?::\d+)?: error:|\* (?:What went wrong|Where):|(?:>\s*)*(?:Could not |Cannot |Unable to |A problem occurred |Execution failed |Plugin \[|Failed to |No matching |Unknown host))', text):
        if re.search(r'\b[A-Z_][A-Z_0-9]*\\?=|\b(?:export|xcodebuild|gradlew|swift-frontend)\s', text):
            return 'Error (command or environment omitted; see stage log)'
        text = re.sub(r'(https?://)[^\s/]+@', r'\1', text)
        text = re.sub(r'(https?://[^\s?#]+)[?#][^\s]*', r'\1', text)
        return text[:800]
    if re.match(r'^(?:\*\* (?:BUILD|TEST)|BUILD (?:SUCCESSFUL|FAILED)|FAILURE:|Test (?:Case|Suite) |Testing (?:started|failed))', text):
        return text[:800]
    phase = re.match(r'^(PhaseScriptExecution|SwiftCompile|SwiftEmitModule|CompileC|Ld|ProcessInfoPlistFile|CodeSign)\s', text)
    return phase.group(1) if phase else None


def publish_native_build(github_output):
    with github_output.open('a', encoding='utf-8') as stream:
        stream.write('native-build-succeeded=true\n')


def simulator_test(xcode, command, xctestrun, udid, result):
    command('xcrun', 'simctl', 'boot', udid)
    try:
        command('xcrun', 'simctl', 'bootstatus', udid, '-b')
        xcode('simulator-ui.log', '-xctestrun', xctestrun, '-destination', f'platform=iOS Simulator,id={udid}',
              '-resultBundlePath', result, '-parallel-testing-enabled', 'NO', '-test-timeouts-enabled', 'YES',
              '-maximum-test-execution-time-allowance', '180',
              f'-only-testing:{TEST_TARGET}/{TEST_TARGET}/testGuestNavigation', 'test-without-building')
    finally:
        # The caller deletes and verifies this UDID even if shutdown fails.
        with suppress(subprocess.CalledProcessError, subprocess.TimeoutExpired):
            command('xcrun', 'simctl', 'shutdown', udid, timeout=120)


def stage_heap_gib(stage, machine, variant='full'):
    ios_identity(variant)
    if machine != 'arm64':
        raise RuntimeError('Kotlin/Native 2.5 requires an Apple Silicon Mac host')
    # ARM runner 的实际堆上限，不是 RSS 实测；Full 优化链接仍须检查 GC 与峰值内存。
    if stage == 'release':
        return 5 if variant == 'full' else 4
    if stage == 'simulator-build' and variant == 'full':
        return 4
    if stage == 'simulator-test' and variant == 'full':
        return None  # No compiler or Gradle in the consumer.
    raise RuntimeError(f'Unsupported iOS acceptance stage/variant: {stage}/{variant}')


def verify_host_memory(memory_bytes, heap_gib):
    # 保留 2 GiB（含 1 GiB metaspace 与宿主余量），不能靠放宽断言让小内存宿主通过。
    if heap_gib and memory_bytes < (heap_gib + 2) * 1024**3:
        raise RuntimeError('Runner memory cannot cover the configured heap, metaspace and host reserve')


def verify_test_products(products, command):
    plans = list(products.glob('*.xctestrun'))
    if len(plans) != 1 or plans[0].is_symlink():
        raise RuntimeError('Expected one regular .xctestrun at the Build/Products root')
    plan = plistlib.loads(plans[0].read_bytes())

    def check_path(value, *, test_runtime=False):
        for token in re.split(r'''[:=;\s"']+''', value):
            # Apple's test host uses these simulator-root paths, not the build machine's workspace.
            platform_path = token.startswith(('/Applications/', '/Library/Developer/', '/System/', '/usr/')) or (
                test_runtime and value in ('/Developer/Library/Frameworks', '/Developer/usr/lib',
                    '/Developer/Library/PrivateFrameworks/DTXConnectionServices.framework/DTXConnectionServices'))
            if ((token.startswith('/') and not platform_path)
                    or (token.startswith(('/', '__')) and '..' in PurePosixPath(token).parts)):
                raise RuntimeError(f'Non-relocatable test product runtime path: {token}')

    def check_paths(value):
        if isinstance(value, dict):
            for key, child in value.items():
                # Coverage source locations are diagnostics, not runtime dependencies.
                if key != 'CodeCoverageBuildableInfos':
                    check_paths(child)
        elif isinstance(value, list):
            for child in value:
                check_paths(child)
        elif isinstance(value, str):
            # Includes path lists inside TestingEnvironmentVariables, not just the three bundles.
            check_path(value)

    check_paths(plan)
    if 'TestConfigurations' in plan:
        targets = [target for config in plan['TestConfigurations'] for target in config['TestTargets']]
    else:
        targets = [value for key, value in plan.items() if key != '__xctestrun_metadata__']
    if len(targets) != 1 or targets[0].get('BlueprintName') != TEST_TARGET or targets[0].get('IsUITestBundle') is not True:
        raise RuntimeError('Expected only the generated UI test target in .xctestrun')
    target = targets[0]

    def product_path(value, host=None):
        prefix, sep, suffix = value.partition('/')
        base = {'__TESTROOT__': plans[0].parent, '__TESTHOST__': host}.get(prefix)
        path = PurePosixPath(suffix)
        if base is None or not sep or not path.parts or path.is_absolute() or '..' in path.parts or '\\' in suffix:
            raise RuntimeError(f'Expected a product-relative .xctestrun path: {value}')
        declared = base / path
        resolved = declared.resolve(strict=True)
        if not resolved.is_relative_to(products):
            raise RuntimeError(f'Test product escapes Build/Products: {value}')
        if resolved != declared:
            raise RuntimeError(f'Declared test product uses a symlink alias: {value}')
        return resolved

    host = product_path(target['TestHostPath'])
    bundle = product_path(target['TestBundlePath'], host)
    app = product_path(target['UITargetAppPath'], host)
    required = {host, bundle, app}
    required.update(product_path(value, host) for value in target.get('DependentProductPaths', []))
    roots = {path for path in required if not any(path != other and path.is_relative_to(other) for other in required)}
    if bundle.name != TEST_TARGET + '.xctest' or host.suffix != '.app' or app.name != 'ZhihuPlusPlus.app':
        raise RuntimeError('Unexpected simulator test, host or application bundle')
    for directory in (host, bundle, app):
        info = plistlib.loads((directory / 'Info.plist').read_bytes())
        if directory == app and (info.get('CFBundleIdentifier') != BUNDLE_ID or info.get('CFBundleSupportedPlatforms') != ['iPhoneSimulator']):
            raise RuntimeError('Wrong UI target app identity or platform')
        name = info['CFBundleExecutable']
        if not name or PurePosixPath(name).name != name or name in ('.', '..') or '\\' in name:
            raise RuntimeError('Invalid simulator bundle executable name')
        executable = (directory / name).resolve(strict=True)
        if not executable.is_relative_to(products) or not executable.is_file() or not os.access(executable, os.X_OK):
            raise RuntimeError(f'Missing or non-executable simulator product: {name}')
        slices = command('/usr/bin/lipo', '-archs', executable, capture=True).split()
        if 'arm64' not in slices or (directory != host and slices != ['arm64']):
            raise RuntimeError(f'Unexpected simulator architectures for {name}: {slices}')
    # Source/debug records may name the compiler's tree; only runtime load paths must be portable.
    for path in (entry for root in sorted(roots) for entry in (root, *root.rglob('*'))):
        if path.is_file() and not path.is_symlink():
            with path.open('rb') as stream:
                magic = stream.read(4)
            if magic in (b'\xcf\xfa\xed\xfe', b'\xfe\xed\xfa\xcf', b'\xca\xfe\xba\xbe', b'\xbe\xba\xfe\xca', b'\xca\xfe\xba\xbf', b'\xbf\xba\xfe\xca'):
                commands = command('/usr/bin/otool', '-l', path, capture=True)
                for value in re.findall(r'^\s+(?:name|path) (.+) \(offset \d+\)$', commands, flags=re.MULTILINE):
                    check_path(value, test_runtime=path.resolve().is_relative_to(host) and not path.resolve().is_relative_to(app))
    return plans[0], roots


def product_member(member, destination):
    # data_filter confines link chains and preserves executable bits; it strips leading slashes, which we reject.
    path = PurePosixPath(member.name)
    if (not path.parts or path.as_posix() != member.name or path.is_absolute() or '..' in path.parts
            or ':' in member.name or '\\' in member.name or not (member.isfile() or member.isdir() or member.issym() or member.islnk())):
        raise ValueError(f'Invalid simulator archive member: {member.name}')
    if member.issym() or member.islnk():
        if not member.linkname or PurePosixPath(member.linkname).is_absolute() or ':' in member.linkname or '\\' in member.linkname:
            raise ValueError(f'Non-relocatable simulator archive link: {member.name}')
    return tarfile.data_filter(member, str(destination))


def products_digest(archive):
    with archive.open('rb') as stream:
        return file_digest(stream, 'sha256').hexdigest()


def pack_products(products, handoff, identity, command):
    plan, roots = verify_test_products(products, command)
    handoff.mkdir(exist_ok=False)
    archive = handoff / 'products.tar'
    def checked(member):
        product_member(member, products)
        if member.issym() or member.islnk():
            base = (products / member.name).parent if member.issym() else products
            target = base / member.linkname
            if any(not any(path.is_relative_to(root) for root in roots)
                   for path in (Path(os.path.normpath(target)), target.resolve(strict=True))):
                raise ValueError(f'Link target is not a declared test product: {member.name}')
        return member

    # Build/Products also contains compile-only framework links; ship only the declared test products.
    with tarfile.open(archive, 'x') as package:
        for entry in (plan, *sorted(roots)):
            package.add(entry, arcname=entry.relative_to(products).as_posix(), filter=checked)
    manifest = dict(identity, sha256=products_digest(archive))
    (handoff / 'products.json').write_text(json.dumps(manifest, indent=2), encoding='utf-8')
    return manifest


def unpack_products(handoff, products, identity, expected_digest, command):
    manifest = json.loads((handoff / 'products.json').read_text(encoding='utf-8'))
    attempt = manifest.get('runAttempt')
    if type(attempt) is not int or not 1 <= attempt <= identity['runAttempt']:
        raise RuntimeError('Invalid simulator producer run attempt')
    # Rerun failed jobs keeps the successful producer and its outputs from the same run.
    if manifest != dict(identity, runAttempt=attempt, sha256=expected_digest):
        raise RuntimeError('Simulator producer commit, run, toolchain, architecture or checksum does not match')
    archive = handoff / 'products.tar'
    if not re.fullmatch('[0-9a-f]{64}', expected_digest) or products_digest(archive) != expected_digest:
        raise RuntimeError('Simulator product archive SHA-256 mismatch')
    products.mkdir(parents=True, exist_ok=False)
    with tarfile.open(archive, 'r:') as package:
        names = [member.name.casefold() for member in package.getmembers()]
        if len(names) != len(set(names)):
            raise ValueError('Duplicate simulator archive members')
        package.extractall(products, filter=product_member)
    return verify_test_products(products, command)[0]


def ios_identity(variant):
    if variant not in ('full', 'lite'):
        raise ValueError(f'Unknown iOS variant: {variant}')
    suffix = 'Lite' if variant == 'lite' else ''
    return 'ZhihuPlusPlus' + suffix, BUNDLE_ID + ('.lite' if suffix else ''), suffix


def verify_ort_linkage(executable, link_map, symbols, variant):
    """The final link map remains authoritative when Release strips its nm table."""
    # ld prints literal-string payloads verbatim; the symbol map is not a UTF-8 document.
    data = link_map.read_bytes()
    linked_path = re.search(rb'^# Path: ([^\r\n]+)\r?$', data, re.MULTILINE)
    if (not linked_path or Path(linked_path[1].decode('utf-8')).resolve() != executable.resolve()
            or not re.search(rb'^# Arch: arm64\r?$', data, re.MULTILINE)):
        raise RuntimeError('Link map does not belong to the current arm64 app executable')
    live = []
    active = False
    for line in data.split(b'\n'):
        line = line.removesuffix(b'\r')
        if line.startswith(b'# '):
            if line == b'# Symbols:':
                active = True
            elif not line.startswith(b'# Address'):
                active = False
        elif active:
            match = re.fullmatch(rb'0x[0-9a-fA-F]+\s+0x([0-9a-fA-F]+)\s+\[\s*\d+\]\s+(.+)', line)
            if match and int(match[1], 16) > 0:
                live.append(match[2])
    if not live:
        raise RuntimeError('Final link map has no live symbol evidence')
    native_ort = r'^(?:_?Ort[A-Z]\w*|__?Z\S*onnxruntime)'
    live_ort = [name for name in live if re.search(native_ort.encode('ascii'), name)]
    nm_ort = [name for name in symbols.splitlines() if re.search(native_ort, name)]
    if variant == 'full':
        if b'_OrtGetApiBase' not in live:
            raise RuntimeError('Full app has no live static OrtGetApiBase in its final link map')
    elif live_ort or nm_ort:
        raise RuntimeError('Lite app contains linked ONNX Runtime symbols')
    return dict(variant=variant, architecture='arm64', liveOrtSymbols=len(live_ort), nmOrtSymbols=len(nm_ort),
                executableSha256=products_digest(executable), linkMapSha256=products_digest(link_map))


def verify_arm64_dsym(uuid_report, sections):
    pattern = r'UUID: ([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}) \(arm64\) .+'
    matches = [re.fullmatch(pattern, line, re.IGNORECASE) for line in uuid_report.strip().splitlines()]
    if len(matches) != 2 or not all(matches) or matches[0][1].lower() != matches[1][1].lower():
        raise RuntimeError('Release executable and dSYM must have the same arm64 UUID')
    for section in ('__debug_info', '__debug_line'):
        if not re.search(rf'^[ \t]*{section}[ \t]+[1-9][0-9]*\b', sections, re.MULTILINE):
            raise RuntimeError(f'Release dSYM is missing {section} data')
    return matches[0][1].upper()


def verify_app_resources(root, app, variant, target):
    font = app / 'compose-resources' / KATEX_MAIN_FONT
    if not font.is_file() or not font.stat().st_size:
        raise RuntimeError('Missing bundled iOS KaTeX main font')
    manifest = root / f'shared/build/generated/apple-licenses/{variant}/{target}/aboutlibraries.json'
    resources = [(root / 'LICENSE', app / 'LICENSE'),
                 (root / 'misc/emoji_mapping.json', app / 'misc/emoji_mapping.json'),
                 (manifest, app / 'aboutlibraries.json')]
    for name in ('article_export_template.html', 'footnotes.js'):
        resources.append((root / 'shared-export/src/commonMain/resources' / name, app / 'export' / name))
    for origin, packaged in [(root / 'misc/emojis', app / 'misc/emojis'),
                             (root / f'shared/build/kotlin-multiplatform-resources/aggregated-resources/{target}', app / 'compose-resources')]:
        files = [path for path in origin.rglob('*') if path.is_file()]
        if not files:
            raise RuntimeError(f'No generated resources at {origin}')
        resources.extend((path, packaged / path.relative_to(origin)) for path in files)
    licenses = json.loads((app / 'aboutlibraries.json').read_text(encoding='utf-8'))
    if not licenses.get('libraries') or not isinstance(licenses.get('licenses'), dict):
        raise RuntimeError('App has no usable target-specific dependency licenses')
    ort = [item for item in licenses['libraries'] if re.search(r'onnx[ -]?runtime', item.get('uniqueId', '') + ' ' + item.get('name', ''), re.IGNORECASE)]
    notices = root / 'shared-domain/build/generated/onnxruntime-apple/licenses'
    if variant == 'full':
        native = [item for item in ort if item.get('uniqueId') == 'native:onnxruntime']
        if len(native) != 1:
            raise RuntimeError('Full license manifest must contain one native ONNX Runtime entry')
        content = '\n\n'.join(licenses['licenses'][key].get('content', '') for key in native[0]['licenses'])
        for name in ('LICENSE', 'ThirdPartyNotices.txt'):
            source = notices / name
            original = source.read_text(encoding='utf-8')
            if not original.strip() or original not in content:
                raise RuntimeError(f'Full manifest omits original ORT {name}')
            resources.append((source, app / 'licenses/onnxruntime' / name))
    elif ort or any('onnxruntime' in key.lower() for key in licenses['licenses']) or any('onnxruntime' in p.name.lower() for p in app.rglob('*')):
        raise RuntimeError('Lite bundle or license manifest includes ONNX Runtime')
    for origin, packaged in resources:
        if origin.read_bytes() != packaged.read_bytes():
            raise RuntimeError(f'App resource mismatch: {packaged.relative_to(app)}')
    return [str(path.relative_to(app)) for _, path in resources]


def verify_app_archive(archive, app, variant='full'):
    product, bundle_id, _ = ios_identity(variant)
    if app.name != product + '.app':
        raise RuntimeError('Unexpected app bundle name')
    if any(app.rglob('*.dSYM')) or (app / 'Frameworks/Shared.framework').exists():
        raise RuntimeError('App bundle includes a dSYM or the compile-only Shared framework')
    prefix = 'Payload/' + app.name + '/'
    expected = {prefix + path.relative_to(app).as_posix(): path for path in app.rglob('*') if path.is_file()}
    if prefix + 'Info.plist' not in expected:
        raise RuntimeError('App archive source is missing Info.plist')
    with ZipFile(archive) as package:
        names = package.namelist()
        if len(names) != len(set(names)) or package.testzip() is not None:
            raise RuntimeError('App archive contains duplicate members or invalid CRCs')
        for item in package.infolist():
            path = PurePosixPath(item.filename)
            if (path.is_absolute() or '..' in path.parts or '\\' in item.filename
                    or (item.filename not in ('Payload/', prefix) and not item.filename.startswith(prefix))
                    or (item.external_attr >> 16) & 0o170000 == 0o120000):
                raise RuntimeError(f'Invalid app archive member: {item.filename}')
        files = {item.filename for item in package.infolist() if not item.is_dir()}
        if files != expected.keys():
            raise RuntimeError(f'Archive must contain exactly the verified app under {prefix}')
        info = plistlib.loads(package.read(prefix + 'Info.plist'))
        if (info.get('CFBundleIdentifier') != bundle_id
                or info.get('CFBundleSupportedPlatforms') != ['iPhoneOS']
                or info.get('CFBundleExecutable') != product):
            raise RuntimeError('App archive has the wrong identity, executable or platform')
        if prefix + product not in files:
            raise RuntimeError('App archive has no executable')
        for name, source in expected.items():
            with source.open('rb') as original, package.open(name) as packed:
                if file_digest(original, 'sha256').digest() != file_digest(packed, 'sha256').digest():
                    raise RuntimeError(f'App archive content mismatch: {name}')
    with archive.open('rb') as stream:
        return file_digest(stream, 'sha256').hexdigest()


def run_acceptance(root, output, stage, handoff, variant='full'):
    product, bundle_id, suffix = ios_identity(variant)
    if variant != 'full' and stage in ('simulator-build', 'simulator-test'):
        raise RuntimeError('The existing XCTest acceptance stages only support Full')
    heap_gib = stage_heap_gib(stage, platform.machine(), variant)
    if platform.system() != 'Darwin' or os.environ.get('GITHUB_ACTIONS') != 'true' or os.environ.get('RUNNER_ENVIRONMENT') != 'github-hosted':
        raise RuntimeError('Acceptance is restricted to an explicitly selected GitHub-hosted Mac runner')
    runner_temp = Path(os.environ['RUNNER_TEMP']).resolve()
    if output == runner_temp or not output.is_relative_to(runner_temp):
        raise RuntimeError('Evidence must be in a dedicated RUNNER_TEMP subdirectory')
    output.mkdir(parents=True, exist_ok=False)

    def command(*args, capture=False, timeout=600):
        print('+', ' '.join(map(str, args)), flush=True)
        if capture:
            return subprocess.check_output(list(map(str, args)), cwd=root, text=True, timeout=timeout)
        subprocess.run(list(map(str, args)), cwd=root, check=True, timeout=timeout)

    commit = command('git', 'rev-parse', 'HEAD', capture=True).strip()
    if commit != os.environ['GITHUB_SHA']:
        raise RuntimeError('Checkout does not match the selected acceptance commit')
    memory_bytes = int(command('/usr/sbin/sysctl', '-n', 'hw.memsize', capture=True))
    gc_log = f'-Xlog:gc,gc+init,gc+cpu:file={output}/gradle-gc-%p.log:time,uptime,level,tags:filecount=2,filesize=2M'
    # Gradle splits org.gradle.jvmargs again; keep a log path with spaces in one VM option.
    jvm_args = f'-Xmx{heap_gib}g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8 {shlex.quote(gc_log)}' if heap_gib else None
    (output / 'host-budget.json').write_text(json.dumps(dict(stage=stage, variant=variant, commit=commit, machine=platform.machine(),
        hostMemoryBytes=memory_bytes, configuredGradleJvmArgs=jvm_args, maxWorkers=1 if heap_gib else None,
        kotlinCompilerExecutionStrategy='in-process' if heap_gib else None,
        requiredHostMemoryBytes=(heap_gib + 2) * 1024**3 if heap_gib else None, heapMeasured=False), indent=2), encoding='utf-8')
    (output / 'COMMIT_SHA').write_text(commit + '\n', encoding='utf-8')
    verify_host_memory(memory_bytes, heap_gib)
    # Run Script phases only receive exported build settings, not the entire setup-actions environment.
    build_tools = []
    if heap_gib:
        # 系统项目属性覆盖仓库默认 daemon，并由字体自举子 Gradle 继承；不改变本地构建默认值。
        gradle_opts = (os.environ.get('GRADLE_OPTS', '') + ' -Dorg.gradle.project.kotlin.compiler.execution.strategy=in-process').strip()
        build_tools = [f'ZHIHU_PYTHON_BIN_DIR={Path(sys.executable).parent}', f'GRADLE_OPTS={gradle_opts}',
                       f'ZHIHU_GRADLE_JVMARGS={jvm_args}', 'ZHIHU_GRADLE_MAX_WORKERS=1', 'ZHIHU_GRADLE_PROFILE=true']
        for name in ('ZHIHU_TIQIAN_TOOLCHAIN', 'JAVA_HOME', 'ANDROID_HOME'):
            build_tools.append(f'{name}={Path(os.environ[name]).resolve(strict=True)}')

    github_output = Path(os.environ['GITHUB_OUTPUT'])
    profiles = root / 'build/reports/profile'

    def xcode(log, *args):
        started = time.monotonic()
        heartbeat = started + 30
        action = args[-1]
        before = {p: p.stat().st_mtime_ns for p in profiles.glob('profile-*.html')} if action != 'test-without-building' else None

        def status(message):
            print(f'[{stage}/{action} +{time.monotonic() - started:.1f}s] {message}', flush=True)

        status(f'Starting; full output: {log}')
        path = output / log
        with path.open('wb') as stream, path.open('rb') as reader:
            proc = subprocess.Popen(['xcodebuild', *build_tools, *map(str, args)], cwd=root, stdout=stream,
                                    stderr=subprocess.STDOUT, start_new_session=True)
            try:
                while True:
                    code = proc.poll()
                    available = os.fstat(stream.fileno()).st_size
                    while reader.tell() < available:
                        position = reader.tell()
                        line = reader.readline()
                        if not line or (code is None and not line.endswith(b'\n')):
                            reader.seek(position)
                            break
                        if message := live_progress(line.decode('utf-8', errors='replace')):
                            status(message)
                    if code is not None:
                        if code != 0:
                            raise subprocess.CalledProcessError(code, f'xcodebuild {action}; see {log}')
                        break
                    now = time.monotonic()
                    # Release 优化链接耗时很长，需留足余量。
                    if now - started >= 9000:
                        raise subprocess.TimeoutExpired(f'xcodebuild {action}; see {log}', 9000)
                    if now >= heartbeat:
                        status(f'In progress; Xcode PID {proc.pid}, {reader.tell()} log bytes')
                        heartbeat = now + 30
                    with suppress(subprocess.TimeoutExpired):
                        proc.wait(timeout=1)
            except BaseException:
                if proc.poll() is None:
                    # Only this fresh session's process group; a detached Gradle daemon is not in it.
                    status('Terminating this Xcode process group; full log retained')
                    try:
                        os.killpg(proc.pid, signal.SIGTERM)
                        try:
                            proc.wait(timeout=2)
                        except subprocess.TimeoutExpired:
                            os.killpg(proc.pid, signal.SIGKILL)
                            proc.wait(timeout=10)
                    except ProcessLookupError:
                        pass
                    except (OSError, subprocess.TimeoutExpired) as cleanup_error:
                        status(f'Xcode process cleanup failed: {cleanup_error}')
                raise
            finally:
                elapsed = f'{log}: {time.monotonic() - started:.1f}s\n'
                status(elapsed.rstrip())
                with (output / 'timings.txt').open('a', encoding='utf-8') as timing:
                    timing.write(elapsed)
                if before is not None:
                    changed = [p for p in profiles.glob('profile-*.html') if before.get(p) != p.stat().st_mtime_ns]
                    if changed:
                        target = output / 'gradle-profile' / f'{stage}-{action}'
                        target.mkdir(parents=True)
                        for report in changed:
                            shutil.copy2(report, target)
                        for assets in ('css', 'js'):
                            if (profiles / assets).is_dir():
                                shutil.copytree(profiles / assets, target / assets)
                    else:
                        status('No new Gradle profile report was produced')

    xcode_version = command('xcodebuild', '-version', capture=True)
    (output / 'xcode.txt').write_text(xcode_version, encoding='utf-8')
    if stage in ('simulator-build', 'simulator-test'):
        if handoff is None or handoff == runner_temp or not handoff.is_relative_to(runner_temp) or handoff == output:
            raise RuntimeError('Simulator handoff requires a separate RUNNER_TEMP subdirectory')
        if os.environ.get('GITHUB_EVENT_NAME') != 'workflow_dispatch':
            raise RuntimeError('Simulator handoff is restricted to the trusted manual workflow')
        identity = dict(version=1, commit=commit, repository=os.environ['GITHUB_REPOSITORY'], runId=os.environ['GITHUB_RUN_ID'],
                        runAttempt=int(os.environ['GITHUB_RUN_ATTEMPT']), workflow=os.environ['GITHUB_WORKFLOW_REF'],
                        machine=platform.machine(), xcode=xcode_version,
                        developer=command('xcode-select', '-p', capture=True).strip(),
                        sdk=command('xcrun', '--sdk', 'iphonesimulator', '--show-sdk-version', capture=True).strip(),
                        sdkBuild=command('xcrun', '--sdk', 'iphonesimulator', '--show-sdk-build-version', capture=True).strip())
        (output / 'toolchain.json').write_text(json.dumps(identity, indent=2), encoding='utf-8')
    with tempfile.TemporaryDirectory(prefix='zhpp-ios-acceptance-', dir=runner_temp) as temporary:
        work = Path(temporary)
        production = root / 'iosApp/ZhihuPlusPlus.xcodeproj'
        if stage == 'release':
            configuration = 'Release' + suffix
            derived = work / f'{variant}-iphoneos'
            link_map = output / 'app-link.map'
            xcode('release-build.log', '-project', production, '-scheme', product, '-configuration', configuration,
                  '-sdk', 'iphoneos', '-destination', 'generic/platform=iOS',
                  '-derivedDataPath', derived, 'ARCHS=arm64', 'CODE_SIGNING_ALLOWED=NO',
                  'LD_GENERATE_MAP_FILE=YES', f'LD_MAP_FILE_PATH={link_map}', 'build')
            # 编译缓存与产物验收分开；后续校验失败仍必须使任务失败。
            publish_native_build(github_output)
            app = derived / f'Build/Products/{configuration}-iphoneos/{product}.app'
            info = plistlib.loads((app / 'Info.plist').read_bytes())
            if (info.get('CFBundleIdentifier') != bundle_id or info.get('CFBundleExecutable') != product
                    or info.get('CFBundleSupportedPlatforms') != ['iPhoneOS']):
                raise RuntimeError('App has the wrong variant identity, executable or platform')
            executable = app / product
            if not executable.is_file() or not os.access(executable, os.X_OK):
                raise RuntimeError('App executable is missing or not executable')
            if command('/usr/bin/lipo', '-archs', executable, capture=True).strip() != 'arm64':
                raise RuntimeError('App executable is not arm64')
            if any(app.rglob('*.xctest')) or any(marker in executable.read_bytes() for marker in (b'ZHPP_BACKGROUND_UI_DEBUG_V1', b'IOSAcceptanceTests')):
                raise RuntimeError('Packaged app contains acceptance/debug controls')
            symbols = command('/usr/bin/nm', '-U', '-j', executable, capture=True)
            (output / 'app-symbols.txt').write_text(symbols, encoding='utf-8')
            linkage = verify_ort_linkage(executable, link_map, symbols, variant)
            if variant == 'lite':
                dsym = app.with_suffix('.app.dSYM')
                dwarf = dsym / 'Contents/Resources/DWARF' / product
                linkage['dsymUuid'] = verify_arm64_dsym(
                    command('xcrun', 'dwarfdump', '--uuid', executable, dwarf, capture=True),
                    command('xcrun', 'dwarfdump', '--show-section-sizes', dwarf, capture=True))
                command('/usr/bin/ditto', '-c', '-k', '--norsrc', '--keepParent', dsym, output / (dsym.name + '.zip'))
            (output / 'app-linkage.json').write_text(json.dumps(linkage, indent=2), encoding='utf-8')
            resources = verify_app_resources(root, app, variant, 'iosArm64')
            (output / 'app-resources.json').write_text(json.dumps(resources, ensure_ascii=False, indent=2), encoding='utf-8')
            payload = work / 'Payload'
            payload.mkdir()
            command('/usr/bin/ditto', '--norsrc', app, payload / app.name)
            archive = output / f'{product}-ios-{variant}-arm64-unsigned.ipa'
            command('/usr/bin/ditto', '-c', '-k', '--norsrc', '--keepParent', payload, archive)
            digest = verify_app_archive(archive, app, variant)
            sizes = dict(executableBytes=executable.stat().st_size, ipaBytes=archive.stat().st_size)
            (output / 'app-size.json').write_text(json.dumps(sizes, indent=2), encoding='utf-8')
            (output / 'SHA256SUMS').write_text(f'{digest}  {archive.name}\n', encoding='utf-8')

        elif stage == 'simulator-build':
            project = work / production.name
            shutil.copytree(production, project)
            source = work / (TEST_TARGET + '.swift')
            source.write_text(SWIFT_TEST, encoding='utf-8')
            document = json.loads(command('/usr/bin/plutil', '-convert', 'json', '-o', '-', production / 'project.pbxproj', capture=True))
            owner = document['objects'][document['rootObject']]
            owner['projectDirPath'] = str(root / 'iosApp')
            document['objects'][owner['mainGroup']]['path'] = str(root / 'iosApp')
            target = add_test_target(document, source)
            (project / 'project.pbxproj').write_bytes(plistlib.dumps(document))
            scheme_path = project / 'xcshareddata/xcschemes/ZhihuPlusPlus.xcscheme'
            scheme = ET.parse(scheme_path)
            add_test_action(scheme.getroot(), target, project)
            scheme.write(scheme_path, encoding='utf-8', xml_declaration=True)

            debug = work / 'debug'
            xcode('simulator-build.log', '-project', project, '-scheme', 'ZhihuPlusPlus', '-configuration', 'Debug',
                  '-derivedDataPath', debug, 'CODE_SIGNING_ALLOWED=NO', f'SRCROOT={root / "iosApp"}',
                  '-destination', 'generic/platform=iOS Simulator', 'ARCHS=arm64', 'build-for-testing')
            publish_native_build(github_output)
            manifest = pack_products(debug / 'Build/Products', handoff, identity, command)
            (output / 'products.json').write_text(json.dumps(manifest, indent=2), encoding='utf-8')
            with github_output.open('a', encoding='utf-8') as stream:
                stream.write(f'products-sha256={manifest["sha256"]}\n')

        else:
            xctestrun = unpack_products(handoff, work / 'Build/Products', identity, os.environ['PRODUCTS_SHA256'], command)
            receipt = dict(json.loads((handoff / 'products.json').read_text(encoding='utf-8')), artifactId=os.environ['PRODUCTS_ID'])
            (output / 'products.json').write_text(json.dumps(receipt, indent=2), encoding='utf-8')
            devices = json.loads(command('xcrun', 'simctl', 'list', '-j', 'devices', 'available', capture=True))['devices']
            # Clone the type of an installed iPad into a new device; never reuse or erase another simulator.
            candidates = [(runtime, device) for runtime, entries in devices.items() if '.iOS-' in runtime
                          for device in entries if device.get('isAvailable') and device['name'].startswith('iPad') and device.get('deviceTypeIdentifier')]
            if not candidates:
                raise RuntimeError('No installed iPad simulator runtime; UI acceptance is blocked (no runtime downloads)')
            runtime, device = sorted(candidates, key=lambda item: tuple(int(part) for part in item[0].split('.iOS-')[1].split('-')), reverse=True)[0]
            udid = command('xcrun', 'simctl', 'create', work.name, device['deviceTypeIdentifier'], runtime, capture=True).strip()
            try:
                (output / 'simulator.json').write_text(json.dumps(dict(udid=udid, runtime=runtime, deviceType=device['deviceTypeIdentifier'], dataMode='isolated', realAccount=False), indent=2), encoding='utf-8')
                result = output / 'guest-navigation.xcresult'
                simulator_test(xcode, command, xctestrun, udid, result)
                summary = json.loads(command('xcrun', 'xcresulttool', 'get', 'test-results', 'summary', '--path', result, capture=True))
                (output / 'test-summary.json').write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding='utf-8')
                verify_summary(summary)
            finally:
                command('xcrun', 'simctl', 'delete', udid)
                remaining = json.loads(command('xcrun', 'simctl', 'list', '-j', 'devices', capture=True))['devices']
                if any(entry['udid'] == udid for entries in remaining.values() for entry in entries):
                    raise RuntimeError('Acceptance simulator was not deleted')
                (output / 'simulator-cleanup.txt').write_text('The task-owned simulator was deleted.\n', encoding='utf-8')
    message = (f'iOS {variant} {stage}: ' + ('unsigned iosArm64 Release, resources, ORT linkage and Payload IPA integrity passed.' if stage == 'release'
               else 'Debug Simulator build-for-testing products verified; no UI tests executed here.' if stage == 'simulator-build'
               else 'isolated Debug Simulator XCTest guest navigation passed.') +
               ' No real-device, signing, publishing or IME acceptance is claimed.\n')
    (output / 'result.txt').write_text(message, encoding='utf-8')
    with Path(os.environ['GITHUB_STEP_SUMMARY']).open('a', encoding='utf-8') as stream:
        stream.write(message)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, required=True)
    parser.add_argument('--output', type=Path, required=True)
    parser.add_argument('--stage', choices=('release', 'simulator-build', 'simulator-test'), required=True)
    parser.add_argument('--variant', choices=('full', 'lite'), default='full')
    parser.add_argument('--handoff', type=Path)
    args = parser.parse_args()
    run_acceptance(args.root.resolve(), args.output.resolve(), args.stage, args.handoff.resolve() if args.handoff else None, args.variant)
