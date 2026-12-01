import WidgetKit
import SwiftUI
import UIKit

/// Shared folder the app writes the widget pictures into (App Group).
private let appGroup = "group.io.github.dzingariello.servo"

struct PaintEntry: TimelineEntry {
    let date: Date
}

/// The app redraws the pictures and asks WidgetKit to reload, so one entry is enough.
struct PaintProvider: TimelineProvider {
    func placeholder(in context: Context) -> PaintEntry { PaintEntry(date: Date()) }
    func getSnapshot(in context: Context, completion: @escaping (PaintEntry) -> Void) {
        completion(PaintEntry(date: Date()))
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<PaintEntry>) -> Void) {
        completion(Timeline(entries: [PaintEntry(date: Date())], policy: .never))
    }
}

struct PaintWidgetView: View {
    @Environment(\.widgetFamily) private var family
    @Environment(\.colorScheme) private var scheme
    let entry: PaintEntry

    private var dark: Bool { scheme == .dark }
    private var background: Color {
        dark ? Color(red: 0.071, green: 0.071, blue: 0.078) : Color(red: 0.945, green: 0.933, blue: 0.906)
    }
    private var picture: UIImage? {
        let size = family == .systemSmall ? "small" : "medium"
        let name = "widget-\(size)\(dark ? "Dark" : "").png"
        guard let dir = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: appGroup) else { return nil }
        return UIImage(contentsOfFile: dir.appendingPathComponent(name).path)
    }

    var body: some View {
        Group {
            if let img = picture {
                Image(uiImage: img)
                    .resizable()
                    .interpolation(.none)
                    .aspectRatio(contentMode: .fit)
            } else {
                VStack(spacing: 6) {
                    Text("PAINTED").font(.system(size: 13, weight: .bold, design: .monospaced))
                    Text("Open the app once to draw your progress here.")
                        .font(.caption2)
                        .multilineTextAlignment(.center)
                        .foregroundStyle(.secondary)
                }
                .padding()
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .fullBleed()
        .widgetBackground(background)
    }
}

@available(iOS 17.0, *)
private struct FullBleed: ViewModifier {
    @Environment(\.widgetContentMargins) private var margins
    func body(content: Content) -> some View {
        content.padding(EdgeInsets(top: -margins.top, leading: -margins.leading,
                                   bottom: -margins.bottom, trailing: -margins.trailing))
    }
}

extension View {
    /// The picture already has its own padding, so skip the system margins on iOS 17+.
    @ViewBuilder func fullBleed() -> some View {
        if #available(iOS 17.0, *) { modifier(FullBleed()) } else { self }
    }

    @ViewBuilder func widgetBackground(_ color: Color) -> some View {
        if #available(iOS 17.0, *) { containerBackground(color, for: .widget) } else { background(color) }
    }
}

@main
struct CollectionWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "CollectionWidget", provider: PaintProvider()) { entry in
            PaintWidgetView(entry: entry)
        }
        .configurationDisplayName("Painting progress")
        .description("Your painting progress, streak and painting log.")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}
