import ComposeApp
import SwiftUI
#if canImport(FoundationModels)
import FoundationModels
#endif
import UIKit
import WidgetKit

@main
struct TandemApp: App {
    @UIApplicationDelegateAdaptor(TandemAppDelegate.self) private var appDelegate
    @State private var preferredScheme: ColorScheme?
    @StateObject private var keyboardCommands = TandemKeyboardCommands()

    var body: some Scene {
        WindowGroup {
            ComposeRootView(preferredScheme: $preferredScheme)
                .preferredColorScheme(preferredScheme)
                .ignoresSafeArea()
                .dropDestination(for: URL.self) { urls, _ in
                    guard let url = urls.first(where: StatementDrop.accepts) else { return false }
                    StatementDrop.openDropped(url)
                    return true
                }
                .onOpenURL { url in
                    if url.isFileURL {
                        if StatementDrop.accepts(url) { StatementDrop.open(url) }
                    } else {
                        _ = QuickActionEvents.shared.openLink(link: url.absoluteString)
                    }
                }
        }
        .commands {
            TandemCommands(model: keyboardCommands)
        }
    }
}

/// Statement files dropped on the window on a Mac or iPad, or opened from Files and Mail, go to statement import.
enum StatementDrop {
    static let extensions: Set<String> = ["csv", "tsv", "ofx", "qfx", "qif", "xlsx", "xml"]

    static func accepts(_ url: URL) -> Bool {
        url.isFileURL && extensions.contains(url.pathExtension.lowercased())
    }

    /// Kotlin reads the file off the main thread and holds its security-scoped access until the read ends.
    static func open(_ url: URL) {
        IosSharedFilesKt.openSharedStatement(url: url)
    }

    /// A dropped file is gone once the drop ends, so Kotlin reads a copy in tmp and deletes it when done.
    static func openDropped(_ url: URL) {
        let scoped = url.startAccessingSecurityScopedResource()
        defer { if scoped { url.stopAccessingSecurityScopedResource() } }
        let name = url.lastPathComponent
        let copy = FileManager.default.temporaryDirectory.appendingPathComponent("\(UUID().uuidString)-\(name)")
        do {
            try FileManager.default.copyItem(at: url, to: copy)
        } catch {
            IosSharedFilesKt.openUnreadableStatement(filename: name)
            return
        }
        IosSharedFilesKt.openDroppedStatement(file: copy, filename: name)
    }
}

/// Mirrors the menu rows of the Kotlin shortcut table, so the iPad menu bar lists them and sends the chosen one back.
private final class TandemKeyboardCommands: ObservableObject {
    @Published private(set) var commands: [KeyboardCommand] = []

    init() {
        KeyboardCommands.shared.observe { [weak self] commands in
            self?.commands = commands
        }
    }

    func menu(_ name: String) -> [KeyboardCommand] {
        commands.filter { $0.menu == name && $0.key.count <= 1 }
    }
}

private struct TandemCommands: Commands {
    @ObservedObject var model: TandemKeyboardCommands

    var body: some Commands {
        CommandGroup(replacing: .newItem) {
            buttons(KeyboardCommands.shared.MENU_FILE)
        }
        CommandMenu("Go") {
            buttons(KeyboardCommands.shared.MENU_GO)
        }
        CommandMenu("Budget") {
            buttons(KeyboardCommands.shared.MENU_BUDGET)
        }
        CommandGroup(replacing: .help) {
            buttons(KeyboardCommands.shared.MENU_HELP)
        }
    }

    /// Rows with a key first, then a divider and the rows that are only menu items.
    @ViewBuilder
    private func buttons(_ menu: String) -> some View {
        let rows = model.menu(menu)
        let keyed = rows.filter { !$0.key.isEmpty }
        let plain = rows.filter { $0.key.isEmpty }
        ForEach(keyed, id: \.commandId) { command in
            button(command)
                .keyboardShortcut(KeyEquivalent(Character(command.key)), modifiers: Self.modifiers(command))
        }
        if !keyed.isEmpty && !plain.isEmpty {
            Divider()
        }
        ForEach(plain, id: \.commandId) { command in
            button(command)
        }
    }

