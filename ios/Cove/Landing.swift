import SwiftUI

/// One position for the primary control, including after a widget start or an interruption.
struct Landing: View {
    @ObservedObject var session: Session
    let size: CGSize
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @ScaledMetric(relativeTo: .title) private var startSize: CGFloat = 32
    @State private var echo = false

    var body: some View {
        let wide = CoveLayout.split(width: size.width, height: size.height)
        let diameter = max(48, min(size.width * 0.56, size.height * 0.43,
                                    max(132, min(224, size.width * 0.46))))
        ZStack(alignment: .top) {
            HStack(spacing: 6) {
                Image(systemName: "sun.horizon")
                    .font(.system(size: 23)).foregroundStyle(Color.glow)
                    .accessibilityHidden(true)
                if size.width >= 184 {
                    Text("Cove")
                        .font(.system(size: 27, weight: .medium, design: .serif))
                        .tracking(-0.8)
                }
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel("Cove")
            .frame(maxWidth: .infinity, minHeight: 48, alignment: .leading)
            .overlay(alignment: .trailing) {
                Button { session.present(.menu) } label: {
                    Image(systemName: "line.3.horizontal")
                        .font(.system(size: 20, weight: .medium))
                        .foregroundStyle(Color.mist)
                        .frame(width: 48, height: 48)
                        .contentShape(Rectangle())
                }
                .accessibilityLabel("Menu")
                .accessibilityIdentifier("homeMenu")
            }
            .padding(.leading, min(36, size.width * 0.06))
            .padding(.trailing, min(24, size.width * 0.035))
            .padding(.top, min(wide ? 12 : 24, size.height * 0.025))

            primary(diameter)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .padding(.top, max(0, 108 + diameter - size.height))
        }
        .frame(width: size.width, height: size.height)
        .background {
            Image("Lake").resizable()
                .overlay(LinearGradient(stops: [
                    .init(color: .navy.opacity(0.25), location: 0),
                    .init(color: .clear, location: 0.5),
                    .init(color: .navy.opacity(0.42), location: 0.83),
                    .init(color: .navy.opacity(0.1), location: 1),
                ], startPoint: .top, endPoint: .bottom))
                .ignoresSafeArea()
                .allowsHitTesting(false)
                .accessibilityHidden(true)
        }
        .buttonStyle(.plain)
        .foregroundStyle(Color.cream)
    }

    private func primary(_ diameter: CGFloat) -> some View {
        let action = session.primaryAction
        return Button(action: session.landingAction(for: action)) {
            ZStack {
                if !reduceMotion && session.options.ripples && session.phase == .playing && !session.silent {
                    Circle().stroke(Color.cream.opacity(echo ? 0 : 0.45), lineWidth: 1)
                        .scaleEffect(echo ? 1.32 : 1)
                        .onChange(of: session.pulse) { _, _ in
                            echo = false
                            withAnimation(.easeOut(duration: 2.1)) { echo = true }
                        }
                }
                Circle()
                    .fill(LinearGradient(colors: [.cream, .glow], startPoint: .topLeading, endPoint: .bottomTrailing))
                    .overlay(Circle().stroke(Color.cream, lineWidth: 1))
                    .shadow(color: .glow.opacity(0.55), radius: diameter * 0.19)
                if session.active {
                    Circle().trim(from: 0, to: session.fraction)
                        .stroke(Color.navy.opacity(0.7), style: StrokeStyle(lineWidth: 3, lineCap: .round))
                        .rotationEffect(.degrees(-90)).padding(7)
                }
                switch action {
                case .start:
                    Text("Start")
                        .font(.system(size: min(startSize, diameter * 0.285), weight: .semibold))
                        .lineLimit(1).minimumScaleFactor(0.67)
                case .stop:
                    Image(systemName: "stop.fill").font(.system(size: diameter * 0.225))
                case .resume:
                    Image(systemName: "play.fill").font(.system(size: diameter * 0.225))
                case .review:
                    Image(systemName: "speaker.badge.exclamationmark.fill").font(.system(size: diameter * 0.21))
                }
            }
            .foregroundStyle(Color.navy)
            .frame(width: diameter, height: diameter)
            .contentShape(Circle())
        }
        .accessibilityLabel(action.rawValue)
        .accessibilityValue(session.primaryValue)
        .accessibilityIdentifier("sessionButton")
    }
}
