import Foundation

extension SecureLinkSession {
    // Each record is an individual atomic file. Simulation, live and replay
    // storage are separate; an error cannot overwrite the rest of the journal.
    private func journalDirectory(_ source: ShotSource) throws -> URL {
        let root = try diagnostics().base
        let directory = root.appendingPathComponent(source == .live ? "live-shots-v1" : "replay-test-shots-v1",
                                                    isDirectory: true)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        return directory
    }

    func persist(_ shot: RecordedShot) throws {
        let url = try journalDirectory(shot.source).appendingPathComponent(shot.id.uuidString + ".json")
        let data = try JSONEncoder().encode(shot)
        guard data.count <= 1024 * 1024 else { throw CocoaError(.fileWriteUnknown) }
        try data.write(to: url, options: .atomic)
    }

    func loadRecordedJournals() {
        guard !journalsLoaded else { return }
        journalsLoaded = true
        liveShots = readJournal(.live)
        replayShots = readJournal(.replay)
    }

    private func readJournal(_ source: ShotSource) -> [RecordedShot] {
        var result: [RecordedShot] = []
        do {
            let directory = try journalDirectory(source)
            let urls = try FileManager.default.contentsOfDirectory(at: directory,
                        includingPropertiesForKeys: [.fileSizeKey, .isRegularFileKey],
                        options: [.skipsHiddenFiles])
            for url in urls where url.pathExtension == "json" {
                do {
                    let values = try url.resourceValues(forKeys: [.fileSizeKey, .isRegularFileKey])
                    guard values.isRegularFile == true, let size = values.fileSize,
                          size > 0, size <= 1024 * 1024 else { throw CocoaError(.fileReadCorruptFile) }
                    let shot = try JSONDecoder().decode(RecordedShot.self, from: Data(contentsOf: url))
                    guard shot.source == source, url.deletingPathExtension().lastPathComponent == shot.id.uuidString,
                          !shot.points.isEmpty, shot.points.count <= 1000 else { throw CocoaError(.fileReadCorruptFile) }
                    result.append(shot)
                } catch {
                    recordingError = "Some saved records could not be read. Original files were preserved."
                }
            }
        } catch {
            recordingError = "Could not load a recorded shot journal."
        }
        return result.sorted { $0.capturedAt > $1.capturedAt }
    }

    func editShot(_ id: UUID, source: ShotSource, entry: JournalEntry) throws {
        let records = source == .live ? liveShots : replayShots
        guard let index = records.firstIndex(where: { $0.id == id }) else { throw CocoaError(.fileNoSuchFile) }
        var shot = records[index]
        shot.entry = entry
        shot.review = entry.classification.review
        try persist(shot)
        if source == .live { liveShots[index] = shot } else { replayShots[index] = shot }
    }
}
