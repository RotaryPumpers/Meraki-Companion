import Foundation
@preconcurrency import Network

extension SecureLinkSession {
    func startReplay(_ fixture: ReplaySession, speed: Int) -> Bool {
        guard !active, connection == nil, fixture.valid, [1, 4, 8].contains(speed) else { return false }
        replayTask?.cancel()
        let id = UUID()
        sessionID = id
        replayMode = true
        liveMode = true
        active = true
        reading = nil
        build = nil
        accepted = 0
        pendingShot = nil
        grindCandidate = nil
        replayTitle = fixture.title
        recordingMessage = nil
        dashboardRecordedShot = nil
        preview = LiveFlowPreview()
        grindPreview = LiveFlowPreview(grind: true)
        showGrind = false
        status = "REPLAY • Offline"
        replayTask = Task { @MainActor [weak self] in
            for frame in fixture.frames {
                if frame.gap_ns > 0 {
                    do { try await Task.sleep(nanoseconds: UInt64(frame.gap_ns) / UInt64(speed)) }
                    catch { return }
                }
                guard !Task.isCancelled, let self,
                      self.active, self.replayMode, self.sessionID == id else { return }
                self.ingest(frame, reading: LiveReading(frame: frame))
                self.accepted += 1
            }
            guard let self, self.sessionID == id, self.replayMode, !Task.isCancelled else { return }
            self.endReplay("Replay complete")
        }
        return true
    }

    func endReplay(_ message: String) {
        sessionID = UUID()
        replayTask?.cancel()
        replayTask = nil
        active = false
        // A stopped/mid-activity trace is not a completed extraction.
        closePendingShot()
        grindCandidate = nil
        preview.endReplay()
        grindPreview.endReplay()
        status = message
    }
}
