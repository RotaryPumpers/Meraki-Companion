import Foundation

// A single observed idle → active → idle event, not an inferred dose or recipe.
struct PendingShot {
    let id = UUID()
    let source: ShotSource
    let capturedAt: Date
    let replayTitle: String?
    var grind: RecordedGrind? = nil
    var points: [RecordedPoint] = []
    var ended = false
    var settledYield: Double? = nil

    var classified: RecordedShot? {
        guard ended, let settledYield, let first = points.first,
              let last = points.last, points.count >= 10,
              (10...180).contains(last.time),
              abs(first.weight) <= 2, settledYield >= 10,
              settledYield - first.weight >= 10,
              !points.contains(where: { $0.noWaterFlow }) else { return nil }
        // Reject clear container removal/tare and implausibly abrupt changes.
        // Do not rely on a recipe target or assume that every group flow is coffee.
        for (a, b) in zip(points, points.dropFirst()) {
            let dt = b.time - a.time
            let dw = b.weight - a.weight
            guard dt > 0, dw >= -2, dw <= max(5, 12 * dt) else { return nil }
        }
        return RecordedShot(id: id, source: source, capturedAt: capturedAt,
                            replayTitle: replayTitle, points: points, settledYield: settledYield, grind: grind)
    }
}

extension SecureLinkSession {
    func ingest(_ frame: LinkFrame, reading sample: LiveReading) {
        reading = sample
        let wasCapturing = preview.capturing
        let wasGrinding = grindPreview.capturing
        let wasGrindSettling = grindPreview.settling
        grindPreview.accept(frame, reading: sample)
        updateGrindCandidate(frame, reading: sample, wasGrinding: wasGrinding,
                             wasSettling: wasGrindSettling)
        preview.accept(frame, reading: sample)
        updateShotRecording(wasCapturing: wasCapturing, reading: sample, uptime: frame.uptime_ns)
        if sample.activity == "Grinding" { showGrind = true }
        else if sample.activity == "Brew / group flow" { showGrind = false }
    }

    func updateShotRecording(wasCapturing: Bool, reading: LiveReading, uptime: Int64) {
        // A completed event may still be settling when a new flow starts.
        // Commit the previous event before examining the new capture.
        if pendingShot?.ended == true {
            if !preview.capturing, let final = preview.finalWeight {
                pendingShot?.settledYield = final
            }
            if preview.capturing || !preview.settling {
                commitPendingShot()
            }
        }
        if preview.capturing {
            if !wasCapturing {
                dashboardRecordedShot = nil
                pendingShot = PendingShot(source: replayMode ? .replay : .live,
                                          capturedAt: reading.receivedAt, replayTitle: replayTitle,
                                          grind: grindCandidate?.match(at: uptime))
                recordingMessage = "Recording…"
            }
            if let point = preview.points.last {
                pendingShot?.points.append(RecordedPoint(point: point, reading: reading))
            }
        } else if wasCapturing {
            if preview.status == "Ended · not saved", let final = preview.finalWeight,
               pendingShot != nil {
                pendingShot?.ended = true
                pendingShot?.settledYield = final
                recordingMessage = "Settling…"
                if !preview.settling { commitPendingShot() }
            } else {
                pendingShot = nil
                grindCandidate = nil // An ambiguous interrupted flow may have used the dose.
                recordingMessage = "Interrupted · not saved"
            }
        } else if reading.activity == "Brew / group flow" && pendingShot == nil {
            // A new mid-flow attach or invalid trace must not inherit an old saved badge.
            recordingMessage = nil
            grindCandidate = nil // Mid-flow attach is not evidence of an unused dose.
        }
    }

    func closePendingShot() {
        if pendingShot?.ended == true { commitPendingShot() }
        else if pendingShot != nil {
            pendingShot = nil
            recordingMessage = "Interrupted · not saved"
        }
    }

    private func commitPendingShot() {
        let shot = pendingShot?.classified
        // A qualifying extraction consumes its match even if saving fails.
        // A clean short group-flow/flush does not consume it. Longer or
        // ambiguous rejected flows consume it conservatively.
        if let pending = pendingShot, let match = pending.grind,
           grindCandidate?.id == match.id {
            let shortCleanFlow = pending.ended && (pending.points.last?.time ?? 180) < 10 &&
                !pending.points.contains(where: { $0.noWaterFlow })
            if shot != nil || !shortCleanFlow { grindCandidate = nil }
        }
        pendingShot = nil
        guard let shot else {
            recordingMessage = "Not saved · criteria unmet"
            return
        }
        dashboardRecordedShot = shot
        loadRecordedJournals()
        do {
            try persist(shot)
            if shot.source == .live { liveShots.insert(shot, at: 0) }
            else { replayShots.insert(shot, at: 0) }
            recordingMessage = shot.source == .live ? "Saved · review" : "Replay test saved"
        } catch {
            recordingError = "Could not save the extraction to local storage."
            recordingMessage = "Save failed"
        }
    }
}
