import Foundation
import Network

extension NWError {
    var diagnosticCode: String {
        switch self {
        case .posix(let e): return "POSIX \(e.rawValue)"
        case .dns(let e): return "DNS \(e)"
        case .tls(let e): return "TLS \(e)"
        default: return "Network error"
        }
    }

    var retryable: Bool {
        if case .posix = self { return true }
        return false
    }
}

extension SecureLinkSession {
    func event(_ message: String) {
        let now = Date()
        let item = LinkEvent(id: UUID(), date: now, session: sessionID, message: message,
            readings: accepted, activity: reading?.activity,
            secondsSinceReading: reading.map { max(0, now.timeIntervalSince($0.receivedAt)) })
        do { try diagnostics().append(item) }
        catch { historyWarning = "Connection history could not be saved." }
    }

    func start(address: String, token: String, fingerprint: String) {
        guard !active, !replayMode, !maintenanceBusy else { return }
        policy = RetryPolicy()
        historyWarning = nil
        connect(address: address, token: token, fingerprint: fingerprint)
    }

    func retryOrStop(_ message: String, transient: Bool) {
        retryTask?.cancel()
        retryTask = nil
        guard let delay = policy.next(transient: transient), credentials != nil else {
            credentials = nil
            policy = RetryPolicy()
            active = false
            status = message
            return
        }
        active = true
        status = "Retry \(policy.attempt) of 3 in \(delay) s"
        event(status)
        let id = sessionID
        retryTask = Task { [weak self] in
            do { try await Task.sleep(nanoseconds: UInt64(delay) * 1_000_000_000) }
            catch { return }
            guard let self, !Task.isCancelled, self.active, self.sessionID == id,
                  !self.replayMode, let c = self.credentials else { return }
            self.retryTask = nil
            self.active = false
            self.credentials = nil
            self.connect(address: c.address, token: c.token, fingerprint: c.fingerprint)
        }
    }
}
