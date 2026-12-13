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
    @Environment(\.accessibilityReduceMotion) private var reduce
    @Environment(\.dynamicTypeSize) private var type
    @State private var echo = false
    private var done: Bool { session.phase == .complete }
    private var playing: Bool { session.phase == .playing }
    private var start: Bool { session.phase == .home }
    private var label: String { start ? "Start session" : playing ? "Pause session" : "Resume session" }

    var body: some View {
        GeometryReader { frame in
            let size = frame.size
            let wide = CoveLayout.split(width:size.width,height:size.height)
            if wide {
                HStack(spacing:0) {
                    GeometryReader { scene in
                        ZStack {
                            landscape
                            transport(scene.size.width, scene.size.height)
                            sessionLabel.position(x:scene.size.width/2,y:scene.size.height*0.75)
                        }
                    }
                    .frame(width:size.width*0.48)
                    ScrollView {
                        VStack(spacing:size.height < 440 ? 8 : 25) {
                            header.padding(.horizontal,14)
                            Spacer(minLength:0)
                            instruction
                            if start { quickStart }
                            Spacer(minLength:0)
                            controls
                        }
                        .frame(maxWidth:510,minHeight:max(0,size.height-32))
                        .padding(.vertical,16)
                        .frame(maxWidth:.infinity)
                    }
                }
            } else {
                let roomy = type.isAccessibilitySize || size.width < 320
                let height = max(size.height,roomy ? 820 : 596)
                ScrollView {
                    ZStack {
                        landscape
                        VStack(spacing:0) {
                            header.padding(.horizontal, max(12,min(28,size.width*0.05)))
                                .padding(.top, min(30,height*0.026))
                            Spacer()
                        }.frame(maxWidth:640)
                        instruction.position(x:size.width/2,y:height*0.222)
                        transport(size.width,height)
                        if !done {
                            VStack(spacing:0) {
                                sessionLabel
                                if start { quickStart }
                            }.position(x:size.width/2,y:height*(start ? 0.693 : 0.66))
                        }
                        VStack {
                            Spacer()
                            controls.frame(maxWidth:510)
                        }.padding(.bottom,min(45,height*0.026))
                    }.frame(width:size.width,height:height)
                }
                .scrollBounceBehavior(.basedOnSize)
            }
        }
        .background(Color.navy.ignoresSafeArea())
        .buttonStyle(.plain)
        .foregroundStyle(Color.cream)
        .sheet(item:$session.sheet,onDismiss:{ session.cancelPreview() }) { choice in
            Panel(choice:choice,session:session)
                .presentationDragIndicator(.visible)
                .presentationDetents(choice == .access || choice == .settings || choice == .about || choice == .support || type.isAccessibilitySize ? [.large] : [.height(420),.large])
        }
        .onChange(of:session.step) { _,_ in
            if UIAccessibility.isVoiceOverRunning && !session.voice && session.active {
                UIAccessibility.post(notification:.announcement, argument:session.instruction.1)
            }
        }
    }

    private var landscape: some View {
        Image("Lake").resizable().accessibilityHidden(true)
            .overlay(LinearGradient(stops:[.init(color:.clear,location:0.57),.init(color:.navy.opacity(0.52),location:0.69),.init(color:.clear,location:1)],startPoint:.top,endPoint:.bottom))
            .allowsHitTesting(false)
    }

    private var instruction: some View {
        VStack(spacing:10) {
            Text(session.instruction.0)
                .font(.system(size:start ? 51 : 44,weight:.regular,design:.serif))
                .tracking(-1.25).lineLimit(1).minimumScaleFactor(0.45)
            Text(session.instruction.1).font(.body).lineLimit(4).minimumScaleFactor(0.82)
                .lineSpacing(2).frame(maxWidth:390)
        }.padding(.horizontal,16).frame(maxWidth:520)
            .multilineTextAlignment(.center).shadow(color:.navy.opacity(0.4),radius:9)
            .accessibilityElement(children:.combine)
    }

    private func transport(_ width:CGFloat, _ height:CGFloat) -> some View {
        let d = max(62,min(width*0.31,height*0.164,160))
        let offset = min(width*0.31,205)
        return ZStack {
            if session.active {
                side("arrow.counterclockwise","Repeat") { session.play(session.step) }
                    .offset(x:-offset)
                side("forward.end",session.step == 2 ? "Finish" : "Next") { session.play(session.step+1) }
                    .offset(x:offset)
            }
            sun(d)
        }.position(x:width/2,y:height*0.466)
    }

    @ViewBuilder private var sessionLabel: some View {
        if start {
            Button("Start session") { session.start() }.font(.title3.weight(.semibold))
                .frame(minHeight:44).shadow(color:.navy,radius:5).accessibilityHidden(true)
        } else if session.active {
            Text("Step \(session.step+1) of 3   ·   \(session.remaining)")
                .font(.headline).monospacedDigit().lineLimit(1).minimumScaleFactor(0.7)
                .shadow(color:.navy,radius:5)
        }
    }

    private var quickStart: some View {
        Button { session.present(.access) } label: {
            Group {
                if UIDevice.current.userInterfaceIdiom == .phone {
                    Label(session.watchReady ? "Watch ready · Quick start" : "Watch & quick start",systemImage:"applewatch")
                } else {
                    Label("Quick start",systemImage:"bolt")
                }
            }
                .font(.subheadline.weight(.medium)).foregroundStyle(Color.cream)
                .frame(minHeight:44).padding(.horizontal,12).contentShape(Capsule())
        }.shadow(color:.navy,radius:4)
    }

    @ViewBuilder private var controls: some View {
        if start { dock }
        else if done { finish }
        else { playback }
    }

    private var header: some View {
        ViewThatFits(in:.horizontal) {
            navigation(compact:false)
            navigation(compact:true)
        }
    }

    private func navigation(compact:Bool) -> some View {
        HStack(spacing:8) {
            HStack(spacing:7) {
                Image(systemName:"sun.horizon").font(.system(size:26,weight:.regular)).foregroundStyle(Color.glow)
                if !compact || !type.isAccessibilitySize {
                    Text("Cove").font(.system(size:compact ? 26 : 31,weight:.medium,design:.serif)).tracking(-1)
                        .lineLimit(1).minimumScaleFactor(0.65)
                }
            }.accessibilityElement(children:.combine).accessibilityLabel("Cove")
            Spacer(minLength:4)
            Button { session.present(.about) } label: {
                if compact {
                    Image(systemName:"questionmark.circle").font(.title3).frame(width:44,height:44)
                } else {
                    Text("How it works").font(.subheadline.weight(.medium)).fixedSize().frame(minHeight:44)
                }
            }.accessibilityLabel("How it works")
            Button { session.present(.support) } label: {
                Text("Support").font(.subheadline.weight(.medium)).lineLimit(1).minimumScaleFactor(0.65)
                    .frame(minWidth:44,minHeight:44)
            }.accessibilityLabel("Support and crisis resources")
            Button { session.present(.settings) } label: {
                Image(systemName:"slider.horizontal.3").font(.system(size:17)).frame(width:44,height:44)
                    .background(.white.opacity(0.07),in:Circle())
                    .overlay(Circle().stroke(.white.opacity(0.28)))
            }.accessibilityLabel("Settings")
        }
    }

    private func sun(_ size: CGFloat) -> some View {
        Button { session.toggle() } label: {
            ZStack {
                if !reduce && session.options.ripples && playing {
                    Circle().stroke(Color.cream.opacity(echo ? 0 : 0.8),lineWidth:1.5)
                        .scaleEffect(echo ? 1.64 : 1.03)
                        .offset(x:echo ? CGFloat(session.direction)*13 : 0)
                        .onChange(of:session.pulse) { _,_ in
                            echo = false
                            withAnimation(.easeOut(duration:2.1)) { echo = true }
                        }
                }
                Circle().stroke(.white.opacity(0.25),lineWidth:1).scaleEffect(1.55)
                Circle().stroke(.white.opacity(0.49),lineWidth:1).scaleEffect(1.25)
                if session.active {
                    Circle().trim(from:0,to:session.fraction)
                        .stroke(Color.white,style:StrokeStyle(lineWidth:3,lineCap:.round))
                        .rotationEffect(.degrees(-90)).scaleEffect(1.085)
                }
                Circle().fill(LinearGradient(colors:[Color.cream,Color(red:1,green:0.91,blue:0.73),Color.glow],startPoint:.topLeading,endPoint:.bottomTrailing))
                    .overlay(Circle().stroke(Color.cream,lineWidth:1))
                    .shadow(color:.glow.opacity(0.89),radius:28).shadow(color:.glow.opacity(0.4),radius:52)
                Image(systemName:done ? "checkmark" : playing ? "pause.fill" : "play.fill")
                    .font(.system(size:size*0.287,weight:.medium)).foregroundStyle(Color(red:0.235,green:0.2,blue:0.255))
                    .offset(x:playing || done ? 0 : 3)
            }.frame(width:size,height:size).contentShape(Circle())
        }.accessibilityLabel(label).accessibilityIdentifier("sessionButton")
            .disabled(done).accessibilityHidden(done)
    }

    private func side(_ symbol:String,_ text:String,action:@escaping () -> Void) -> some View {
        Button(action:action) {
            VStack(spacing:7) {
                Image(systemName:symbol).font(.system(size:17,weight:.medium)).frame(width:49,height:49)
                    .background(Color.navy.opacity(0.63),in:Circle()).overlay(Circle().stroke(.white.opacity(0.45)))
                Text(text).font(.footnote.weight(.semibold)).shadow(color:.black,radius:3)
            }
        }.accessibilityLabel(text)
    }

    @ViewBuilder private var dock: some View {
        if type.isAccessibilitySize {
            VStack(spacing:4) {
                option(session.options.duration == 180 ? "3 min" : "\(session.options.duration) sec",.duration)
                option(session.options.mode.rawValue,.sound)
                Button(session.voice ? "Voice on" : "Voice off") { session.toggleGuide() }
                    .frame(minHeight:44).disabled(session.options.mode.muted)
            }
        } else { standardDock }
    }
    private var standardDock: some View {
        VStack(spacing:16) {
            HStack(spacing:0) {
                option(session.options.duration == 180 ? "3 min" : "\(session.options.duration) sec",.duration)
                bar
                option(session.options.mode.rawValue,.sound)
                bar
                Button { session.toggleGuide() } label: {
                    HStack(spacing:7) {
                        Text("Voice").lineLimit(1).minimumScaleFactor(0.72)
                        Capsule().fill(session.voice ? Color.glow : Color.white.opacity(0.31))
                            .frame(width:35,height:21)
                            .overlay(Circle().fill(session.voice ? Color.navy : .white).frame(width:15,height:15)
                                .offset(x:session.voice ? 7 : -7))
                    }.frame(maxWidth:.infinity,minHeight:46).contentShape(Rectangle())
                }
                .accessibilityLabel("Voice guide").accessibilityValue(session.voice ? "On" : "Off")
                .disabled(session.options.mode.muted).opacity(session.options.mode.muted ? 0.45 : 1)
            }.font(.subheadline.weight(.medium)).lineLimit(1).minimumScaleFactor(0.7)
                .padding(.horizontal,7).padding(.vertical,5)
                .background(Color.navy.opacity(0.72),in:Capsule())
                .overlay(Capsule().stroke(Color.mist.opacity(0.36))).padding(.horizontal,19)
            Label(session.options.mode == .taps ? "Taps and text · No audio." : session.silent ? "Silent mode · No audio." : session.voice ? "Voice on. Keep your headphones connected." : "Try headphones at low volume.",
                  systemImage:session.silent ? "speaker.slash" : "headphones")
                .font(.footnote).foregroundStyle(Color.mist).multilineTextAlignment(.center)
        }
    }
    private var bar: some View { Rectangle().fill(.white.opacity(0.23)).frame(width:1,height:20) }
    private func option(_ text:String,_ choice:Sheet) -> some View {
        Button { session.present(choice) } label: {
            HStack(spacing:6) {
                Text(text)
                Image(systemName:"chevron.down").font(.system(size:10,weight:.semibold))
            }.frame(maxWidth:.infinity,minHeight:46).contentShape(Rectangle())
        }.accessibilityLabel(choice == .duration ? "Duration" : "Sound mode").accessibilityValue(text)
    }
    private var playback: some View {
        VStack(spacing:17) {
            HStack(spacing:12) {
                Button { session.home() } label: {
                    Label("End session",systemImage:"stop.fill").foregroundStyle(Color.navy)
                        .padding(.horizontal,20).frame(minHeight:52).background(Color.cream,in:Capsule())
                }
                if !session.silent { pill("Use silence") { session.silence() } }
            }.font(.subheadline.weight(.semibold))
            Text(session.watchReady ? "Watch in reach" : (session.silent || !playing) ? "Skip any cue or stop at any time." : "Audio continues with your screen locked.").font(.footnote).foregroundStyle(Color.mist)
        }
    }
    private var finish: some View {
        VStack(spacing:14) {
            if session.feedback == nil {
                HStack(spacing:7) {
                    ForEach(["Helpful","No change","Uncomfortable"],id:\.self) { response in
                        pill(response) { session.feedback = response }
                    }
                }.font(.footnote.weight(.medium))
            }
            Button("Back to start"){session.home()}.frame(minHeight:44).font(.subheadline.weight(.medium)).underline()
        }.padding(.horizontal,10)
    }
    private func pill(_ text:String,action:@escaping () -> Void) -> some View {
        Button(action:action) {
            Text(text).lineLimit(1).minimumScaleFactor(0.75).padding(.horizontal,14).frame(minHeight:50)
                .background(Color.navy.opacity(0.75),in:Capsule()).overlay(Capsule().stroke(.white.opacity(0.36)))
        }
    }
}