    private func button(_ command: KeyboardCommand) -> some View {
        Button(command.title) {
            KeyboardCommands.shared.perform(id: command.commandId)
        }
        .disabled(!command.enabled)
    }

    private static func modifiers(_ command: KeyboardCommand) -> EventModifiers {
        var modifiers: EventModifiers = []
        if command.command { modifiers.insert(.command) }
        if command.shift { modifiers.insert(.shift) }
        return modifiers
    }
}

private struct ComposeRootView: UIViewControllerRepresentable {
    @Binding var preferredScheme: ColorScheme?

    func makeCoordinator() -> Coordinator {
        Coordinator(preferredScheme: $preferredScheme)
    }

    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.mainViewController(
            onBackgroundSyncSettingsChanged: { enabled, unmeteredOnly, budgetId in
                IosBackgroundSyncScheduler.shared.update(
                    enabled: enabled.boolValue,
                    unmeteredOnly: unmeteredOnly.boolValue,
                    budgetId: budgetId
                )
            },
            onSystemAppearanceChanged: { isDark, followsSystem in
                context.coordinator.updateAppearance(isDark: isDark, followsSystem: followsSystem)
            },
            onRequestNotificationPermission: {
                IosBudgetNotifications.shared.requestPermission()
            },
            onOpenNotificationSettings: {
                IosBudgetNotifications.shared.openSettings()
            },
            onBudgetOwnerChanged: {
                DispatchQueue.main.async { WidgetRefresh.clearShownBudget() }
            },
            onBudgetClosed: {
                DispatchQueue.main.async { IosBudgetNotifications.shared.clearDelivered() }
            },
            windowControlsInset: { view in
                KotlinDouble(value: Self.windowControlsInset(in: view))
            }
        )
    }

    private static func windowControlsInset(in view: UIView) -> Double {
        if #available(iOS 26.0, *) {
            return Double(view.directionalEdgeInsets(for: .safeArea(cornerAdaptation: .horizontal)).leading)
        }
        return 0
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}

    final class Coordinator {
        private let preferredScheme: Binding<ColorScheme?>

        init(preferredScheme: Binding<ColorScheme?>) {
            self.preferredScheme = preferredScheme
        }

        func updateAppearance(isDark: KotlinBoolean, followsSystem: KotlinBoolean) {
            if followsSystem.boolValue {
                preferredScheme.wrappedValue = nil
            } else {
                preferredScheme.wrappedValue = isDark.boolValue ? .dark : .light
            }
        }
    }
}

private final class TandemAppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        if #available(iOS 26.0, *) {
            PostQuantumInbox.shared.install(kem: CryptoKitMlKem())
        }
        let finishedErase = IosDeviceErasureKt.finishInterruptedIosErase()
        IosBackgroundSyncScheduler.shared.register()
        TandemAutomationNotifications.shared.install()
        OnDeviceText.shared.reader = OnDevicePaymentReader()
        TandemAppShortcuts.updateAppShortcutParameters()
        PhoneWatchSession.shared.activate()
        if finishedErase {
            WidgetRefresh.clearShownBudget()
        }
        return true
    }

    func application(
        _ application: UIApplication,
        configurationForConnecting connectingSceneSession: UISceneSession,
        options: UIScene.ConnectionOptions
    ) -> UISceneConfiguration {
        if let shortcutItem = options.shortcutItem {
            _ = TandemSceneDelegate.handle(shortcutItem)
        }
        let configuration = UISceneConfiguration(name: nil, sessionRole: connectingSceneSession.role)
        configuration.delegateClass = TandemSceneDelegate.self
        return configuration
    }
}

private final class TandemSceneDelegate: NSObject, UIWindowSceneDelegate {
    static let addTransaction = "app.tandemforactual.add-transaction"

