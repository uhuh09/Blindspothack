import SwiftUI

@main
struct CoveWatch: App {
    @StateObject private var wrist = WristSession()
    @Environment(\.scenePhase) private var phase
    var body: some Scene {
        WindowGroup {
            WatchCheckInHost(wrist: wrist)
                .onChange(of:phase,initial:true) { _,phase in wrist.focus(phase) }
                #if DEBUG && targetEnvironment(simulator)
                .task {
                    if ProcessInfo.processInfo.arguments.contains("-CoveWatchStart") {
                        let filming = ProcessInfo.processInfo.arguments.contains("-CoveRecord")
                        try? await Task.sleep(for:.seconds(filming ? 8 : 3))
                        wrist.command(.start)
                    }
                }
                #endif
        }
    }
}

struct WristFace: View {
    @ObservedObject var wrist: WristSession
    let openCheckIn: (() -> Void)?
    let openPulse: (() -> Void)?
    let peach = Color(red:1,green:0.82,blue:0.60)
    let ink = Color(red:0.04,green:0.09,blue:0.19)
    var body: some View {
        GeometryReader { geo in
            let w = geo.size.width
            let h = geo.size.height
            ZStack {
                LinearGradient(colors:[ink,Color(red:0.15,green:0.26,blue:0.41),ink],startPoint:.top,endPoint:.bottom)
                if let openCheckIn {
                    Button(action: openCheckIn) {
                        Label("Check in", systemImage: "sun.horizon")
                            .font(.system(size: 14, weight: .medium))
                            .foregroundStyle(peach).lineLimit(1).minimumScaleFactor(0.82)
                            .frame(width: w * 0.54, height: 30)
                            .background(.white.opacity(0.10), in: Capsule())
                            .frame(height: 44).contentShape(Rectangle())
                    }
                    .accessibilityHint("Answer a private question on this watch")
                    .position(x: w * 0.33, y: h * 0.14)
                } else {
                    HStack(spacing:4) {
                        Image(systemName:"sun.horizon").foregroundStyle(peach)
                        #if DEBUG && targetEnvironment(simulator)
                        Text(wrist.demoTaps ? "Demo" : "Cove").font(.system(size:18,design:.serif))
                        #else
                        Text("Cove").font(.system(size:18,design:.serif))
                        #endif
                    }.frame(width:w*0.54).position(x:w*0.31,y:h*0.12)
                }
                if wrist.inSession {
                    VStack(spacing:2) {
                        Text(wrist.alert.isEmpty ? wrist.hint : wrist.alert)
                            .font(.system(size:18,weight:.medium,design:.serif))
                        Text(status).font(.system(size:13,weight:.medium)).monospacedDigit().foregroundStyle(peach)
                    }.lineLimit(1).minimumScaleFactor(0.68).frame(width:w-12).position(x:w/2,y:h*0.31)
                    HStack(spacing:2) {
                        control("arrow.counterclockwise","Repeat",.repeatStep)
                        Button(action: wrist.control(wrist.running ? .pause : .resume)) {
                            ZStack {
                                Circle().stroke(.white.opacity(0.28),lineWidth:3)
                                Circle().trim(from:0,to:wrist.elapsed/wrist.state.plan.length)
                                    .stroke(peach,style:StrokeStyle(lineWidth:3,lineCap:.round)).rotationEffect(.degrees(-90))
                                Circle().fill(peach.gradient).padding(5)
                                Image(systemName:wrist.running ? "pause.fill":"play.fill").foregroundStyle(ink)
                            }.frame(width:w*0.33,height:w*0.33)
                        }.accessibilityLabel(wrist.running ? "Pause" : "Resume").disabled(wrist.busy)
                        control("forward.end.fill","Next",.next)
                    }.position(x:w/2,y:h*0.57)
                    Button(action: wrist.control(.stop)) {
                        Label("End",systemImage:"stop.fill").font(.system(size:15,weight:.semibold))
                            .frame(width:w*0.58,height:44).background(.white.opacity(0.13),in:Capsule())
                    }.position(x:w/2,y:h*0.84)
                } else {
                    Text(topLine).lineLimit(1).minimumScaleFactor(0.66).frame(width:w-18)
                        .font(.system(size:20,design:.serif)).position(x:w/2,y:h*0.32)
                    let choice = wrist.idleChoice
                    Button { wrist.start(choice) } label: {
                        Label(wrist.idleTitle,
                              systemImage:choice == .paired ? "play.fill" : "applewatch")
                            .font(.system(size:16,weight:.semibold)).foregroundStyle(ink)
                            .frame(width:w*0.87,height:max(44,h*0.23)).background(peach.gradient,in:Capsule())
                    }.position(x:w/2,y:h*0.55).disabled(wrist.busy)
                    if let revision = wrist.retryRevision {
                        Button { wrist.retryEnd(revision) } label: {
                            Label("Retry End", systemImage:"stop.fill").font(.system(size:15,weight:.semibold))
                                .frame(width:w*0.79,height:44).background(.white.opacity(0.13),in:Capsule())
                        }.position(x:w/2,y:h*0.84)
                    } else if choice == .paired {
                        Button { wrist.solo() } label: {
                            Text("Wrist only · 30s").font(.system(size:14,weight:.medium)).frame(width:w*0.79,height:44)
                                .background(.white.opacity(0.10),in:Capsule())
                        }.position(x:w/2,y:h*0.80).disabled(wrist.busy)
                    } else if let openPulse {
                        Button(action: openPulse) {
                            Label("Pulse check", systemImage: "waveform.path.ecg")
                                .font(.system(size:14,weight:.medium))
                                .frame(width:w*0.79,height:44)
                                .background(.white.opacity(0.10),in:Capsule())
                        }.position(x:w/2,y:h*0.80)
                    } else {
                        Text("30s · Taps only").font(.footnote).foregroundStyle(peach).position(x:w/2,y:h*0.78)
                    }
                }
            }.buttonStyle(.plain)
        }.ignoresSafeArea()
    }
    private var status: String {
        let mode = wrist.local ? "Wrist" : wrist.online ? "iPhone" : "Offline"
        let s = Int(ceil(wrist.state.plan.length-wrist.elapsed))
        return mode + " · " + String(format:"%d:%02d",s/60,s%60)
    }
    private var topLine: String {
        if !wrist.alert.isEmpty { return wrist.alert }
        if wrist.state.state == .finished { return "Take your time." }
        return wrist.online ? "Chimes + taps" : "Phone offline"
    }
    private func control(_ icon:String,_ title:String,_ action:Request) -> some View {
        Button(action: wrist.control(action)) {
            Image(systemName:icon).font(.system(size:17)).frame(width:44,height:44).contentShape(Circle())
        }.accessibilityLabel(title).disabled(wrist.busy)
    }
}
