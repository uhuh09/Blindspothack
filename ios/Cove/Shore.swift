import SwiftUI

extension Color {
    static let cream = Color(red: 1, green: 0.973, blue: 0.916)
    static let glow = Color(red: 1, green: 0.835, blue: 0.64)
    static let navy = Color(red: 0.065, green: 0.142, blue: 0.264)
    static let mist = Color(red: 0.8, green: 0.859, blue: 0.952)
}

enum CoveLayout {
    static func split(width: CGFloat, height: CGFloat) -> Bool {
        width >= 570 && width >= height * 0.86
    }
}

struct Shore: View {
    @ObservedObject var session: Session

    var body: some View {
        GeometryReader { frame in
            Landing(session: session, size: frame.size)
        }
        .background(Color.navy.ignoresSafeArea())
        .sheet(item: $session.sheet, onDismiss: { session.cancelPreview() }) { choice in
            Panel(root: choice, session: session)
                .presentationDragIndicator(.visible)
                .presentationDetents([.large])
        }
        .onChange(of: session.step) { _, _ in
            if UIAccessibility.isVoiceOverRunning, let prompt = session.automaticCue {
                UIAccessibility.post(notification: .announcement, argument: prompt)
            }
        }
    }
}
