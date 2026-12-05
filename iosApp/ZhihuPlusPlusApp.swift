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

import OSLog
import Shared
import SwiftUI
import UIKit

@main
struct ZhihuPlusPlusApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate
    @StateObject private var systemOverlays = SystemOverlayState()

    var body: some Scene {
        WindowGroup {
            ComposeRoot(systemOverlays: systemOverlays).ignoresSafeArea(.all)
                // 图片预览期间由共享宿主请求自动隐藏主屏指示条；UIKit 偏好在 Kotlin 子类中无法覆盖。
                .persistentSystemOverlays(systemOverlays.homeIndicatorHidden ? .hidden : .automatic)
                .onOpenURL { url in
                    if !PlatformIncomingLinksKt.handlePlatformIncomingUrl(value: url.absoluteString) {
                        Logger().notice("Unsupported incoming content link")
                    }
                }
        }
    }
}

private final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]?
    ) -> Bool {
        if !IosZhihuMainKt.installIosSystemNotifications() {
            Logger().error("System notification delegate unavailable")
        }
        return true
    }
}

private final class SystemOverlayState: ObservableObject {
    @Published var homeIndicatorHidden = false
}

private struct ComposeRoot: UIViewControllerRepresentable {
    let systemOverlays: SystemOverlayState

    func makeUIViewController(context: Context) -> UIViewController {
        IosZhihuMainKt.makeIosViewController { [systemOverlays] hidden in
            systemOverlays.homeIndicatorHidden = hidden.boolValue
        }
    }

    // SwiftUI has no state to push into the shared navigation or its controller.
    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
