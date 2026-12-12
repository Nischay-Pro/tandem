import SwiftUI

/// As many of the items as fit the height offered, so a row that wraps pushes the last rows out instead of being cut.
/// When not even the first row fits, it shows `summary` instead, or nothing without one. `spoken` is every row's text,
/// so VoiceOver still hears the rows left out.
struct FittingRows<Item, Row: View>: View {
    let items: [Item]
    var spacing: CGFloat = 6
    var alignment: Alignment = .bottomLeading
    var summary: String?
    var spoken: [String] = []
    @ViewBuilder let row: (Item) -> Row

    var body: some View {
        ViewThatFits(in: .vertical) {
            ForEach(Array(stride(from: items.count, through: 1, by: -1)), id: \.self) { count in
                VStack(spacing: spacing) {
                    ForEach(0..<count, id: \.self) { index in
                        row(items[index]).accessibilityValue(index == count - 1 ? WidgetCount.more(Array(spoken.dropFirst(count))) : "")
                    }
                }
            }
            if let summary {
                Text(summary)
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .accessibilityLabel(spoken.isEmpty ? summary : "\(summary): \(spoken.joined(separator: "; "))")
            } else if spoken.isEmpty {
                Color.clear.frame(width: 0, height: 0)
            } else {
                Color.clear.frame(width: 1, height: 1)
                    .accessibilityElement()
                    .accessibilityLabel(WidgetCount.more(spoken))
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: alignment)
        .layoutPriority(1)
    }
}

/// A name and its amount: side by side with the name wrapping, or stacked where a small widget is too narrow for both.
struct AmountRow: View {
    let name: String
    let amount: String
    var amountColor: Color = .primary
    var stacked = false
    var font: Font = .subheadline

    var body: some View {
        Group {
            if stacked {
                VStack(alignment: .leading, spacing: 1) {
                    Text(name)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                    Text(amount)
                        .font(font.weight(.semibold))
                        .foregroundStyle(amountColor)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                        .privacySensitive()
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            } else {
                HStack(alignment: .firstTextBaseline) {
                    Text(name)
                        .fixedSize(horizontal: false, vertical: true)
                    Spacer(minLength: 8)
                    Text(amount)
                        .fontWeight(.semibold)
                        .foregroundStyle(amountColor)
                        .fixedSize()
                        .privacySensitive()
                }
                .font(font)
            }
        }
        .accessibilityElement(children: .combine)
    }
}

/// "1 account" or "3 accounts": what a list widget shows when not even its first row fits.
enum WidgetCount {
    static func text(_ count: Int, _ one: String, _ other: String) -> String {
        "\(count) \(count == 1 ? one : other)"
    }

    static func row(_ name: String, _ amount: String) -> String {
        [name, amount].filter { !$0.isEmpty }.joined(separator: ", ")
    }

    /// "and 2 more: Phone, $45.00; Coffee, $18.50" for rows a widget had no room to show, or nothing when none.
    static func more(_ hidden: [String]) -> String {
        hidden.isEmpty ? "" : "and \(hidden.count) more: \(hidden.joined(separator: "; "))"
    }
}
