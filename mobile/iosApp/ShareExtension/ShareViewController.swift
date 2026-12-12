import PDFKit
import UIKit
import UniformTypeIdentifiers

final class ShareViewController: UIViewController {
    private let card = UIView()
    private let titleLabel = UILabel()
    private let detailLabel = UILabel()
    private let doneButton = UIButton(type: .system)

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor.black.withAlphaComponent(0.25)
        layoutCard()
        loadSharedText { [weak self] text in
            let saved = text.map {
                SharedTextInbox.save($0, to: UserDefaults(suiteName: SharedTextInbox.appGroup))
            } ?? false
            self?.show(saved: saved)
        }
    }

    private func loadSharedText(_ completion: @escaping (String?) -> Void) {
        let providers = (extensionContext?.inputItems as? [NSExtensionItem] ?? []).flatMap { $0.attachments ?? [] }
        if let provider = providers.first(where: { $0.hasItemConformingToTypeIdentifier(UTType.pdf.identifier) }) {
            provider.loadItem(forTypeIdentifier: UTType.pdf.identifier) { item, _ in
                let document = (item as? URL).flatMap(PDFDocument.init(url:))
                    ?? (item as? Data).flatMap(PDFDocument.init(data:))
                DispatchQueue.main.async { completion(document?.string) }
            }
            return
        }
        let type = [UTType.html, UTType.plainText].first { type in
            providers.contains { $0.hasItemConformingToTypeIdentifier(type.identifier) }
        }
        guard let type,
              let provider = providers.first(where: { $0.hasItemConformingToTypeIdentifier(type.identifier) }) else {
            completion(nil)
            return
        }
        provider.loadItem(forTypeIdentifier: type.identifier) { item, _ in
            let data = (item as? Data) ?? (item as? URL).flatMap { try? Data(contentsOf: $0) }
            let text = (item as? String)
                ?? (item as? NSAttributedString)?.string
                ?? data.flatMap { String(data: $0, encoding: .utf8) }
            DispatchQueue.main.async { completion(text.map(SharedTextInbox.withoutHiddenMarkup)) }
        }
    }

    private func show(saved: Bool) {
        titleLabel.text = saved ? "Saved to Tandem" : "Nothing to add"
        detailLabel.text = saved
            ? "Open Tandem to finish adding this transaction."
            : "Share a bank message, order confirmation or receipt to start a transaction."
        doneButton.isHidden = false
        UIAccessibility.post(notification: .screenChanged, argument: titleLabel)
    }

    private func layoutCard() {
        card.backgroundColor = .secondarySystemBackground
        card.layer.cornerRadius = 22
        card.layer.cornerCurve = .continuous
        card.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(card)

        titleLabel.font = .preferredFont(forTextStyle: .headline)
        titleLabel.adjustsFontForContentSizeCategory = true
        titleLabel.text = "Adding to Tandem…"
        detailLabel.font = .preferredFont(forTextStyle: .subheadline)
        detailLabel.adjustsFontForContentSizeCategory = true
        detailLabel.textColor = .secondaryLabel
        detailLabel.numberOfLines = 0
        var configuration = UIButton.Configuration.filled()
        configuration.title = "Done"
        configuration.baseBackgroundColor = Self.dynamicColor(
            light: UIColor(red: CGFloat(0x70) / 255, green: CGFloat(0x47) / 255, blue: CGFloat(0xE8) / 255, alpha: 1),
            dark: UIColor(red: CGFloat(0xB9) / 255, green: CGFloat(0xA8) / 255, blue: CGFloat(0xFF) / 255, alpha: 1)
        )
        configuration.baseForegroundColor = Self.dynamicColor(
            light: .white,
            dark: UIColor(red: CGFloat(0x11) / 255, green: CGFloat(0x18) / 255, blue: CGFloat(0x27) / 255, alpha: 1)
        )
        configuration.cornerStyle = .large
        doneButton.configuration = configuration
        doneButton.isHidden = true
        doneButton.addAction(UIAction { [weak self] _ in
            self?.extensionContext?.completeRequest(returningItems: nil)
        }, for: .touchUpInside)

        let stack = UIStackView(arrangedSubviews: [titleLabel, detailLabel, doneButton])
        stack.axis = .vertical
        stack.spacing = 12
        stack.setCustomSpacing(20, after: detailLabel)
        stack.translatesAutoresizingMaskIntoConstraints = false
        card.addSubview(stack)
        NSLayoutConstraint.activate([
            card.centerYAnchor.constraint(equalTo: view.centerYAnchor),
            card.leadingAnchor.constraint(equalTo: view.layoutMarginsGuide.leadingAnchor),
            card.trailingAnchor.constraint(equalTo: view.layoutMarginsGuide.trailingAnchor),
            card.widthAnchor.constraint(lessThanOrEqualToConstant: 420),
            stack.topAnchor.constraint(equalTo: card.topAnchor, constant: 24),
            stack.bottomAnchor.constraint(equalTo: card.bottomAnchor, constant: -20),
            stack.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 20),
            stack.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -20),
            doneButton.heightAnchor.constraint(greaterThanOrEqualToConstant: 48),
        ])
    }

    private static func dynamicColor(light: UIColor, dark: UIColor) -> UIColor {
        UIColor { traits in traits.userInterfaceStyle == .dark ? dark : light }
    }
}