    static func handle(_ shortcutItem: UIApplicationShortcutItem) -> Bool {
        guard shortcutItem.type == addTransaction else { return false }
        QuickActionEvents.shared.requestAddTransaction(accountId: nil)
        return true
    }

    func sceneDidBecomeActive(_ scene: UIScene) {
        if let text = SharedTextInbox.take(from: UserDefaults(suiteName: SharedTextInbox.appGroup)) {
            QuickActionEvents.shared.shareText(text: text)
        }
    }

    func sceneDidEnterBackground(_ scene: UIScene) {
        WidgetRefresh.refresh()
    }

    func windowScene(
        _ windowScene: UIWindowScene,
        performActionFor shortcutItem: UIApplicationShortcutItem,
        completionHandler: @escaping (Bool) -> Void
    ) {
        completionHandler(Self.handle(shortcutItem))
    }
}

/// Saves the widgets' summary to the App Group and asks WidgetKit to redraw them, and sends the paired watch its own.
enum WidgetRefresh {
    /// Takes a budget that is no longer open here out of notifications, Shortcuts, Spotlight, the watch and
    /// the widgets,
    /// which redraw even when there is no summary to save.
    static func clearShownBudget() {
        IosBudgetNotifications.shared.clearDelivered()
        TandemAppShortcuts.updateAppShortcutParameters()
        refresh { WidgetCenter.shared.reloadAllTimelines() }
    }

    static func refresh(then done: @escaping () -> Void = {}) {
        PhoneWatchSession.shared.refreshSummary()
        SpotlightEntities.refresh()
        IosAppIconBadgeKt.refreshIosAppIconBadge()
        IosWidgetSnapshotKt.readIosWidgetSnapshot { json in
            if let json, WidgetSnapshotStore.save(json, to: WidgetSnapshotStore.fileURL()) {
                WidgetCenter.shared.reloadAllTimelines()
            }
            done()
        }
    }
}

/// Reads payment messages shared into Tandem with Apple's on-device model on iOS 26, so nothing leaves the device.
/// Without Apple Intelligence it answers nil and Tandem's own rules read the message.
final class OnDevicePaymentReader: NSObject, OnDeviceTransactionReader {
    func read(text: String, completion: @escaping (OnDeviceReading?) -> Void) {
        #if canImport(FoundationModels)
        if #available(iOS 26.0, *), SystemLanguageModel.default.availability == .available {
            Task {
                completion(await Self.ask(text))
            }
            return
        }
        #endif
        completion(nil)
    }

    #if canImport(FoundationModels)
    @available(iOS 26.0, *)
    private static func ask(_ text: String) async -> OnDeviceReading? {
        let session = LanguageModelSession(
            instructions:
                """
                You read one bank alert, payment notification or receipt and report the single payment it describes. \
                Copy the amount exactly as written. Never invent a value; leave a field empty when the message \
                doesn’t say it.
                """
        )
        guard let payment = try? await session.respond(to: text, generating: SharedPayment.self).content,
              !payment.amount.isEmpty
        else { return nil }
        return OnDeviceReading(
            amount: payment.amount,
            isIncome: payment.moneyIn,
            payee: payment.payee.isEmpty ? nil : payment.payee,
            date: payment.date.isEmpty ? nil : payment.date
        )
    }
    #endif
}

#if canImport(FoundationModels)
@available(iOS 26.0, *)
@Generable
struct SharedPayment {
    // swiftlint:disable:next line_length
    @Guide(description: "The amount paid or received, digits and decimal mark exactly as written in the message, without the currency")
    var amount: String

    @Guide(description: "True when money came in, such as a refund, salary or credit; false when it was spent")
    var moneyIn: Bool

    @Guide(description: "The shop, company or person paid or paying, or empty")
    var payee: String

    @Guide(description: "The payment date as YYYY-MM-DD, or empty when the message has none")
    var date: String
}
#endif
