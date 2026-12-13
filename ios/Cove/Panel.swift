import SwiftUI

struct Panel: View {
    let choice: Sheet
    @ObservedObject var session: Session
    @Environment(\.dismiss) private var dismiss
    private var phone: Bool { UIDevice.current.userInterfaceIdiom == .phone }
    private var title: String {
        switch choice {
        case .access: "Quick start"
        case .settings: "Settings"
        case .about: "How it works"
        case .support: "Support"
        case .duration: "Session length"
        case .sound: "Sound mode"
        case .voice: "Voice guide"
        }
    }

    var body: some View {
        VStack(spacing:0) {
            HStack {
                Text(title).font(.system(.title,design:.serif)).tracking(-0.8)
                Spacer()
                Button { dismiss() } label: {
                    Image(systemName:"xmark").frame(width:44,height:44).background(.white.opacity(0.08),in:Circle())
                }.accessibilityLabel("Close")
            }.padding(.top,25).padding(.bottom,16)
            ScrollView {
                VStack(alignment:.leading,spacing:13) {
                    switch choice {
                    case .access: access
                    case .settings: settings
                    case .about: about
                    case .support: support
                    case .duration:
                        copy("Each exercise has three equal steps. You can repeat or skip any of them.")
                        ForEach([30,90,180],id:\.self) { seconds in
                            row(seconds==180 ? "3 minutes" : "\(seconds) seconds",selected:session.options.duration==seconds) {
                                session.options.duration = seconds; dismiss()
                            }
                        }
                    case .sound:
                        ForEach(OutputMode.allCases.filter { phone || $0 != .taps },id:\.self) { mode in
                            row(mode.rawValue,mode.detail,selected:session.options.mode == mode) {
                                session.options.mode = mode; dismiss()
                            }
                        }
                    case .voice: voice
                    }
                }.padding(.vertical,3).frame(maxWidth:.infinity,alignment:.leading)
            }.scrollIndicators(.hidden)
            if choice == .access || choice == .settings || choice == .about || choice == .voice {
                let confirm = choice == .voice && session.sound.eligible
                Button { if confirm { session.enableVoice() } else { dismiss() } } label: {
                    Text(confirm ? "These are my headphones" : "Done")
                        .font(.headline).frame(maxWidth:.infinity,minHeight:52)
                        .foregroundStyle(Color.navy).background(Color.cream,in:Capsule())
                }.padding(.vertical,12)
            }
        }.padding(.horizontal,22).foregroundStyle(Color.cream)
            .presentationBackground(Color.navy).buttonStyle(.plain).tint(Color.glow)
    }
    private func row(_ text:String,_ detail:String? = nil,selected:Bool,action:@escaping () -> Void) -> some View {
        Button(action:action) {
            HStack {
                VStack(alignment:.leading,spacing:5) {
                    Text(text).font(.headline)
                    if let detail { Text(detail).font(.subheadline).foregroundStyle(Color.mist).fixedSize(horizontal:false,vertical:true) }
                }
                Spacer()
                if selected { Image(systemName:"checkmark").foregroundStyle(Color.glow) }
            }.padding(15).frame(minHeight:55).contentShape(Rectangle())
                .background(.white.opacity(selected ? 0.11 : 0.035),in:RoundedRectangle(cornerRadius:17))
                .overlay(RoundedRectangle(cornerRadius:17).stroke(selected ? Color.glow : Color.mist.opacity(0.2)))
        }.accessibilityAddTraits(selected ? .isSelected : [])
    }
    @ViewBuilder private var support: some View {
        Text("If you’re in immediate danger").font(.headline)
        copy("Call your local emergency number or go to the nearest emergency department.")
        copy("You choose whether to call or send a message. If your device can’t call or text, use the numbers below on another phone.")
        Divider()
        Text("988 · US and Canada").font(.headline)
        copy("Call or text 988 for crisis support, day or night.")
        HStack(spacing:18) {
            contact("Call 988", "tel:988")
            contact("Text 988", "sms:988")
        }
        Divider()
        Text("Crisis Text Line · US").font(.headline)
        copy("Text HOME to 741741.")
        contact("Text 741741", "sms:741741")
        Divider()
        Text("Kids Help Phone · Canada").font(.headline)
        copy("Text CONNECT to 686868.")
        contact("Text 686868", "sms:686868")
        Divider()
        copy("You can also reach out to someone you trust, such as a friend, family member or clinician.")
    }

    @ViewBuilder private func contact(_ title:String, _ destination:String) -> some View {
        if let url = URL(string:destination) {
            Link(destination:url) {
                Text(title).font(.headline).foregroundStyle(Color.glow)
                    .padding(.horizontal,16).frame(minHeight:48).background(.white.opacity(0.09),in:Capsule())
            }
        }
    }

