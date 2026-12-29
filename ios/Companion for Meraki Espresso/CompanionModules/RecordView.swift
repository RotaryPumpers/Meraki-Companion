import SwiftUI
import Foundation

extension ContentView {
    var showingGrind: Bool { link.liveMode && link.showGrind }
    private var selectedPreview: LiveFlowPreview { showingGrind ? link.grindPreview : link.preview }
    private var targetWeight: Double { showingGrind ? selectedRecipe.dose : selectedRecipe.yield }
    private var liveWeight: Double? {
        guard let reading = link.reading else { return nil }
        let preview = selectedPreview
        let raw = showingGrind ? reading.grindWeight : reading.cupWeight
        if preview.capturing { return raw }
        if let final = preview.finalWeight { return final }
        if reading.activity == "Idle" {
            return idleScale(raw)
        }
        return raw
    }
    private var weight: Double { link.liveMode ? (liveWeight ?? 0) : currentWeight }
    // Presentation only; signed measurements remain untouched in the stream and log.
    private func idleScale(_ value: Double) -> Double? {
        if abs(value) <= 0.5 { return 0 }
        return value < 0 ? nil : value
    }
    var displayedGrind: Double? {
        guard let reading = link.reading else { return nil }
        if reading.activity == "Grinding" { return reading.grindWeight }
        if let final = link.grindPreview.finalWeight { return final }
        return idleScale(reading.grindWeight)
    }
    private var endedBrew: Bool {
        link.liveMode ? (link.preview.finalWeight != nil && !link.preview.capturing &&
                         link.preview.status == "Ended · not saved") : complete && !running
    }

    private var cupFlow: Double? {
        if endedBrew {
            if link.liveMode, let shot = link.dashboardRecordedShot {
                return ExtractionStatistics(shot: shot).averageFlow
            }
            return ExtractionStatistics(samples: graphPoints, settledYield: weight).averageFlow
        }
        if link.liveMode {
            if link.preview.capturing { return link.preview.flow }
            return link.reading?.activity == "Idle" && link.preview.points.isEmpty ? 0 : nil
        }
        return running ? currentFlow : (samples.isEmpty ? 0 : nil)
    }

    private var actualRatio: Double? {
        guard endedBrew else { return nil }
        if link.liveMode { return link.dashboardRecordedShot?.measuredRatio }
        return selectedRecipe.dose > 0 ? weight / selectedRecipe.dose : nil
    }
    private var displayElapsed: Double { link.liveMode ? (selectedPreview.points.last?.time ?? 0) : elapsed }
    private var graphPoints: [Sample] { link.liveMode ? selectedPreview.points : samples }
    private var isFlowing: Bool { link.liveMode ? selectedPreview.capturing : running }
    var hasLiveReading: Bool { link.reading != nil }
    func formattedReading(_ value: Double?, unit: String = "", digits: Int = 1) -> String {
        guard let value else { return "—" }
        let number = value.formatted(.number.precision(.fractionLength(digits)))
        return unit.isEmpty ? number : "\(number) \(unit)"
    }
    private var complete: Bool { !samples.isEmpty && elapsed >= selectedRecipe.duration }
    private var phase: String {
        if link.liveMode {
            if link.replayMode && !link.active && selectedPreview.status == "Interrupted · not saved" {
                return "Replay interrupted"
            }
            if link.reading?.activity == "Idle", selectedPreview.finalWeight != nil {
                return showingGrind ? "Grind ended" : "Extraction ended"
            }
            if link.reconnecting { return "Reconnecting…" }
            return link.reading?.activity ?? (link.active ? "Connecting…" : "Disconnected")
        }
        if running { return elapsed < 4 ? "Pre-infusion" : "Brewing" }
        if samples.isEmpty { return "Ready" }
        return complete ? (lastShotSaved ? "Shot saved" : "Complete — not saved") : "Stopped — not saved"
    }

