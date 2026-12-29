import SwiftUI

struct ShotInsights: View {
    let shots: [RecordedShot]
    let target: Recipe
    @State private var first: UUID?
    @State private var second: UUID?
    @State private var show = false

    private func pick(_ title: String, _ choice: Binding<UUID?>, excluding other: UUID?) -> some View {
        Picker(title, selection: choice) {
            Text("Choose shot").tag(nil as UUID?)
            ForEach(shots.filter { $0.id != other }) { shot in
                Text([shot.journalEntry.title, shot.capturedAt.formatted(date: .abbreviated, time: .standard),
                      "\(shot.settledYield.formatted()) g"].filter { !$0.isEmpty }.joined(separator: " · "))
                    .tag(Optional(shot.id))
            }
        }.pickerStyle(.menu)
    }

    private func row(_ title: String, _ a: String, _ b: String) -> some View {
        HStack(alignment: .firstTextBaseline) {
            Text(title).foregroundStyle(.secondary).frame(maxWidth: .infinity, alignment: .leading)
            Text(a).frame(maxWidth: .infinity, alignment: .trailing)
            Text(b).frame(maxWidth: .infinity, alignment: .trailing)
        }.font(.subheadline).monospacedDigit()
    }

    private func value(_ number: Double?) -> String {
        number?.formatted(.number.precision(.fractionLength(2))) ?? "—"
    }

    private func table(_ a: RecordedShot, _ b: RecordedShot) -> some View {
        let x = ExtractionStatistics(shot: a)
        let y = ExtractionStatistics(shot: b)
        return VStack(spacing: 9) {
            row("Shot", "A", "B")
            Divider()
            row("Yield (g)", value(a.settledYield), value(b.settledYield))
            row("Time (s)", value(a.duration), value(b.duration))
            row("Timing", target.timeAssessment(a.duration), target.timeAssessment(b.duration))
            row("Scale ratio", a.measuredRatio.map { "1:" + value($0) } ?? "—", b.measuredRatio.map { "1:" + value($0) } ?? "—")
            row("Avg. g/s", value(x.averageFlow), value(y.averageFlow))
            row("Peak g/s", value(x.peakFlow), value(y.peakFlow))
            row("First 0.5 g (s)", value(x.firstIncrease), value(y.firstIncrease))
            Divider()
            Text("B minus A   \(value(b.duration - a.duration)) s  ·  \(value(b.settledYield - a.settledYield)) g")
                .font(.caption).bold()
        }
    }

    var body: some View {
        let stats = JournalStatistics(shots, target: target)
        VStack(alignment: .leading, spacing: 10) {
            Text("Espresso statistics").font(.headline)
            if stats.count > 0 {
                Text("\(stats.count) marked Espresso · Average \(value(stats.meanYield)) g in \(value(stats.meanTime)) s")
                Text("\(stats.inWindow) of \(stats.count) inside the current window")
            } else {
                Text("Mark shots as Espresso to include them in these averages.")
            }
            Text("Compared with the current target · \(target.name) · \(Int(target.minimum))–\(Int(target.maximum)) s")
                .font(.caption).foregroundStyle(.secondary)
            if shots.count > 1 {
                DisclosureGroup("Compare shots", isExpanded: $show) {
                    VStack(alignment: .leading, spacing: 10) {
                        HStack { Text("A"); pick("Shot A", $first, excluding: second) }
                        HStack { Text("B"); pick("Shot B", $second, excluding: first) }
                        if let a = shots.first(where: { $0.id == first }),
                           let b = shots.first(where: { $0.id == second }) { table(a,b) }
                        Button("Use latest two") { first = shots[0].id; second = shots[1].id }
                    }.padding(.top, 8)
                }
                .onAppear {
                    if first == nil && second == nil { first = shots[0].id; second = shots[1].id }
                }
            }
        }.font(.subheadline).padding().background(Color.secondary.opacity(0.08), in: RoundedRectangle(cornerRadius: 16))
    }
}
