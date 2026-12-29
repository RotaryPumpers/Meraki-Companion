import SwiftUI
import Foundation

extension ContentView {
    var recordRoastDate: BeanDay? { library.bagDates(for: library.details(selectedRecipe.id)).roastedOn }

    @ViewBuilder func recordBottomCard(compact: Bool, mini: Bool = false) -> some View {
        if link.liveMode {
            panel(inset: mini ? 6 : (compact ? 10 : 16)) {
                VStack(alignment: .leading, spacing: mini ? 4 : (compact ? 6 : 12)) {
                    HStack {
                        Text(link.replayMode ? "Recorded readings" : "Machine readings").font(.headline)
                        Spacer()
                        Text(link.reading?.noWaterFlow == true ? "No flow flag" :
                             "Water: " + formattedReading(link.reading?.waterRate, unit: "ml/s", digits: 2))
                            .font(.caption).foregroundStyle(palette.secondary)
                    }
                    HStack(spacing: mini ? 4 : 8) {
                        recipeMetric(mini ? "Brew" : "Brew boiler", formattedReading(link.reading?.brewBoiler, unit: "°C"), compact: compact)
                        recipeMetric(mini ? "Group" : "Group head", formattedReading(link.reading?.groupHead, unit: "°C"), compact: compact)
                        recipeMetric(mini ? "Steam" : "Steam boiler", formattedReading(link.reading?.steamBoiler, unit: "°C"), compact: compact)
                        recipeMetric(link.grindPreview.finalWeight != nil && link.reading?.activity != "Grinding" ? "Last grind" : "Grind", formattedReading(displayedGrind, unit: "g"), compact: compact)
                    }
                    HStack(spacing: 4) {
                        Text("Target: " + selectedRecipe.name)
                        Spacer(minLength: 2)
                        if link.grindPreview.finalWeight != nil, let duration = link.grindPreview.points.last?.time {
                            Text("Last grind: " + formattedReading(duration, unit: "s"))
                                .monospacedDigit()
                        }
                    }.font(.caption2).foregroundStyle(palette.secondary)
                        .lineLimit(1).minimumScaleFactor(0.8)
                    BeanAgeNote(day: recordRoastDate)
                }
            }
        } else {
            recipeCard(compact: compact, mini: mini)
        }
    }

    private func recipeCard(compact: Bool, mini: Bool) -> some View {
        panel(inset: mini ? 6 : (compact ? 10 : 16)) {
            VStack(alignment: .leading, spacing: mini ? 4 : (compact ? 6 : 12)) {
                HStack(alignment: .center) {
                    if !mini {
                        Image(systemName: "cup.and.saucer")
                            .font(.title3).foregroundStyle(palette.accent)
                            .frame(width: compact ? 34 : 46, height: compact ? 34 : 46).background(palette.soft, in: RoundedRectangle(cornerRadius: 12))
                    }
                    VStack(alignment: .leading, spacing: 3) {
                        Text(selectedRecipe.name).font(.headline).lineLimit(1).minimumScaleFactor(0.8)
                        if let roastDate = recordRoastDate {
                            BeanAgeNote(day: roastDate)
                        } else if !compact {
                            Text("Selected recipe").font(.caption).foregroundStyle(palette.secondary)
                        }
                    }
                    Spacer()
                    Button("Recipes") { selectedTab = 2 }
                        .font(.subheadline.weight(.medium))
                        .fixedSize()
                }
                if mini {
                    HStack(spacing: 4) { recipeMetrics(compact: true) }
                } else if #available(iOS 16.0, *), !CompanionCompatibility.forceLegacy {
                    ViewThatFits(in: .horizontal) {
                        HStack(spacing: 8) { recipeMetrics(compact: compact) }
                        legacyRecipeGrid(compact: compact)
                    }
                } else if !compact && !dynamicTypeSize.isAccessibilitySize {
                    HStack(spacing: 8) { recipeMetrics(compact: compact) }
                } else {
                    legacyRecipeGrid(compact: compact)
                }
            }
        }
    }

    private func legacyRecipeGrid(compact: Bool) -> some View {
        VStack(spacing: 8) {
            HStack(spacing: 8) {
                recipeMetric("Dose", "\(selectedRecipe.dose.formatted(.number.precision(.fractionLength(1)))) g", compact: compact)
                recipeMetric("Yield", "\(selectedRecipe.yield.formatted()) g", compact: compact)
            }
            HStack(spacing: 8) {
                recipeMetric("Temperature", "\(selectedRecipe.temperature)°C", compact: compact)
                recipeMetric("Time", "\(Int(selectedRecipe.duration)) s", compact: compact)
            }
        }
    }

    @ViewBuilder private func recipeMetrics(compact: Bool) -> some View {
        recipeMetric("Dose", "\(selectedRecipe.dose.formatted(.number.precision(.fractionLength(1)))) g", compact: compact)
        recipeMetric("Yield", "\(selectedRecipe.yield.formatted()) g", compact: compact)
        recipeMetric("Temperature", "\(selectedRecipe.temperature)°C", compact: compact)
        recipeMetric("Time", "\(Int(selectedRecipe.duration)) s", compact: compact)
    }

}
