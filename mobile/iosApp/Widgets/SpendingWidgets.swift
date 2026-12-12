import AppIntents
import SwiftUI
import WidgetKit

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
    @Environment(\.redactionReasons) private var redaction
    let entry: SnapshotEntry

    private var status: WidgetSnapshot.Status { entry.snapshot?.status(on: entry.date) ?? .noBudget }
    private var spending: WidgetSnapshot.Spending? { entry.snapshot?.spending }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            WidgetHeader(title: "Monthly spending", showsAdd: false)
            if status == .ready, let spending {
                let spoken = spending.top.map { WidgetCount.row($0.name, WidgetAmounts.shown($0.amount)) }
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
                    .accessibilityValue(
                        family == .systemSmall ? WidgetCount.more(spoken, amounts: !redaction.contains(.privacy)) : ""
                    )
                if family != .systemSmall {
                    FittingRows(items: spending.top, alignment: .topLeading, spoken: spoken) { category in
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
        AppIntentConfiguration(
            kind: "AccountBalances",
            intent: AccountBalancesIntent.self,
            provider: AccountBalancesProvider()
        ) { entry in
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
        AccountBalancesEntry(
            date: Date(),
            snapshot: .preview,
            accountIds: WidgetSnapshot.preview.accounts?.map(\.id) ?? []
        )
    }

    func snapshot(for configuration: AccountBalancesIntent, in context: Context) async -> AccountBalancesEntry {
        context.isPreview ? placeholder(in: context) : entry(for: configuration)
    }

    func timeline(
        for configuration: AccountBalancesIntent,
        in context: Context
    ) async -> Timeline<AccountBalancesEntry> {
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
                let spoken = (entry.snapshot?.accounts(withIds: entry.accountIds) ?? []).map {
                    WidgetCount.row($0.name, WidgetAmounts.shown($0.balance))
                }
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