    // MARK: Record
    var recordPage: some View {
        GeometryReader { geometry in
            let wide = geometry.size.width >= 660 && !dynamicTypeSize.isAccessibilitySize
            let compact = !wide && !dynamicTypeSize.isAccessibilitySize
            let roomy = wide && geometry.size.width >= 730 && geometry.size.height >= 850
            // Explicitly choose the fixed dashboard on standard portrait phones and full-sized iPad windows.
            // Short windows and accessibility text sizes retain a separately rendered scrolling layout.
            let legacy = CompanionCompatibility.useLegacyLayout
            let smallPhone = compact && (geometry.size.height < 700 || geometry.size.width < 370) &&
                (legacy || geometry.size.height < 620 || geometry.size.width < 370)
            let roastLineHeight: CGFloat = recordRoastDate == nil ? 0 : 18
            let miniFixed = smallPhone && geometry.size.width >= 320 &&
                geometry.size.height >= 498 + roastLineHeight && dynamicTypeSize <= .large && journalError == nil
            let fixed = !dynamicTypeSize.isAccessibilitySize &&
                ((wide && geometry.size.height >= (legacy ? 700 : 610)) ||
                 (compact && geometry.size.width >= 370 && geometry.size.height >= (legacy ? 700 : 620) + roastLineHeight))
            let tight = geometry.size.height < (wide ? 710 : 760)

            VStack(alignment: .leading, spacing: compact ? 8 : 16) {
                // Keep the page title outside any scrolling content.
                HStack(alignment: .center, spacing: smallPhone ? 6 : 8) {
                    if compact {
                        Text("Record").font((smallPhone ? Font.title2 : .title).weight(.bold)).foregroundStyle(palette.text)
                    } else {
                        header("Record", subtitle: "Companion for Meraki Espresso")
                    }
                    Spacer(minLength: 8)
                    Button {
                        showReplay = true
                    } label: {
                        Label("Replay", systemImage: "play.rectangle")
                            .font((smallPhone ? Font.footnote : .subheadline).weight(.semibold))
                            .lineLimit(compact ? 1 : nil)
                            .foregroundStyle(palette.accent)
                            .frame(minHeight: smallPhone ? 44 : nil)
                    }
                    .buttonStyle(.plain)
                    .disabled(running || link.active)
                    Button {
                        linkSheet = !link.active && (try? PairingStore.load()) == nil ? .setup : .connection
                    } label: {
                        Label(link.replayMode ? "Offline" : (link.reading != nil ? "Connected" : "Secure Link"), systemImage: !link.replayMode && link.reading != nil ? "checkmark.shield" : "link")
                            .font((smallPhone ? Font.footnote : .subheadline).weight(.semibold))
                            .lineLimit(compact ? 1 : nil)
                            .minimumScaleFactor(compact ? 0.85 : 1)
                            .foregroundStyle(palette.accent)
                            .frame(minHeight: smallPhone ? 44 : nil)
                            .padding(.vertical, smallPhone ? 0 : 4)
                    }
                    .buttonStyle(.plain)
                    .disabled(running || link.replayMode)
                    .accessibilityHint("Open read-only Secure Link settings")
                }

                if miniFixed {
                    recordDashboard(wide: false, compact: true, roomy: false, tight: true, fixed: true, mini: true)
                        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                } else if fixed {
                    recordDashboard(wide: wide, compact: compact, roomy: roomy, tight: tight, fixed: true)
                        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                } else {
                    ScrollView {
                        recordDashboard(wide: wide, compact: compact, roomy: false, tight: smallPhone, fixed: false, mini: smallPhone && dynamicTypeSize <= .large)
                    }
                    .companionScrollBounce()
                    .clipped()
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                }
            }
            .padding(.horizontal, compact ? 12 : 16)
            .padding(.vertical, compact ? 6 : 16)
            .frame(maxWidth: 1100, maxHeight: .infinity, alignment: .topLeading)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
            .background(palette.background)
        }
    }

