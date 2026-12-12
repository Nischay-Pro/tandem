import SwiftUI
import WidgetKit

private struct PreviewWidgetFamilyKey: EnvironmentKey {
    static let defaultValue: WidgetFamily = .systemSmall
}

extension EnvironmentValues {
    var previewWidgetFamily: WidgetFamily {
        get { self[PreviewWidgetFamilyKey.self] }
        set { self[PreviewWidgetFamilyKey.self] = newValue }
    }
}
