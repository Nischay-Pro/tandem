import SwiftUI

/// The total, then the missing-rate notice and the assets and debts, dropping lines that don't fit. The notice
/// wins over the breakdown, and Small shows only one of them. VoiceOver hears every line it may show.
struct NetWorthAmounts: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.redactionReasons) private var redaction
    let worth: WidgetSnapshot.NetWorth
    let medium: Bool

    private var breakdown: String {
        "Assets \(WidgetAmounts.shown(worth.assets)) · Debts \(WidgetAmounts.shown(worth.debts))"
    }

    private var spoken: String {
        let amounts = !redaction.contains(.privacy)
        return [amounts ? WidgetAmounts.shown(worth.total) : nil, worth.missingRates, amounts ? breakdown : nil]
            .compactMap { $0 }
            .joined(separator: ", ")
    }

    var body: some View {
        ViewThatFits(in: .vertical) {
            if medium {
                lines(notice: true, parts: true)
                lines(notice: true, parts: false)
                lines(notice: false, parts: true)
            } else if worth.missingRates != nil {
                lines(notice: true, parts: false)
            } else {
                lines(notice: false, parts: true)
            }
            lines(notice: false, parts: false)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spoken)
        .accessibilityHidden(spoken.isEmpty)
    }

    private func lines(notice: Bool, parts: Bool) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(WidgetAmounts.shown(worth.total))
                .font(.title2.weight(.bold))
                .foregroundStyle(worth.negative ? tandemWidgetNegativeColor(colorScheme) : Color.primary)
                .minimumScaleFactor(0.6)
                .lineLimit(1)
                .privacySensitive()
            if notice, let missingRates = worth.missingRates {
                Text(missingRates)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            if parts && medium {
                HStack(spacing: 16) {
                    NetWorthPart(label: "Assets", amount: worth.assets)
                    NetWorthPart(label: "Debts", amount: worth.debts)
                }
            } else if parts {
                Text(breakdown)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .privacySensitive()
            }
        }
    }
}