    @ViewBuilder private var access: some View {
        if phone {
            Label(session.watchReady ? "Watch in reach" : "Apple Watch", systemImage:"applewatch").font(.headline)
            copy("Open Cove on your Watch. Tap Start both for wrist taps timed to iPhone cues. If a session is already playing, the Watch joins in. Wrist only gives you 30 seconds of taps without the phone.")
            copy("Keep Cove frontmost on your Watch. If the link drops, end each device separately.")
            Divider()
        }
        Label("Siri and shortcuts",systemImage:"waveform").font(.headline)
        copy("Say “Play Cove chimes” or “End my Cove session.” You can assign Play Cove chimes to the Action button in Settings on supported iPhones.")
        copy("For a regular start, choose a time or Focus in Shortcuts → Automation, then add Play Cove chimes. Choose a safe time. Chimes may play over speakers, even in Silent Mode. Taps and Silent block this shortcut.")
        ReminderView()
        if phone {
            Divider()
            Toggle("Tap along with chimes",isOn:$session.phoneTaps).frame(minHeight:44)
            copy("Adds a soft tap to each cue while the phone app is open. Taps mode uses vibration where available. Silent uses only text on iPhone.")
        }
    }
    @ViewBuilder private var settings: some View {
        HStack {
            Text("Sound level").font(.headline)
            Spacer()
            Text(session.options.volume,format:.percent.precision(.fractionLength(0))).monospacedDigit()
        }
        Slider(value:$session.options.volume,in:0.01...1).accessibilityLabel("Sound level")
        Button { session.testSound() } label: {
            Label(session.testLabel.isEmpty ? "Test sound" : "Stop test · "+session.testLabel,
                  systemImage:session.testLabel.isEmpty ? "speaker.wave.2" : "stop.fill")
            .frame(maxWidth:.infinity,minHeight:48).background(.white.opacity(0.1),in:RoundedRectangle(cornerRadius:16))
        }.disabled(session.silent).opacity(session.silent ? 0.4 : 1)
        Text(session.silent ? "Audio is off." : "Output · " + session.routeLabel).font(.footnote).foregroundStyle(Color.mist)
        Text("Your second cue").font(.headline).padding(.top,6)
        if session.active { copy("You can choose a new cue after this session.") }
        ForEach(Anchor.allCases,id:\.self) { anchor in
            row(anchor.rawValue.capitalized,anchor.cue,selected:session.options.anchor == anchor) {
                session.options.anchor = anchor
            }.disabled(session.active)
        }
        Toggle("Chime ripples",isOn:$session.options.ripples).frame(minHeight:44)
        Text("Settings are saved on this device. Your responses aren’t saved.").font(.footnote).foregroundStyle(Color.mist)
    }
    @ViewBuilder private var voice: some View {
        Label(session.routeLabel,systemImage:session.sound.eligible ? "headphones" : "speaker.slash").font(.headline)
        if session.sound.eligible {
            copy("A recorded guide speaks at each step. Confirm that you’re listening through headphones in private, especially with Bluetooth.")
            copy("Cove turns the voice off when your audio output changes. Start at low volume.")
        } else {
            copy("Connect headphones to enable the spoken guide. The voice stays off through the built-in speaker.")
            copy("You can still use the chimes and read the prompts, or choose Silent.")
        }
    }
    @ViewBuilder private var about: some View {
        copy("Cove is a short grounding exercise for moments when things feel distant or unreal. You choose when to start.")
        Text("From sound to the room").font(.headline)
        copy("Tap the sun. Follow the chimes, notice a texture or color, then listen for a sound around you. For spoken cues, connect headphones and turn on Voice.")
        Text("Set up a shortcut").font(.headline)
        copy("Find “Start a Cove session” in Shortcuts. You can add it to your Home Screen or assign a shortcut to the Action button on supported iPhones.")
        Text("You’re in control").font(.headline)
        copy("Stay somewhere you can pause safely. Never use this while driving. Skip anything that feels uncomfortable. Stop if you feel worse. Audio keeps playing when you lock your screen. Use the playback controls to pause. Text-only sessions pause in the background.")
        Text("Your privacy").font(.headline)
        copy("Cove works offline. A paired Watch can receive timing and cue settings. It never accesses your microphone, other apps or health data. It doesn’t detect episodes or track your responses.")
        Text("About this prototype").font(.headline)
        copy("Cove doesn’t diagnose or treat dissociation. If symptoms keep coming back or cause distress, consider talking with a healthcare professional. If you’re in immediate danger, contact local emergency services.")
        Link("Read Mind’s guidance on dissociation ↗",destination:URL(string:"https://www.mind.org.uk/information-support/types-of-mental-health-problems/dissociation-and-dissociative-disorders/how-to-cope-with-dissociation/")!)
            .foregroundStyle(Color.glow).padding(.bottom,12)
    }
    private func copy(_ text:String) -> some View {
        Text(text).foregroundStyle(Color.mist).lineSpacing(3).fixedSize(horizontal:false,vertical:true)
    }
}
