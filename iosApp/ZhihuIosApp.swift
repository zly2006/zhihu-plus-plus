import SwiftUI
import UIKit
import Shared

@main
struct ZhihuIosApp: App {
    init() {
        IosLiquidGlassFactory.shared.register { interactive, tintColor in
            if #available(iOS 26.0, *) {
                let effect = UIGlassEffect(style: .regular)
                effect.isInteractive = interactive.boolValue
                effect.tintColor = tintColor
                return effect
            }
            return UIBlurEffect(style: .systemUltraThinMaterial)
        }
    }

    var body: some Scene {
        WindowGroup {
            ComposeRootView()
                .ignoresSafeArea(.all)
        }
    }
}

private struct ComposeRootView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        IosZhihuMainKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
