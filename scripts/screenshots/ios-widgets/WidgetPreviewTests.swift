import SwiftUI
import WidgetKit
import XCTest
@testable import TandemWidgetViews

/// Renders Tandem's widget views with demo data at each family's iPhone size, in light and dark, into
/// widgets-ios-<mode>-<board>.png in the folder TANDEM_WIDGET_PREVIEWS names.
@MainActor
final class WidgetPreviewTests: XCTestCase {
    func testRenderEveryWidget() throws {
        let path = try XCTUnwrap(
            ProcessInfo.processInfo.environment["TANDEM_WIDGET_PREVIEWS"],
            "Set TEST_RUNNER_TANDEM_WIDGET_PREVIEWS"
        )
        let folder = URL(fileURLWithPath: path, isDirectory: true)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        for (mode, scheme) in [("light", ColorScheme.light), ("dark", ColorScheme.dark)] {
            for (index, board) in boards.enumerated() {
                let renderer = ImageRenderer(content: Board(content: board).environment(\.colorScheme, scheme))
                renderer.scale = 3
                let png = try XCTUnwrap(renderer.uiImage?.pngData())
                try png.write(to: folder.appendingPathComponent("widgets-ios-\(mode)-\(index + 1).png"))
            }
        }
    }

    private var boards: [AnyView] {
        let snapshot = SnapshotEntry(date: Date(), snapshot: Demo.snapshot)
        let categories = LeftToSpendEntry(date: Date(), snapshot: Demo.snapshot, categoryIds: Demo.categoryIds)
        let accounts = AccountBalancesEntry(date: Date(), snapshot: Demo.snapshot, accountIds: Demo.accountIds)
        let long = SnapshotEntry(date: Date(), snapshot: Demo.long)
        let longCategory = LeftToSpendEntry(date: Date(), snapshot: Demo.long, categoryIds: ["rent"])
        let longCategories = LeftToSpendEntry(date: Date(), snapshot: Demo.long, categoryIds: ["rent", "groceries"])
        let longAccounts = AccountBalancesEntry(date: Date(), snapshot: Demo.long, accountIds: ["checking", "loan"])
        return [
            AnyView(VStack(spacing: Layout.gap) {
                HStack(spacing: Layout.gap) {
                    Tile(family: .systemSmall) { LeftToSpendView(entry: categories) }
                    Tile(family: .systemSmall) { ReadyToAssignView(entry: snapshot) }
                }
                Tile(family: .systemMedium) { LeftToSpendView(entry: categories) }
                Tile(family: .systemMedium) { ReadyToAssignView(entry: snapshot) }
                Tile(family: .systemLarge) { LeftToSpendView(entry: categories) }
            }),
            AnyView(VStack(spacing: Layout.gap) {
                HStack(spacing: Layout.gap) {
                    Tile(family: .systemSmall) { NetWorthView(entry: snapshot) }
                    Tile(family: .systemSmall) { QuickAddView() }
                }
                Tile(family: .systemMedium) { NetWorthView(entry: snapshot) }
                Tile(family: .systemMedium) { UpcomingBillsView(entry: snapshot) }
                Tile(family: .systemLarge) { UpcomingBillsView(entry: snapshot) }
            }),
            AnyView(VStack(spacing: Layout.gap) {
                HStack(spacing: Layout.gap) {
                    Tile(family: .systemSmall) { MonthlySpendingView(entry: snapshot) }
                    Tile(family: .systemSmall) { AccountBalancesView(entry: accounts) }
                }
                Tile(family: .systemMedium) { MonthlySpendingView(entry: snapshot) }
                Tile(family: .systemMedium) { AccountBalancesView(entry: accounts) }
                Tile(family: .systemLarge) { MonthlySpendingView(entry: snapshot) }
            }),
            AnyView(VStack(spacing: Layout.gap) {
                Tile(family: .systemLarge) { AccountBalancesView(entry: accounts) }
                LockScreen {
                    Accessory(family: .accessoryInline) { LeftToSpendView(entry: categories) }
                    Accessory(family: .accessoryInline) { ReadyToAssignView(entry: snapshot) }
                    Accessory(family: .accessoryInline) { NetWorthView(entry: snapshot) }
                    HStack(spacing: Layout.gap) {
                        Accessory(family: .accessoryRectangular) { LeftToSpendView(entry: categories) }
                        Accessory(family: .accessoryRectangular) { ReadyToAssignView(entry: snapshot) }
                    }
                    HStack(spacing: Layout.gap) {
                        Accessory(family: .accessoryRectangular) { NetWorthView(entry: snapshot) }
                        Accessory(family: .accessoryCircular) { QuickAddView() }
                            .frame(width: Layout.size(.accessoryRectangular).width, alignment: .leading)
                    }
                }
            }),
            AnyView(VStack(spacing: Layout.gap) {
                HStack(spacing: Layout.gap) {
                    Tile(family: .systemSmall) { LeftToSpendView(entry: longCategory) }
                    Tile(family: .systemSmall) { LeftToSpendView(entry: longCategories) }
                }
                HStack(spacing: Layout.gap) {
                    Tile(family: .systemSmall) { AccountBalancesView(entry: longAccounts) }
                    Tile(family: .systemSmall) { NetWorthView(entry: long) }
                }
                HStack(spacing: Layout.gap) {
                    Tile(family: .systemSmall) { ReadyToAssignView(entry: long) }
                    Tile(family: .systemSmall) { MonthlySpendingView(entry: long) }
                }
                Tile(family: .systemMedium) { AccountBalancesView(entry: longAccounts) }
            }),
        ]
    }
}

