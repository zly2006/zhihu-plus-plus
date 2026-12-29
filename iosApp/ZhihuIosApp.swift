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
        IosLiquidGlassFactory.shared.registerButtonConfigurer { button, prominent, clear, tintColor in
            if #available(iOS 26.0, *) {
                var config: UIButton.Configuration
                if prominent.boolValue {
                    config = clear.boolValue ? .prominentClearGlass() : .prominentGlass()
                } else {
                    config = clear.boolValue ? .clearGlass() : .glass()
                }
                config.cornerStyle = .capsule
                config.contentInsets = .zero
                config.baseBackgroundColor = tintColor
                button.configuration = config
            } else {
                var config = prominent.boolValue ? UIButton.Configuration.filled() : UIButton.Configuration.gray()
                config.cornerStyle = .capsule
                config.contentInsets = .zero
                config.baseBackgroundColor = tintColor
                button.configuration = config
            }
        }
        IosLiquidGlassFactory.shared.registerPopupButtonConfigurer { button, title, tintColor in
            var config = UIButton.Configuration.plain()
            config.title = title
            config.indicator = .popup
            config.contentInsets = NSDirectionalEdgeInsets(top: 6, leading: 10, bottom: 6, trailing: 6)
            if let tint = tintColor {
                config.baseForegroundColor = tint
            }
            button.configuration = config
            button.showsMenuAsPrimaryAction = true
            button.changesSelectionAsPrimaryAction = true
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
