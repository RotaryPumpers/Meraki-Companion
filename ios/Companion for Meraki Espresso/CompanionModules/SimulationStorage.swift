import SwiftUI
import Foundation

extension ContentView {
    // MARK: Local simulated shot journal
    private func journalURL() throws -> URL {
        try FileManager.default.url(for: .applicationSupportDirectory, in: .userDomainMask,
                                    appropriateFor: nil, create: true)
            .appendingPathComponent("simulated-shots-v1.json")
    }

    func loadJournal() {
        guard !journalLoaded else { return }
        journalLoaded = true
        do {
            let url = try journalURL()
            do {
                let data = try Data(contentsOf: url)
                journal = try JSONDecoder().decode([DemoShot].self, from: data)
            } catch let error as NSError where error.domain == NSCocoaErrorDomain &&
                error.code == NSFileReadNoSuchFileError {
                journal = []
            }
            journalWritable = true
        } catch {
            journalError = "Could not load the local shot journal. Existing data will not be overwritten."
        }
    }

    func editSimulation(_ id: UUID, entry: JournalEntry) throws {
        guard journalWritable else { throw CocoaError(.fileWriteUnknown) }
        try DemoShot.edit(&journal, id: id, entry: entry, url: journalURL())
    }

    func saveShot(_ shot: DemoShot) -> Bool {
        loadJournal()
        guard journalWritable else { return false }
        do {
            let updated = [shot] + journal
            let data = try JSONEncoder().encode(updated)
            try data.write(to: journalURL(), options: .atomic)
            journal = updated
            journalError = nil
            return true
        } catch {
            journalError = "Could not save this shot to local storage."
            return false
        }
    }
}