private enum Layout {
    static let gap: CGFloat = 14
    static let margin: CGFloat = 20
    static let board = CGSize(width: size(.systemMedium).width + 2 * margin, height: 1000)

    /// Widget sizes on a 6.3-inch iPhone.
    static func size(_ family: WidgetFamily) -> CGSize {
        switch family {
        case .systemSmall: return CGSize(width: 170, height: 170)
        case .systemMedium: return CGSize(width: 364, height: 170)
        case .systemLarge: return CGSize(width: 364, height: 382)
        case .accessoryCircular: return CGSize(width: 76, height: 76)
        case .accessoryRectangular: return CGSize(width: 172, height: 76)
        case .accessoryInline: return CGSize(width: 324, height: 26)
        default: return CGSize(width: 170, height: 170)
        }
    }
}

/// A Home Screen backdrop the widgets sit on.
private struct Board: View {
    @Environment(\.colorScheme) private var colorScheme
    let content: AnyView

    var body: some View {
        content
            .frame(width: Layout.board.width, height: Layout.board.height)
            .background(
                LinearGradient(
                    colors: colorScheme == .dark
                        ? [Color(red: 0.12, green: 0.10, blue: 0.20), Color(red: 0.05, green: 0.07, blue: 0.13)]
                        : [Color(red: 0.91, green: 0.89, blue: 0.98), Color(red: 0.85, green: 0.89, blue: 0.96)],
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                )
            )
    }
}

/// A Home Screen widget: the system's content margins and rounded background around the widget's view.
private struct Tile<Content: View>: View {
    @Environment(\.colorScheme) private var colorScheme
    let family: WidgetFamily
    @ViewBuilder let content: () -> Content

    var body: some View {
        let size = Layout.size(family)
        content()
            .environment(\.previewWidgetFamily, family)
            .padding(16)
            .frame(width: size.width, height: size.height)
            .background(
                RoundedRectangle(cornerRadius: 22, style: .continuous)
                    .fill(colorScheme == .dark ? Color(white: 0.11) : Color.white)
                    .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(.fill.tertiary))
            )
    }
}

/// The Lock Screen, where accessory widgets draw in white over the wallpaper in either appearance.
private struct LockScreen<Content: View>: View {
    @ViewBuilder let content: () -> Content

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            content()
        }
        .padding(Layout.margin)
        .frame(width: Layout.size(.systemMedium).width, alignment: .leading)
        .background(
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .fill(LinearGradient(
                    colors: [Color(red: 0.20, green: 0.16, blue: 0.36), Color(red: 0.07, green: 0.10, blue: 0.22)],
                    startPoint: .top,
                    endPoint: .bottom
                ))
        )
        .environment(\.colorScheme, .dark)
    }
}

private struct Accessory<Content: View>: View {
    let family: WidgetFamily
    @ViewBuilder let content: () -> Content

    var body: some View {
        let size = Layout.size(family)
        content()
            .environment(\.previewWidgetFamily, family)
            .foregroundStyle(.white)
            .frame(
                width: family == .accessoryInline ? nil : size.width,
                height: size.height,
                alignment: family == .accessoryCircular ? .center : .leading
            )
            .background {
                if family == .accessoryCircular {
                    Circle().fill(.white.opacity(0.18))
                }
            }
    }
}

/// Demo amounts only: no real names, accounts or servers.
private enum Demo {
    static let categoryIds = ["groceries", "dining", "fuel", "fun", "phone", "coffee", "clothing", "gifts"]
    static let accountIds = ["checking", "savings", "card", "brokerage", "car-loan", "cash", "holiday"]

