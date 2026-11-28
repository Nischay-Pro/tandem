import AppIntents
import SwiftUI
import WidgetKit

@main
struct TandemWidgets: WidgetBundle {
    var body: some Widget {
        LeftToSpendWidget()
        ReadyToAssignWidget()
        QuickAddWidget()
        if #available(iOS 18.0, *) {
            QuickAddControl()
            ScanReceiptControl()
        }
    }
}

/// A Control Center, Lock Screen and Action button control that opens a new transaction.
@available(iOS 18.0, *)
struct QuickAddControl: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: "app.tandemforactual.control.add-transaction") {
            ControlWidgetButton(action: OpenURLIntent(WidgetSnapshotStore.addTransactionLink)) {
                Label("Add transaction", systemImage: "plus")
            }
        }
        .displayName("Add transaction")
        .description("Opens a new transaction in Tandem.")
    }
}

/// A control that opens a new transaction and the camera to read a receipt.
@available(iOS 18.0, *)
struct ScanReceiptControl: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: "app.tandemforactual.control.scan-receipt") {
            ControlWidgetButton(action: OpenURLIntent(WidgetSnapshotStore.scanReceiptLink)) {
                Label("Scan receipt", systemImage: "doc.text.viewfinder")
            }
        }
        .displayName("Scan receipt")
        .description("Opens Tandem’s receipt scanner for a new transaction.")
    }
}

/// Shown instead of amounts when there's no budget, it's protected, or this month's summary hasn't been written yet.
struct WidgetStatusMessage: View {
    let status: WidgetSnapshot.Status

    var body: some View {
        Text(Self.text(for: status))
            .font(.footnote)
            .foregroundStyle(.secondary)
    }

    static func text(for status: WidgetSnapshot.Status) -> String {
        switch status {
        case .noBudget: return "Open Tandem to choose a budget."
        case .hidden: return "Open Tandem to see your budget."
        case .locked: return "Locked. Open Tandem to unlock it."
        case .outdated: return "Open Tandem to update this month."
        case .ready: return ""
        }
    }
}

struct WidgetHeader: View {
    let title: String
    let showsAdd: Bool

    var body: some View {
        HStack {
            Text(title)
                .font(.caption.weight(.semibold))
                .foregroundStyle(.secondary)
                .lineLimit(1)
            Spacer(minLength: 4)
            if showsAdd {
                Link(destination: WidgetSnapshotStore.addTransactionLink) {
                    Image(systemName: "plus")
                        .font(.caption.weight(.bold))
                        .frame(width: 28, height: 28)
                        .background(Circle().fill(.tint.opacity(0.16)))
                }
                .accessibilityLabel("Add transaction")
            }
        }
    }
}

struct QuickAddWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "QuickAdd", provider: QuickAddProvider()) { _ in
            QuickAddView()
                .containerBackground(.fill.tertiary, for: .widget)
                .widgetURL(WidgetSnapshotStore.addTransactionLink)
        }
        .configurationDisplayName("Quick add")
        .description("Start a new transaction in one tap.")
        .supportedFamilies([.systemSmall, .accessoryCircular])
    }
}

struct QuickAddEntry: TimelineEntry {
    let date: Date
}

struct QuickAddProvider: TimelineProvider {
    func placeholder(in context: Context) -> QuickAddEntry { QuickAddEntry(date: Date()) }

    func getSnapshot(in context: Context, completion: @escaping (QuickAddEntry) -> Void) {
        completion(QuickAddEntry(date: Date()))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<QuickAddEntry>) -> Void) {
        completion(Timeline(entries: [QuickAddEntry(date: Date())], policy: .never))
    }
}

private struct QuickAddView: View {
    @Environment(\.widgetFamily) private var family

    var body: some View {
        if family == .accessoryCircular {
            Image(systemName: "plus")
                .font(.title2.weight(.bold))
                .accessibilityLabel("Add transaction")
        } else {
            VStack(spacing: 8) {
                Image(systemName: "plus")
                    .font(.title.weight(.bold))
                    .frame(width: 56, height: 56)
                    .background(Circle().fill(.tint.opacity(0.16)))
                Text("Add transaction")
                    .font(.footnote.weight(.semibold))
            }
            .accessibilityElement(children: .combine)
        }
    }
}
