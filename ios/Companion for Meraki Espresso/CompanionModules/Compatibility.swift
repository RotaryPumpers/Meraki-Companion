import SwiftUI
import Foundation

// A launch-only switch to exercise the legacy presentation on today's simulator.
// It does not affect storage, networking, or recording.
enum CompanionCompatibility {
    static var useLegacyLayout: Bool {
        if #available(iOS 16.0, *) { return forceLegacy }
        return true
    }
    static var forceLegacy: Bool {
        ProcessInfo.processInfo.arguments.contains("--companion-legacy-ui")
    }
}

struct CompanionNavigation<Content: View>: View {
    private let content: Content
    init(@ViewBuilder content: () -> Content) { self.content = content() }
    @ViewBuilder var body: some View {
        if #available(iOS 16.0, *), !CompanionCompatibility.forceLegacy {
            NavigationStack { content }
        } else {
            NavigationView { content }
                .navigationViewStyle(.stack)
        }
    }
}

struct CompanionLabeledContent: View {
    let title: String
    let value: String
    init(_ title: String, value: String) {
        self.title = title
        self.value = value
    }
    @ViewBuilder var body: some View {
        if #available(iOS 16.0, *), !CompanionCompatibility.forceLegacy {
            LabeledContent(title, value: value)
        } else {
            HStack(alignment: .firstTextBaseline) {
                Text(title)
                Spacer(minLength: 8)
                Text(value).foregroundColor(.secondary).multilineTextAlignment(.trailing)
            }
        }
    }
}

extension View {
    @ViewBuilder func companionTabTint(_ color: Color) -> some View {
        if #available(iOS 16.0, *), !CompanionCompatibility.forceLegacy {
            self.tint(color)
        } else {
            self.accentColor(color)
        }
    }

    @ViewBuilder func companionHideNavigationBar() -> some View {
        if #available(iOS 16.0, *), !CompanionCompatibility.forceLegacy {
            self.toolbar(.hidden, for: .navigationBar)
        } else {
            self.navigationBarHidden(true)
        }
    }

    @ViewBuilder func companionShowLegacyNavigationBar() -> some View {
        if #available(iOS 16.0, *), !CompanionCompatibility.forceLegacy {
            self
        } else {
            self.navigationBarHidden(false)
        }
    }

    @ViewBuilder func companionScrollBounce() -> some View {
        if #available(iOS 16.4, *), !CompanionCompatibility.forceLegacy {
            self.scrollBounceBehavior(.basedOnSize)
        } else {
            self
        }
    }

    @ViewBuilder func companionSemibold() -> some View {
        if #available(iOS 16.0, *), !CompanionCompatibility.forceLegacy {
            self.fontWeight(.semibold)
        } else {
            self.font(.body.weight(.semibold))
        }
    }

    @ViewBuilder func companionOnChange<V: Equatable>(of value: V, action: @escaping (V) -> Void) -> some View {
        if #available(iOS 17.0, *), !CompanionCompatibility.forceLegacy {
            self.onChange(of: value) { _, newValue in action(newValue) }
        } else {
            self.onChange(of: value, perform: action)
        }
    }
}
