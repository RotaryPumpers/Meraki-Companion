import SwiftUI
import Foundation

extension ContentView {
    // MARK: Offline simulation only
    func startSimulation() {
        elapsed = 0
        currentWeight = 0
        currentFlow = 0
        lastShotSaved = false
        samples = [Sample(time: 0, weight: 0, flow: 0)]
        startedAt = Date()
        running = true
    }

    func stopSimulation() {
        if elapsed > (samples.last?.time ?? 0) {
            samples.append(Sample(time: elapsed, weight: currentWeight, flow: currentFlow))
        }
        running = false
        startedAt = nil
        // Interrupted simulations are kept on Record, but are not added as complete shots.
    }

    func updateSimulation() {
        guard running, let startedAt else { return }
        let next = min(selectedRecipe.duration, max(0, Date().timeIntervalSince(startedAt)))
        guard next > elapsed else { return }
        // Slow initial drips followed by a smoothly rising extraction rate.
        let p = max(0, min(1, (next - 4) / (selectedRecipe.duration - 4)))
        let nextWeight = selectedRecipe.yield * pow(p, 1.24)
        let calculatedFlow = max(0, (nextWeight - currentWeight) / max(0.001, next - elapsed))
        elapsed = next
        currentWeight = nextWeight
        currentFlow = calculatedFlow
        // Update the rings independently; new chart points are needed only every half second.
        if next >= selectedRecipe.duration || next - (samples.last?.time ?? 0) >= 0.49 {
            samples.append(Sample(time: next, weight: nextWeight, flow: calculatedFlow))
        }
        if next >= selectedRecipe.duration {
            running = false
            self.startedAt = nil
            lastShotSaved = saveShot(DemoShot(date: startedAt, recipe: selectedRecipe, samples: samples))
        }
    }
}
