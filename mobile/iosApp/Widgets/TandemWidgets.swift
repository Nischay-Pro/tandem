import AppIntents
import SwiftUI
import WidgetKit

@main
struct TandemWidgets: WidgetBundle {
    var body: some Widget {
        LeftToSpendWidget()
        ReadyToAssignWidget()
        QuickAddWidget()
        NetWorthWidget()
        UpcomingBillsWidget()
        MonthlySpendingWidget()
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

/// What the budget's open accounts add up to, with what they hold and owe; on the Lock Screen too.
struct NetWorthWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "NetWorth", provider: SnapshotProvider()) { entry in
            NetWorthView(entry: entry)
                .containerBackground(.fill.tertiary, for: .widget)
        }
        .configurationDisplayName("Net worth")
        .description("See what your open accounts hold, less what they owe.")
        .supportedFamilies([.systemSmall, .accessoryRectangular, .accessoryInline])
    }
}

private struct NetWorthView: View {
    @Environment(\.widgetFamily) private var family
    let entry: SnapshotEntry

    private var status: WidgetSnapshot.Status { entry.snapshot?.status(on: entry.date) ?? .noBudget }
    private var worth: WidgetSnapshot.NetWorth? { entry.snapshot?.netWorth }

    var body: some View {
        switch family {
        case .accessoryInline:
            Text(status == .ready ? "Net worth \(worth?.total ?? "—")" : WidgetStatusMessage.text(for: status))
        case .accessoryRectangular:
            VStack(alignment: .leading) {
                Text("Net worth").font(.caption)
                if status == .ready {
                    Text(worth?.total ?? "—").font(.headline)
                } else {
                    WidgetStatusMessage(status: status)
                }
            }
        default:
            VStack(alignment: .leading, spacing: 6) {
                WidgetHeader(title: "Net worth", showsAdd: false)
                Spacer(minLength: 0)
                if status == .ready, let worth {
                    Text(worth.total)
                        .font(.title2.weight(.bold))
                        .foregroundStyle(worth.negative ? Color.red : Color.primary)
                        .minimumScaleFactor(0.6)
                        .lineLimit(1)
                    Text("Assets \(worth.assets) · Debts \(worth.debts)")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(2)
                } else {
                    WidgetStatusMessage(status: status == .ready ? .outdated : status)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

/// Scheduled payments due in the next two weeks, soonest first.
struct UpcomingBillsWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "UpcomingBills", provider: SnapshotProvider()) { entry in
            UpcomingBillsView(entry: entry)
                .containerBackground(.fill.tertiary, for: .widget)
        }
        .configurationDisplayName("Upcoming bills")
        .description("See the bills due in the next two weeks.")
        .supportedFamilies([.systemMedium, .systemLarge])
    }
}

private struct UpcomingBillsView: View {
    @Environment(\.widgetFamily) private var family
    let entry: SnapshotEntry

    private var status: WidgetSnapshot.Status { entry.snapshot?.status(on: entry.date) ?? .noBudget }
    private var bills: [WidgetSnapshot.Bill] { Array((entry.snapshot?.bills ?? []).prefix(family == .systemLarge ? 9 : 4)) }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            WidgetHeader(title: "Upcoming bills", showsAdd: false)
            if status != .ready {
                Spacer(minLength: 0)
                WidgetStatusMessage(status: status)
            } else if bills.isEmpty {
                Spacer(minLength: 0)
                Text("Nothing due in the next two weeks.").font(.footnote).foregroundStyle(.secondary)
            } else {
                ForEach(bills) { bill in
                    HStack {
                        Text("\(BillDate.label(bill.date)) · \(bill.name)").font(.subheadline).lineLimit(1)
                        Spacer(minLength: 8)
                        Text(bill.amount ?? "").font(.subheadline.weight(.semibold)).lineLimit(1)
                    }
                }
            }
            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// "28 Nov" for a bill's ISO date, or the date as it came when it can't be read.
enum BillDate {
    private static let parser: DateFormatter = {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "yyyy-MM-dd"
        return formatter
    }()

    static func label(_ iso: String) -> String {
        guard let date = parser.date(from: iso) else { return iso }
        return date.formatted(.dateTime.day().month(.abbreviated))
    }
}

/// This month's spending against last month's, and the categories that took the most.
struct MonthlySpendingWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "MonthlySpending", provider: SnapshotProvider()) { entry in
            MonthlySpendingView(entry: entry)
                .containerBackground(.fill.tertiary, for: .widget)
        }
        .configurationDisplayName("Monthly spending")
        .description("See this month’s spending against last month and where it went.")
        .supportedFamilies([.systemMedium, .systemLarge])
    }
}

private struct MonthlySpendingView: View {
    let entry: SnapshotEntry

    private var status: WidgetSnapshot.Status { entry.snapshot?.status(on: entry.date) ?? .noBudget }
    private var spending: WidgetSnapshot.Spending? { entry.snapshot?.spending }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            WidgetHeader(title: "Monthly spending", showsAdd: false)
            if status == .ready, let spending {
                Text(spending.spent ?? "—").font(.title2.weight(.bold)).lineLimit(1)
                Text(spending.compared).font(.caption).foregroundStyle(.secondary).lineLimit(1)
                ForEach(spending.top, id: \.name) { category in
                    HStack {
                        Text(category.name).font(.subheadline).lineLimit(1)
                        Spacer(minLength: 8)
                        Text(category.amount).font(.subheadline.weight(.semibold)).lineLimit(1)
                    }
                }
            } else {
                Spacer(minLength: 0)
                WidgetStatusMessage(status: status == .ready ? .outdated : status)
            }
            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}
