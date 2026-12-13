import AppIntents
import SwiftUI
import UIKit
import WidgetKit

@main
struct CoveWidgets: WidgetBundle {
    var body: some Widget {
        StartWidget()
        if #available(iOS 18.0, *) {
            PlayControl()
            StopControl()
            StartControl()
        }
    }
}

private struct StartEntry: TimelineEntry {
    let date = Date()
}

private struct StartProvider: TimelineProvider {
    func placeholder(in context: Context) -> StartEntry { StartEntry() }

    func getSnapshot(in context: Context, completion: @escaping (StartEntry) -> Void) {
        completion(StartEntry())
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<StartEntry>) -> Void) {
        completion(Timeline(entries: [StartEntry()], policy: .never))
    }
}

private struct StartWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "org.blindspot.cove.start", provider: StartProvider()) { _ in
            StartButton()
        }
        .configurationDisplayName("Start Cove")
        .description("Open Cove and start your saved session.")
        .supportedFamilies([.systemSmall])
        .contentMarginsDisabled()
    }
}

private struct StartButton: View {
    @Environment(\.widgetRenderingMode) private var renderingMode
    private let cream = Color(red: 1, green: 0.973, blue: 0.916)
    private let glow = Color(red: 1, green: 0.835, blue: 0.64)

    // WidgetKit archives the source pixels, even for a resizable SwiftUI image.
    // Keep the horizon under the sun and send only a small square to the launcher.
    private static let lake: UIImage? = {
        guard let image = UIImage(named: "Lake")?.cgImage else { return nil }
        let side = min(image.width, image.height)
        let y = Int(Double(image.height - side) * 0.59)
        guard let crop = image.cropping(to: CGRect(x: 0, y: y, width: side, height: side)) else { return nil }
        return UIImage(cgImage: crop).preparingThumbnail(of: CGSize(width: 512, height: 512))
    }()

    var body: some View {
        Button(intent: BeginCove()) {
            VStack(spacing: 16) {
                ZStack {
                    if renderingMode == .fullColor {
                        Circle()
                            .fill(LinearGradient(colors: [cream, glow], startPoint: .top, endPoint: .bottom))
                            .shadow(color: glow.opacity(0.7), radius: 12)
                        Image(systemName: "play.fill")
                            .font(.system(size: 24, weight: .medium))
                            .foregroundStyle(Color(red: 0.235, green: 0.2, blue: 0.255))
                            .offset(x: 2)
                    } else {
                        Image(systemName: "play.circle.fill").resizable().scaledToFit()
                    }
                    Circle().stroke(.white.opacity(0.55)).scaleEffect(1.18)
                    Circle().stroke(.white.opacity(0.28)).scaleEffect(1.36)
                }
                .aspectRatio(1, contentMode: .fit)
                .accessibilityHidden(true)
                Text("Start")
                    .font(.system(.title2, design: .serif, weight: .semibold))
                    .lineLimit(1).minimumScaleFactor(0.7)
                    .foregroundStyle(renderingMode == .fullColor ? cream : .primary)
            }
            .padding(.top, 24).padding(.bottom, 16).padding(.horizontal, 14)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Start Cove")
        .containerBackground(for: .widget) {
            if renderingMode == .fullColor {
                ZStack {
                    Color(red: 0.065, green: 0.142, blue: 0.264)
                    if let lake = Self.lake { Image(uiImage: lake).resizable().scaledToFill() }
                    LinearGradient(colors: [.clear, .clear, .black.opacity(0.62)],
                                   startPoint: .top, endPoint: .bottom)
                }
            }
        }
    }
}

@available(iOS 18.0, *)
private struct PlayControl: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: "org.blindspot.cove.play.control") {
            ControlWidgetButton(action: PlayCoveAudio()) {
                Label("Play Cove", systemImage: "play.fill")
            }
        }
        .displayName("Play Cove")
        .description("Play or resume audio without unlocking. Sound can play through the speaker.")
    }
}

@available(iOS 18.0, *)
private struct StopControl: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: "org.blindspot.cove.stop.control") {
            ControlWidgetButton(action: StopCoveAudio()) {
                Label("Stop Cove", systemImage: "stop.fill")
            }
        }
        .displayName("Stop Cove")
        .description("End the current phone session without unlocking. This won’t start a new one.")
    }
}

@available(iOS 18.0, *)
private struct StartControl: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: "org.blindspot.cove.start.control") {
            ControlWidgetButton(action: OpenCoveSession()) {
                Label("Start Cove", systemImage: "sun.horizon.fill")
            }
        }
        .displayName("Open and Start Cove")
        .description("Open Cove and start your saved session.")
    }
}

#Preview(as: .systemSmall) {
    StartWidget()
} timeline: {
    StartEntry()
}