    static let snapshot = WidgetSnapshot(
        version: 1,
        month: WidgetSnapshotStore.monthId(for: Date()),
        state: "ready",
        budgetName: "Demo household",
        readyToAssign: "$842.65",
        readyToAssignNegative: false,
        spent: "$2,418.30",
        categories: [
            category("groceries", "Groceries", "$181.70"),
            WidgetSnapshot.Category(
                id: "dining",
                name: "Dining out",
                group: "Everyday",
                amount: "-$24.50",
                text: "$24.50 over",
                overspent: true
            ),
            category("fuel", "Fuel", "$84.00"),
            category("fun", "Fun money", "$65.00"),
            category("phone", "Phone", "$45.00"),
            category("coffee", "Coffee", "$18.50"),
            category("clothing", "Clothing", "$120.00"),
            category("gifts", "Gifts", "$40.00"),
        ],
        netWorth: WidgetSnapshot.NetWorth(
            total: "$48,126.40",
            negative: false,
            assets: "$52,360.40",
            debts: "$4,234.00"
        ),
        bills: [
            bill("internet", "Internet", 2, "$60.00"),
            bill("phone", "Phone", 5, "$45.00"),
            bill("streaming", "Streaming", 8, "$15.99"),
            bill("gym", "Gym", 9, "$32.00"),
            bill("rent", "Rent", 12, "$1,650.00"),
            bill("insurance", "Car insurance", 13, "$96.40"),
            bill("water", "Water", 14, "$38.20"),
        ],
        spending: WidgetSnapshot.Spending(
            spent: "$2,418.30",
            compared: "$215.80 less than this time last month",
            top: [
                WidgetSnapshot.SpendingCategory(name: "Rent", amount: "$1,650.00"),
                WidgetSnapshot.SpendingCategory(name: "Groceries", amount: "$418.30"),
                WidgetSnapshot.SpendingCategory(name: "Dining out", amount: "$224.50"),
            ]
        ),
        accounts: [
            WidgetSnapshot.Account(id: "checking", name: "Everyday checking", balance: "$3,842.15", negative: false),
            WidgetSnapshot.Account(id: "savings", name: "Emergency fund", balance: "$12,500.00", negative: false),
            WidgetSnapshot.Account(id: "card", name: "Rewards credit card", balance: "-$423.40", negative: true),
            WidgetSnapshot.Account(id: "brokerage", name: "Brokerage", balance: "$28,310.00", negative: false),
            WidgetSnapshot.Account(id: "car-loan", name: "Car loan", balance: "-$3,810.60", negative: true),
            WidgetSnapshot.Account(id: "cash", name: "Cash", balance: "$140.00", negative: false),
            WidgetSnapshot.Account(id: "holiday", name: "Holiday savings", balance: "$1,520.00", negative: false),
        ]
    )

    /// Not on the docs pages: long names and amounts, to check nothing is cut.
    static let long = WidgetSnapshot(
        version: 1,
        month: WidgetSnapshotStore.monthId(for: Date()),
        state: "ready",
        budgetName: "Shared household budget for the whole family",
        readyToAssign: "-$1,234,567.89",
        readyToAssignNegative: true,
        spent: "$987,654.32",
        categories: [
            WidgetSnapshot.Category(
                id: "rent",
                name: "Rent and household bills",
                group: "Bills",
                amount: "-$1,234,567.89",
                text: "$1,234,567.89 over",
                overspent: true
            ),
            category("groceries", "Weekly groceries and household supplies", "$12,345.67"),
        ],
        netWorth: WidgetSnapshot.NetWorth(
            total: "-$1,234,567.89",
            negative: true,
            assets: "$9,876,543.21",
            debts: "$11,111,111.10"
        ),
        spending: WidgetSnapshot.Spending(
            spent: "$987,654.32",
            compared: "$123,456.78 more than this time last month",
            top: [WidgetSnapshot.SpendingCategory(name: "Rent and household bills", amount: "$654,321.00")]
        ),
        accounts: [
            WidgetSnapshot.Account(
                id: "checking",
                name: "Joint everyday checking account",
                balance: "$12,345.67",
                negative: false
            ),
            WidgetSnapshot.Account(id: "loan", name: "Mortgage", balance: "-$1,234,567.89", negative: true),
        ]
    )

    private static func category(_ id: String, _ name: String, _ amount: String) -> WidgetSnapshot.Category {
        WidgetSnapshot.Category(id: id, name: name, group: "Everyday", amount: amount, text: amount, overspent: false)
    }

    private static func bill(_ id: String, _ name: String, _ inDays: Int, _ amount: String) -> WidgetSnapshot.Bill {
        let date = Calendar(identifier: .gregorian).date(byAdding: .day, value: inDays, to: Date()) ?? Date()
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "yyyy-MM-dd"
        return WidgetSnapshot.Bill(id: id, name: name, date: formatter.string(from: date), amount: amount)
    }
}
