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

/// As many of the items as fit the height offered, so a row that wraps pushes the last rows out instead of being cut.
/// When not even the first row fits, it shows `summary` instead, or nothing without one; VoiceOver then reads `spoken` too.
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
                    ForEach(0..<count, id: \.self) { row(items[$0]) }
                }
            }
            if let summary {
                Text(summary)
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .accessibilityLabel(spoken.isEmpty ? summary : "\(summary): \(spoken.joined(separator: "; "))")
            } else {
                Color.clear.frame(width: 0, height: 0)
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
            Text(status == .ready ? "Net worth \(WidgetAmounts.shown(worth?.total ?? "—"))" : WidgetStatusMessage.text(for: status))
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
            Text(WidgetAmounts.shown(amount)).font(.subheadline.weight(.semibold)).lineLimit(1).minimumScaleFactor(0.7).privacySensitive()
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
                let count = WidgetCount.text(entry.snapshot?.bills?.count ?? 0, "bill due", "bills due")
                let spoken = bills.map { WidgetCount.row("\(BillDate.label($0.date)) · \($0.name)", $0.amount.map(WidgetAmounts.shown) ?? "") }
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
        AmountRow(name: "\(BillDate.label(bill.date)) · \(bill.name)", amount: bill.amount.map(WidgetAmounts.shown) ?? "")
            .foregroundStyle(Color.primary)
    }
}

/// Opens Upcoming bills in Tandem with this bill ready to post or skip.
enum BillLink {
    static func url(_ id: String) -> URL {
        let encoded = id.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed.subtracting(CharacterSet(charactersIn: "&=+"))) ?? id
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

/// This month's spending against last month's, and the categories that took the most.
struct MonthlySpendingWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "MonthlySpending", provider: SnapshotProvider()) { entry in
            MonthlySpendingView(entry: entry)
                .containerBackground(.fill.tertiary, for: .widget)
        }
        .configurationDisplayName("Monthly spending")
        .description("See this month’s spending against last month and where it went.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}

private struct MonthlySpendingView: View {
    @Environment(\.widgetFamily) private var family
    let entry: SnapshotEntry

    private var status: WidgetSnapshot.Status { entry.snapshot?.status(on: entry.date) ?? .noBudget }
    private var spending: WidgetSnapshot.Spending? { entry.snapshot?.spending }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            WidgetHeader(title: "Monthly spending", showsAdd: false)
            if status == .ready, let spending {
                Text(WidgetAmounts.shown(spending.spent ?? "—"))
                    .font(.title2.weight(.bold))
                    .lineLimit(1)
                    .minimumScaleFactor(0.6)
                    .fixedSize(horizontal: false, vertical: true)
                    .privacySensitive()
                Text(WidgetAmounts.hidden ? "Amounts hidden" : spending.compared)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .privacySensitive()
                if family != .systemSmall {
                    FittingRows(items: spending.top, alignment: .topLeading) { category in
                        AmountRow(name: category.name, amount: WidgetAmounts.shown(category.amount))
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

/// The balances of the accounts someone picks, in the order picked.
struct AccountBalancesWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: "AccountBalances", intent: AccountBalancesIntent.self, provider: AccountBalancesProvider()) { entry in
            AccountBalancesView(entry: entry)
                .containerBackground(.fill.tertiary, for: .widget)
        }
        .configurationDisplayName("Account balances")
        .description("See the balances of the accounts you pick.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}

struct WidgetAccountEntity: AppEntity {
    static var typeDisplayRepresentation = TypeDisplayRepresentation(name: "Account")
    static var defaultQuery = WidgetAccountQuery()

    let id: String
    let name: String

    var displayRepresentation: DisplayRepresentation { DisplayRepresentation(title: "\(name)") }
}

/// Lists the open accounts from the summary the app saved. A chosen account stays chosen while amounts are hidden.
struct WidgetAccountQuery: EntityQuery {
    func entities(for identifiers: [WidgetAccountEntity.ID]) async throws -> [WidgetAccountEntity] {
        let known = Self.all()
        return identifiers.map { id in known.first { $0.id == id } ?? WidgetAccountEntity(id: id, name: "Account") }
    }

    func suggestedEntities() async throws -> [WidgetAccountEntity] {
        Self.all()
    }

    static func all() -> [WidgetAccountEntity] {
        let accounts = WidgetSnapshotStore.load(from: WidgetSnapshotStore.fileURL())?.accounts ?? []
        return accounts.map { WidgetAccountEntity(id: $0.id, name: $0.name) }
    }
}

struct AccountBalancesIntent: WidgetConfigurationIntent {
    static var title: LocalizedStringResource = "Account balances"
    static var description = IntentDescription("Pick the accounts this widget shows.")

    @Parameter(title: "Accounts")
    var accounts: [WidgetAccountEntity]?

    init() {}
}

struct AccountBalancesEntry: TimelineEntry {
    let date: Date
    let snapshot: WidgetSnapshot?
    let accountIds: [String]
}

struct AccountBalancesProvider: AppIntentTimelineProvider {
    func placeholder(in context: Context) -> AccountBalancesEntry {
        AccountBalancesEntry(date: Date(), snapshot: .preview, accountIds: WidgetSnapshot.preview.accounts?.map(\.id) ?? [])
    }

    func snapshot(for configuration: AccountBalancesIntent, in context: Context) async -> AccountBalancesEntry {
        context.isPreview ? placeholder(in: context) : entry(for: configuration)
    }

    func timeline(for configuration: AccountBalancesIntent, in context: Context) async -> Timeline<AccountBalancesEntry> {
        let current = entry(for: configuration)
        return Timeline(entries: [current], policy: .after(WidgetSnapshotStore.nextMonthStart(after: current.date)))
    }

    private func entry(for configuration: AccountBalancesIntent) -> AccountBalancesEntry {
        AccountBalancesEntry(
            date: Date(),
            snapshot: WidgetSnapshotStore.load(from: WidgetSnapshotStore.fileURL()),
            accountIds: configuration.accounts?.map(\.id) ?? []
        )
    }
}

private struct AccountBalancesView: View {
    @Environment(\.widgetFamily) private var family
    @Environment(\.colorScheme) private var colorScheme
    let entry: AccountBalancesEntry

    private var status: WidgetSnapshot.Status { entry.snapshot?.status(on: entry.date) ?? .noBudget }
    private var limit: Int {
        switch family {
        case .systemSmall: return 3
        case .systemLarge: return 9
        default: return 4
        }
    }

    private var accounts: [WidgetSnapshot.Account] {
        Array((entry.snapshot?.accounts(withIds: entry.accountIds) ?? []).prefix(limit))
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            WidgetHeader(title: "Accounts", showsAdd: false)
            if status != .ready {
                Spacer(minLength: 0)
                WidgetStatusMessage(status: status)
            } else if accounts.isEmpty {
                Spacer(minLength: 0)
                Text("Touch and hold to choose accounts.").font(.footnote).foregroundStyle(.secondary)
            } else {
                let chosen = entry.snapshot?.accounts(withIds: entry.accountIds).count ?? 0
                let spoken = accounts.map { WidgetCount.row($0.name, WidgetAmounts.shown($0.balance)) }
                FittingRows(
                    items: accounts,
                    alignment: .topLeading,
                    summary: WidgetCount.text(chosen, "account", "accounts"),
                    spoken: spoken
                ) { account in
                    AmountRow(
                        name: account.name,
                        amount: WidgetAmounts.shown(account.balance),
                        amountColor: account.negative ? tandemWidgetNegativeColor(colorScheme) : Color.primary,
                        stacked: family == .systemSmall
                    )
                }
            }
            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}