    private func recordDashboard(wide: Bool, compact: Bool, roomy: Bool, tight: Bool, fixed: Bool, mini: Bool = false) -> some View {
        VStack(alignment: .leading, spacing: compact ? (tight ? 6 : 8) : 16) {
            if wide {
                if #available(iOS 16.0, *), !CompanionCompatibility.forceLegacy {
                    EqualHeightCards(spacing: 16) {
                        progressCard(compact: false, roomy: roomy, stretch: true, tight: tight)
                        graphCard(compact: false, roomy: roomy, stretch: true, tight: tight)
                    }
                    .fixedSize(horizontal: false, vertical: true)
                } else {
                    HStack(alignment: .top, spacing: 16) {
                        progressCard(compact: false, roomy: roomy, stretch: false, tight: tight)
                        graphCard(compact: false, roomy: roomy, stretch: false, tight: tight)
                    }
                    .fixedSize(horizontal: false, vertical: true)
                }
                recordBottomCard(compact: tight)
                    .fixedSize(horizontal: false, vertical: true)
            } else {
                progressCard(compact: compact, roomy: false, stretch: false, tight: tight, mini: mini)
                    .fixedSize(horizontal: false, vertical: true)
                graphCard(compact: compact, roomy: false, stretch: fixed, tight: tight, mini: mini)
                recordBottomCard(compact: compact, mini: mini)
                    .fixedSize(horizontal: false, vertical: true)
            }
            if let journalError {
                Text(journalError).font(.caption).foregroundStyle(palette.secondary)
            }
        }
    }

    private func progressCard(compact: Bool, roomy: Bool, stretch: Bool, tight: Bool, mini: Bool = false) -> some View {
        return panel(inset: mini ? 6 : (compact ? (tight ? 8 : 10) : 16), stretch: stretch) {
            VStack(spacing: mini ? 4 : (compact ? (tight ? 5 : 7) : 14)) {
                HStack {
                    HStack(spacing: 7) {
                        Circle().fill(isFlowing || hasLiveReading ? palette.accent : sage).frame(width: 8, height: 8)
                        Text(phase).font(.subheadline.weight(.semibold)).lineLimit(1).minimumScaleFactor(0.75)
                    }
                    Spacer()
                    Text(link.replayMode ? (link.active ? "REPLAY · Offline" : "REPLAY · Ended") : (link.liveMode ? (hasLiveReading ? "LIVE · Read only" : "Live mode") : "Simulation")).font(.caption.weight(.semibold)).foregroundStyle(palette.secondary).lineLimit(1).minimumScaleFactor(0.8)
                }
                if mini {
                    HStack(spacing: 8) {
                        progressRing(compact: true, roomy: false, tight: true, mini: true)
                        VStack(spacing: 6) {
                            VStack(spacing: 3) { progressMetrics(vertical: true, compact: true) }
                            recordAction(mini: true)
                        }
                    }.frame(maxWidth: .infinity)
                } else {
                    progressRing(compact: compact, roomy: roomy, tight: tight, mini: false)
                    HStack { progressMetrics(vertical: false, compact: compact) }
                    recordAction(mini: false)
                }
            }
        }
    }

    // Keep the compact action beside the dial with a full-height tap target.
    private func recordAction(mini: Bool) -> some View {
        Button {
            if link.liveMode {
                if link.active { link.stop() } else { link.useSimulation() }
            } else if running { stopSimulation() } else { startSimulation() }
        } label: {
            Label(link.liveMode ? (link.active ? (link.replayMode ? "Stop replay" : "Disconnect") : "Return to simulation") : (running ? "Stop simulation" : "Simulate shot"),
                  systemImage: link.liveMode ? (link.active ? "xmark.circle" : "play.fill") : (running ? "stop.fill" : "play.fill"))
                .font((mini ? Font.footnote : .subheadline).weight(.semibold))
                .lineLimit(mini ? 1 : nil)
                .minimumScaleFactor(mini ? 0.85 : 1)
                .foregroundStyle(palette.dark ? Color.black : Color.white)
                .frame(maxWidth: .infinity, minHeight: 44)
                .background(palette.accent, in: Capsule())
                .contentShape(Capsule())
        }
        .buttonStyle(.plain)
    }

    private func progressRing(compact: Bool, roomy: Bool, tight: Bool, mini: Bool) -> some View {
        let ringSize: CGFloat = mini ? 98 : (compact ? (tight ? 132 : 146) : (roomy ? 300 : (tight ? 198 : 238)))
        return ZStack {
                    Circle().stroke(palette.line, lineWidth: mini ? 7 : (compact ? 9 : 13))
                    Circle().trim(from: 0, to: CGFloat(max(0, min(weight / targetWeight, 1))))
                        .stroke(palette.weight, style: StrokeStyle(lineWidth: mini ? 7 : (compact ? 9 : 13), lineCap: .round))
                        .rotationEffect(.degrees(-90))
                    if !showingGrind {
                        Circle().stroke(palette.line, lineWidth: mini ? 5 : (compact ? 6 : 9)).padding(mini ? 12 : (compact ? 16 : 23))
                        Circle().trim(from: CGFloat(selectedRecipe.minimum / selectedRecipe.clockLimit), to: CGFloat(selectedRecipe.maximum / selectedRecipe.clockLimit))
                            .stroke(sage.opacity(0.75), lineWidth: mini ? 5 : (compact ? 6 : 9))
                            .rotationEffect(.degrees(-90)).padding(mini ? 12 : (compact ? 16 : 23))
                        Circle().trim(from: 0, to: CGFloat(min(displayElapsed / selectedRecipe.clockLimit, 1)))
                            .stroke(palette.accent, style: StrokeStyle(lineWidth: mini ? 5 : (compact ? 6 : 9), lineCap: .round))
                            .rotationEffect(.degrees(-90)).padding(mini ? 12 : (compact ? 16 : 23))
                    }
                    VStack(spacing: 2) {
                        if !mini {
                            Image(systemName: showingGrind ? "scalemass.fill" : "cup.and.saucer.fill")
                                .font(.system(size: compact ? 16 : 23, weight: .medium)).foregroundStyle(palette.accent)
                                .accessibilityHidden(true)
                        }
                        Text(link.liveMode && liveWeight == nil ? "—" : weight.formatted(.number.precision(.fractionLength(1))))
                            .font(.system(size: mini ? 24 : (compact ? 32 : 48), weight: .semibold, design: .rounded)).monospacedDigit()
                            .minimumScaleFactor(0.6).lineLimit(1)
                        Text(link.liveMode && !mini ? "g / target \(targetWeight.formatted()) g" : "g / \(targetWeight.formatted()) g")
                            .font(mini ? .caption2 : .caption).foregroundStyle(palette.secondary).lineLimit(1)
                            .accessibilityLabel("grams, target \(targetWeight.formatted()) grams")
                        Text(link.liveMode && graphPoints.isEmpty ? "— s" : "\(displayElapsed.formatted(.number.precision(.fractionLength(1)))) s")
                            .font((mini ? Font.caption : (compact ? Font.subheadline : .title3)).weight(.semibold)).monospacedDigit().foregroundStyle(palette.accent)
                    }
                    .padding(mini ? 14 : (compact ? (tight ? 19 : 22) : 38))
                }
                .frame(width: ringSize, height: ringSize)
                .padding(mini ? 4 : 0)
                .aspectRatio(1, contentMode: .fit)
                .accessibilityElement(children: .combine)
    }

    @ViewBuilder private func progressMetrics(vertical: Bool, compact: Bool) -> some View {
        if showingGrind {
            progressMetric("Dose target", value: formattedReading(selectedRecipe.dose), unit: "g", vertical: vertical)
            metricDivider(vertical: vertical, compact: compact)
            progressMetric("Grind time", value: graphPoints.isEmpty ? "—" : formattedReading(displayElapsed), unit: "s", vertical: vertical)
            metricDivider(vertical: vertical, compact: compact)
            progressMetric("Dose difference", value: formattedReading(liveWeight.map { $0 - selectedRecipe.dose }), unit: "g", vertical: vertical)
        } else {
            progressMetric(endedBrew ? "Avg. cup flow" : "Cup flow", value: formattedReading(cupFlow, digits: endedBrew ? 2 : 1), unit: "g/s", vertical: vertical)
            metricDivider(vertical: vertical, compact: compact)
            progressMetric("Target time", value: "\(Int(selectedRecipe.minimum))–\(Int(selectedRecipe.maximum))", unit: "s", vertical: vertical)
            metricDivider(vertical: vertical, compact: compact)
            if endedBrew {
                progressMetric(link.liveMode ? "Scale ratio" : "Sim. ratio",
                               value: actualRatio.map { "1:" + formattedReading($0, digits: 2) } ?? "—",
                               unit: "", vertical: vertical)
            } else {
                progressMetric("Target ratio", value: "1:" + formattedReading(selectedRecipe.yield / selectedRecipe.dose),
                               unit: "", vertical: vertical)
            }
        }
    }

    @ViewBuilder private func metricDivider(vertical: Bool, compact: Bool) -> some View {
        if vertical { Divider() } else { Divider().frame(height: compact ? 28 : 35) }
    }

    @ViewBuilder private func progressMetric(_ label: String, value: String, unit: String, vertical: Bool) -> some View {
        if vertical {
            HStack(spacing: 4) {
                Text(label).font(.caption2).foregroundStyle(palette.secondary).fixedSize(horizontal: false, vertical: true)
                Spacer(minLength: 2)
                Text(unit.isEmpty ? value : value + " " + unit).font(.caption.weight(.semibold))
                    .monospacedDigit().lineLimit(1).minimumScaleFactor(0.8)
            }.frame(maxWidth: .infinity, alignment: .leading)
        } else {
            metric(label, value: value, unit: unit)
        }
    }

    private func graphCard(compact: Bool, roomy: Bool, stretch: Bool, tight: Bool, mini: Bool = false) -> some View {
        let chartHeight: CGFloat = mini ? 72 : compact ? (tight ? 100 : 126) : (roomy ? 260 : (tight ? 170 : 205))
        return panel(inset: mini ? 6 : (compact ? (tight ? 8 : 10) : 16), stretch: stretch) {
            VStack(alignment: .leading, spacing: mini ? 4 : (compact ? (tight ? 5 : 7) : 11)) {
                HStack {
                    Text(showingGrind ? "Grinding" : "Extraction").font(.headline)
                    Spacer()
                    Text(link.liveMode ? (showingGrind ? selectedPreview.status : (link.recordingMessage ?? selectedPreview.status)) : (running ? "Live simulation" : samples.isEmpty ? "Waiting" : complete ? "Complete" : "Interrupted"))
                        .font(.caption).foregroundStyle(palette.secondary).lineLimit(1).minimumScaleFactor(0.75)
                }
                if showingGrind {
                    Text("Dose weight").font(.subheadline.weight(.medium))
                        .frame(maxWidth: .infinity, minHeight: 28)
                        .background(palette.soft, in: Capsule())
                } else {
                    Picker("Graph", selection: $plotMode) {
                        ForEach(PlotMode.allCases) { mode in Text(mode.rawValue).tag(mode) }
                    }.pickerStyle(.segmented)
                }
                ExtractionPlot(points: graphPoints, recipe: selectedRecipe, mode: showingGrind ? .weight : plotMode, dark: palette.dark, live: link.liveMode, grind: showingGrind, replay: link.replayMode)
                    .equatable()
                    .frame(minHeight: chartHeight, maxHeight: stretch ? .infinity : chartHeight)
                HStack(spacing: 12) {
                    legend(palette.weight, showingGrind ? "Dose (g)" : (plotMode == .weight ? "Weight (g)" : "Cup flow (g/s)"))
                    legend(showingGrind ? palette.accent : sage, showingGrind ? "Target dose" : "Target window")
                }
                .font(.caption2).foregroundStyle(palette.secondary)

            }
        }
    }
}
