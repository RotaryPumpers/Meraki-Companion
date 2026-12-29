import SwiftUI
import Foundation

// Companion for Meraki Espresso — Alpha 0.5.17
// Automatic observed extraction recording, separate replay test journal, read-only Secure Link.

struct ContentView: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.scenePhase) private var scenePhase
    @StateObject var link = SecureLinkSession()
    @StateObject var careJournal = CareJournal()
    @AppStorage("secureLink.lastAddress") private var rememberedAddress = ""
    @State private var linkAddress = ""
    @State private var linkToken = ""
    @State private var linkFingerprint = ""
    @State var library = RecipeLibrary()
    @State var recipesReady = false
    @State var showingBeans = false
    @State var resettingRecipe: Recipe?
    @State var recipeDraft: RecipeDraft?
    @State var recipeAfterBeanLibrary: RecipeDraft?
    @State var applyingRecipe: Recipe?
    @State var deletingRecipe: Recipe?
    @State var recipeError: String?
    var selectedRecipe: Recipe { library.selected }
    @State var elapsed = 0.0
    @State var running = false
    @State var startedAt: Date?
    @State var samples: [Sample] = []
    @State var currentWeight = 0.0
    @State var currentFlow = 0.0
    @State var journalLoaded = false
    @State var journalWritable = false
    @State var journalError: String?
    @State var lastShotSaved = false
    @Environment(\.dynamicTypeSize) var dynamicTypeSize
    @State var journal: [DemoShot] = []
    @State var plotMode: PlotMode = .weight
    @State var selectedTab = 0
    enum LinkSheet: Int, Identifiable {
        case setup, connection
        var id: Int { rawValue }
    }
    @State var linkSheet: LinkSheet?
    @State var showReplay = false
    var palette: Palette { Palette(dark: colorScheme == .dark) }
    var body: some View {
        TabView(selection: $selectedTab) {
            recordPage
                .tabItem { Label("Record", systemImage: "circle.inset.filled") }
                .tag(0)
            shotsPage
                .tabItem { Label("Shots", systemImage: "chart.xyaxis.line") }
                .tag(1)
            recipesPage
                .tabItem { Label("Recipes", systemImage: "cup.and.saucer") }
                .tag(2)
            carePage
                .tabItem { Label("Care", systemImage: "wrench.and.screwdriver") }
                .badge(careDueCount)
                .tag(3)
        }
        .companionTabTint(palette.accent)
        .sheet(item: $linkSheet) { page in
            SecureLinkView(session: link, address: $linkAddress, token: $linkToken,
                           fingerprint: $linkFingerprint, guided: page == .setup).tint(palette.accent)
        }
        .sheet(isPresented: $showReplay) {
            ReplayPanel(session: link).tint(palette.accent)
        }
        .companionOnChange(of: scenePhase) { newPhase in
            if newPhase == .background { link.stop(background: true) }
        }
        .companionOnChange(of: hasLiveReading) { available in
            if available && !link.replayMode {
                let value = linkAddress.trimmingCharacters(in: .whitespacesAndNewlines)
                if privateLANAddress(value) { rememberedAddress = value }
            }
        }
        .onAppear {
            link.loadRecordedJournals()
            if linkAddress.isEmpty && privateLANAddress(rememberedAddress) {
                linkAddress = rememberedAddress
            }
            loadRecipes()
            careJournal.load()
            loadJournal()
        }
        .task(id: running) {
            guard running else { return }
            while !Task.isCancelled && running {
                do { try await Task.sleep(nanoseconds: 250_000_000) }
                catch { return }
                guard !Task.isCancelled else { return }
                updateSimulation()
            }
        }
    }
}
