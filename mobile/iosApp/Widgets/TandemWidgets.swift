import AppIntents
import SwiftUI
import WidgetKit

func tandemWidgetNegativeColor(_ colorScheme: ColorScheme) -> Color {
    switch colorScheme {
    case .light:
        return Color(red: 196.0 / 255.0, green: 43.0 / 255.0, blue: 28.0 / 255.0)
    case .dark:
        return Color(red: 1, green: 138.0 / 255.0, blue: 101.0 / 255.0)
    @unknown default:
        return Color(red: 196.0 / 255.0, green: 43.0 / 255.0, blue: 28.0 / 255.0)
    }
}

@main
struct TandemWidgets: WidgetBundle {
    var body: some Widget {
        LeftToSpendWidget()
        ReadyToAssignWidget()
        QuickAddWidget()
        NetWorthWidget()
        UpcomingBillsWidget()
        MonthlySpendingWidget()
        AccountBalancesWidget()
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

/// Whether amounts are hidden on Tandem's widgets, from the eye button on a widget. It's kept apart from the app's Hide
/// budget amounts, which already hides them everywhere.
enum WidgetAmounts {
    private static let key = "widgetAmountsHidden"

    static var hidden: Bool {
        get { UserDefaults(suiteName: WidgetSnapshotStore.appGroup)?.bool(forKey: key) ?? false }
        set { UserDefaults(suiteName: WidgetSnapshotStore.appGroup)?.set(newValue, forKey: key) }
    }

    static func shown(_ amount: String) -> String {
        hidden ? "••••" : amount
    }
}

@available(iOS 17.0, *)
struct ToggleWidgetAmountsIntent: AppIntent {
    static let title: LocalizedStringResource = "Hide or show amounts on widgets"
    static let isDiscoverable = false

    func perform() async throws -> some IntentResult {
        WidgetAmounts.hidden.toggle()
        WidgetCenter.shared.reloadAllTimelines()
        return .result()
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
                .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 4)
            if #available(iOS 17.0, *) {
                Button(intent: ToggleWidgetAmountsIntent()) {
                    Image(systemName: WidgetAmounts.hidden ? "eye.slash" : "eye")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.secondary)
                        .frame(width: 28, height: 28)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(WidgetAmounts.hidden ? "Show amounts" : "Hide amounts")
            }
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
        .supportedFamilies([.systemSmall, .systemMedium, .accessoryRectangular, .accessoryInline])
    }
}

private struct NetWorthView: View {
    @Environment(\.widgetFamily) private var family
    @Environment(\.colorScheme) private var colorScheme
    let entry: SnapshotEntry

    private var status: WidgetSnapshot.Status { entry.snapshot?.status(on: entry.date) ?? .noBudget }
    private var worth: WidgetSnapshot.NetWorth? { entry.snapshot?.netWorth }

    var body: some View {
        switch family {
        case .accessoryInline:
            Text(
                status == .ready
                    ? "Net worth \(WidgetAmounts.shown(worth?.total ?? "—"))"
                    : WidgetStatusMessage.text(for: status)
            )
                .privacySensitive()
        case .accessoryRectangular:
            VStack(alignment: .leading) {
                Text("Net worth").font(.caption)
                if status == .ready {
                    Text(WidgetAmounts.shown(worth?.total ?? "—")).font(.headline).privacySensitive()
                } else {
                    WidgetStatusMessage(status: status)
                }
            }
        default:
            VStack(alignment: .leading, spacing: 6) {
                WidgetHeader(title: "Net worth", showsAdd: false)
                Spacer(minLength: 0)
                if status == .ready, let worth {
                    Text(WidgetAmounts.shown(worth.total))
                        .font(.title2.weight(.bold))
                        .foregroundStyle(worth.negative ? tandemWidgetNegativeColor(colorScheme) : Color.primary)
                        .minimumScaleFactor(0.6)
                        .lineLimit(1)
                        .privacySensitive()
                    if let missingRates = worth.missingRates {
                        Text(missingRates)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    if family == .systemMedium {
                        HStack(spacing: 16) {
                            NetWorthPart(label: "Assets", amount: worth.assets)
                            NetWorthPart(label: "Debts", amount: worth.debts)
                        }
                    } else {
                        Text("Assets \(WidgetAmounts.shown(worth.assets)) · Debts \(WidgetAmounts.shown(worth.debts))")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                            .privacySensitive()
                    }
                } else {
                    WidgetStatusMessage(status: status == .ready ? .outdated : status)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

private struct NetWorthPart: View {
    let label: String
    let amount: String

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label).font(.caption).foregroundStyle(.secondary)
            Text(WidgetAmounts.shown(amount))
                .font(.subheadline.weight(.semibold))
                .lineLimit(1)
                .minimumScaleFactor(0.7)
                .privacySensitive()
        }
        .accessibilityElement(children: .combine)
    }
}

/// Scheduled payments due in the next two weeks, soonest first.
struct UpcomingBillsWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "UpcomingBills", provider: SnapshotProvider()) { entry in
            UpcomingBillsView(entry: entry)
                .containerBackground(.fill.tertiary, for: .widget)
        }
        .configurationDisplayName("Upcoming schedules")
        .description("See the schedules due in the next two weeks.")
        .supportedFamilies([.systemMedium, .systemLarge])
    }
}

private struct UpcomingBillsView: View {
    @Environment(\.widgetFamily) private var family
    let entry: SnapshotEntry

    private var status: WidgetSnapshot.Status { entry.snapshot?.status(on: entry.date) ?? .noBudget }
    private var bills: [WidgetSnapshot.Bill] {
        Array((entry.snapshot?.bills ?? []).prefix(family == .systemLarge ? 9 : 4))
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            WidgetHeader(title: "Upcoming schedules", showsAdd: false)
            if status != .ready {
                Spacer(minLength: 0)
                WidgetStatusMessage(status: status)
            } else if bills.isEmpty {
                Spacer(minLength: 0)
                Text("Nothing due in the next two weeks.").font(.footnote).foregroundStyle(.secondary)
            } else {
                let count = WidgetCount.text(entry.snapshot?.bills?.count ?? 0, "bill due", "bills due")
                let spoken = (entry.snapshot?.bills ?? []).map {
                    WidgetCount.row("\(BillDate.label($0.date)) · \($0.name)", $0.amount.map(WidgetAmounts.shown) ?? "")
                }
                FittingRows(items: bills, alignment: .topLeading, summary: count, spoken: spoken) { bill in
                    Link(destination: BillLink.url(bill.id)) {
                        BillRow(bill: bill)
                    }
                }
            }
            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

private struct BillRow: View {
    let bill: WidgetSnapshot.Bill

    var body: some View {
        AmountRow(
            name: "\(BillDate.label(bill.date)) · \(bill.name)",
            amount: bill.amount.map(WidgetAmounts.shown) ?? ""
        )
            .foregroundStyle(Color.primary)
    }
}

/// Opens Schedules in Tandem with this bill ready to post or skip.
enum BillLink {
    static func url(_ id: String) -> URL {
        let allowed = CharacterSet.urlQueryAllowed.subtracting(CharacterSet(charactersIn: "&=+"))
        let encoded = id.addingPercentEncoding(withAllowedCharacters: allowed) ?? id
        return URL(string: "app.tandemforactual://open/bill?id=\(encoded)") ?? WidgetSnapshotStore.addTransactionLink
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
