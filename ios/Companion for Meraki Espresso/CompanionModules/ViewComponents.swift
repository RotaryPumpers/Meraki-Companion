import SwiftUI
import Foundation

extension ContentView {
    // MARK: Shared presentation
    func header(_ title: String, subtitle: String) -> some View {
        VStack(alignment: .leading, spacing: 5) {
            Text(title).font(.largeTitle.weight(.bold)).foregroundStyle(palette.text)
            Text(subtitle).font(.subheadline).foregroundStyle(palette.secondary)
        }.padding(.top, 4)
    }

    func panel<Content: View>(inset: CGFloat = 16, stretch: Bool = false, @ViewBuilder content: () -> Content) -> some View {
        content()
            .foregroundStyle(palette.text)
            .padding(inset)
            .frame(maxWidth: .infinity, maxHeight: stretch ? .infinity : nil, alignment: .topLeading)
            .background(palette.card, in: RoundedRectangle(cornerRadius: 21))
            .overlay { RoundedRectangle(cornerRadius: 21).strokeBorder(palette.weight.opacity(0.65), lineWidth: 1).allowsHitTesting(false) }
    }

    func metric(_ title: String, value: String, unit: String) -> some View {
        VStack(spacing: 4) {
            Text(title).font(.caption2).foregroundStyle(palette.secondary)
            HStack(alignment: .firstTextBaseline, spacing: 2) {
                Text(value).font(.headline.weight(.semibold)).monospacedDigit()
                if !unit.isEmpty { Text(unit).font(.caption2).foregroundStyle(palette.secondary) }
            }.lineLimit(1).minimumScaleFactor(0.65)
        }.frame(maxWidth: .infinity)
    }

    func recipeMetric(_ title: String, _ value: String, compact: Bool = false) -> some View {
        VStack(spacing: 4) {
            Text(title).font(.caption2).foregroundStyle(palette.secondary)
            Text(value).font(.subheadline.weight(.semibold)).monospacedDigit().foregroundStyle(palette.accent)
        }.lineLimit(1).minimumScaleFactor(0.75)
            .frame(maxWidth: .infinity).padding(.vertical, compact ? 6 : 10).padding(.horizontal, 4)
            .background(palette.soft, in: RoundedRectangle(cornerRadius: 10))
    }

    func careRow(_ title: String, value: String, icon: String) -> some View {
        HStack(spacing: 10) {
            Image(systemName: icon).foregroundStyle(palette.accent).frame(width: 25)
            Text(title).font(.subheadline)
            Spacer()
            Text(value).font(.subheadline.weight(.medium)).monospacedDigit().foregroundStyle(palette.secondary)
        }
    }

    func legend(_ color: Color, _ title: String) -> some View {
        HStack(spacing: 5) {
            RoundedRectangle(cornerRadius: 2).fill(color).frame(width: 13, height: 4)
            Text(title)
        }
    }
}

// Measure both cards at their actual column width before giving them the same height.
@available(iOS 16.0, *)
struct EqualHeightCards: Layout {
    let spacing: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        guard !subviews.isEmpty else { return .zero }
        let gaps = spacing * CGFloat(subviews.count - 1)
        let width = proposal.width ?? ((subviews.map { $0.sizeThatFits(.unspecified).width }.max() ?? 0) * CGFloat(subviews.count) + gaps)
        let columnWidth = max(0, (width - gaps) / CGFloat(subviews.count))
        let height = subviews.map {
            $0.sizeThatFits(ProposedViewSize(width: columnWidth, height: nil)).height
        }.max() ?? 0
        return CGSize(width: width, height: height)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        guard !subviews.isEmpty else { return }
        let columnWidth = max(0, (bounds.width - spacing * CGFloat(subviews.count - 1)) / CGFloat(subviews.count))
        for (index, subview) in subviews.enumerated() {
            subview.place(at: CGPoint(x: bounds.minX + CGFloat(index) * (columnWidth + spacing), y: bounds.minY),
                          anchor: .topLeading, proposal: ProposedViewSize(width: columnWidth, height: bounds.height))
        }
    }
}

