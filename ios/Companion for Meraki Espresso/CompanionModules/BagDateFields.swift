import SwiftUI

struct BagDateFields: View {
    @Binding var dates: BagDates

    var body: some View {
        bagDate("Roasted on", $dates.roastedOn)
        bagDate("Bag opened", $dates.openedOn)
        if !dates.valid {
            Text("Bag opened must be on or after the roast date.").foregroundStyle(.secondary)
        }
    }

    @ViewBuilder private func bagDate(_ title: String, _ value: Binding<BeanDay?>) -> some View {
        if value.wrappedValue != nil {
            DatePicker(title, selection: Binding(
                get: { value.wrappedValue?.date() ?? Date() },
                set: { value.wrappedValue = BeanDay($0) }
            ), in: ...Date(), displayedComponents: .date)
            Button("Clear " + title.lowercased()) { value.wrappedValue = nil }
        } else {
            Button("Set " + title.lowercased()) { value.wrappedValue = BeanDay(Date()) }
        }
    }
}
