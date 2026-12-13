import SwiftUI

struct Panel: View {
    let root: Sheet
    @ObservedObject var session: Session
    @Environment(\.dismiss) private var dismiss
    @State private var page: Sheet?
    @Environment(\.scenePhase) private var scene
    @State private var check = WristCheckIn()
    @State private var startTaps: (() -> Void)?
    private var choice: Sheet { page ?? root }
    private var phone: Bool { UIDevice.current.userInterfaceIdiom == .phone }

    private func title(_ panel: Sheet) -> String {
        switch panel {
        case .menu: "Menu"
        case .access: "Quick start"
        case .settings: "Settings"
        case .about: "How it works"
        case .support: "Support"
        case .checkIn: "Check in"
        case .duration: "Session length"
        case .sound: "Sound mode"
        case .voice: "Voice guide"
        }
    }

    private func back() {
        session.cancelPreview()
        if page != nil { page = nil } else { dismiss() }
    }

    private func close() {
        if choice == .settings { session.cancelPreview() }
        dismiss()
    }

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 12) {
                if page != nil {
                    Button(action: back) {
                        Image(systemName: "chevron.backward")
                            .frame(width: 48, height: 48)
                            .contentShape(Rectangle())
                    }.accessibilityLabel("Back to menu")
                } else {
                    Text("Menu").font(.system(.title, design: .serif)).accessibilityAddTraits(.isHeader)
                }
                Spacer(minLength: 0)
                if let stop = session.panelStop(dismiss: { dismiss() }) {
                    Button(action: stop) {
                        Image(systemName: "stop.fill").frame(width: 48, height: 48)
                            .background(Color.cream, in: Circle()).foregroundStyle(Color.navy)
                    }.accessibilityLabel("Stop session")
                        .dynamicTypeSize(...DynamicTypeSize.accessibility2)
                }
                Button(action: close) {
                    Text("Done")
                        .font(.headline)
                        .fixedSize()
                        .frame(minWidth: 48, minHeight: 48)
                        .contentShape(Rectangle())
                }
            }
            .lineLimit(1).minimumScaleFactor(0.5)
            .padding(.top, 17).padding(.bottom, 10)
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    if choice != .menu {
                        Text(title(choice)).font(.system(.title, design: .serif))
                            .accessibilityAddTraits(.isHeader)
                    }
                    switch choice {
                    case .menu: menu
                    case .access: access
                    case .settings:
                        settings.onDisappear { session.cancelPreview() }
                    case .about: about
                    case .support: support
                    case .checkIn: privateCheck
                    case .duration:
                        copy("Each exercise has three equal steps. You can repeat or skip any of them.")
                        ForEach([30, 90, 180], id: \.self) { seconds in
                            row(length(seconds), selected: session.options.duration == seconds) {
                                session.options.duration = seconds
                                back()
                            }
                        }
                    case .sound:
                        ForEach(OutputMode.allCases.filter { phone || $0 != .taps }, id: \.self) { mode in
                            row(mode.rawValue, mode.detail, selected: session.options.mode == mode) {
                                session.options.mode = mode
                                back()
                            }
                        }
                    case .voice: voice
                    }
                }
                .padding(.vertical, 4)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .id(choice)
        }
        .padding(.horizontal, 22)
        .frame(maxWidth: 600)
        .frame(maxWidth: .infinity)
        .foregroundStyle(Color.cream)
        .presentationBackground(Color.navy).buttonStyle(.plain).tint(Color.glow)
    }

    private func length(_ seconds: Int) -> String {
        seconds == 180 ? "3 minutes" : "\(seconds) seconds"
    }

    private func link(_ panel: Sheet, _ detail: String? = nil) -> some View {
        row(title(panel), detail, selected: false, navigates: true) {
            session.pause()
            page = panel
        }
    }

    private var soundLevel: String {
        session.options.volume.formatted(.percent.precision(.fractionLength(0)))
    }

    @ViewBuilder private var menu: some View {
        link(.support, "Call or text 988 in the US and Canada")
        if session.active {
            Text(session.instruction.0).font(.title2).accessibilityAddTraits(.isHeader)
            copy(session.instruction.1)
            Text("Step \(session.step + 1) of 3 · \(session.remaining)")
                .monospacedDigit().foregroundStyle(Color.mist)
            row(session.phase == .playing ? "Pause" : "Resume", selected: false, action: session.panelToggle())
            row("Repeat", selected: false, action: session.panelStep(.repeatStep))
            row(session.step == 2 ? "Finish" : "Next", selected: false, action: session.panelStep(.next))
            if !session.silent {
                row("Use silence", selected: false, action: session.panelStep(.silence))
            }
        } else {
            if phone { link(.checkIn, "A private question and optional taps") }
            link(.duration, length(session.options.duration))
            link(.sound, session.options.mode.rawValue)
            link(.voice, session.voice ? "On" : "Off")
            link(.settings, "\(soundLevel) · \(session.options.anchor.rawValue.capitalized)")
            link(.access, phone ? "Watch, phone taps and reminders" : "Shortcuts and reminders")
        }
        link(.about)
        if !session.active {
            copy("Cove saves your choices on this device. Confirm the voice guide again after restarting Cove or changing headphones.")
                .font(.footnote)
        }
        if session.phase == .complete {
            Text(session.instruction.0).font(.headline)
            copy(session.instruction.1)
            if session.feedback == nil, let revision = session.outcomeRevision {
                ForEach(["Helpful", "No change", "Uncomfortable"], id: \.self) { answer in
                    row(answer, selected: false) { session.reflect(answer, for: revision) }
                }
            }
        }
    }

    private var privateCheck: some View {
        VStack(alignment: .leading, spacing: 12) {
            if let card = check.card {
                switch card.step {
                case .question:
                    Text("Feeling detached or unreal?").font(.title2)
                    copy("Cove won’t save or send your answer.")
                    row("Yes", selected: false) { respond(.yes, card) }
                    row("Unsure", selected: false) { respond(.unsure, card) }
                    row("No / Skip", selected: false) { respond(.close, card) }
                case .offer:
                    Text("30 seconds of phone taps?").font(.title2)
                    copy("Keep Cove open. No sound. Your usual settings stay the same.")
                    row("Start taps", selected: false) { respond(.startTaps, card) }
                    row("Not now", selected: false) { respond(.close, card) }
                }
            }
        }
        .privacySensitive()
        .onAppear {
            startTaps = session.tapOffer()
            check.open(available: !session.active && scene == .active)
        }
        .onChange(of: scene) { _, value in
            if value != .active { check.clear(); close() }
        }
        .onDisappear { check.clear(); startTaps = nil }
        .task(id: check.card?.id) {
            guard let card = check.card else { return }
            do { try await Task.sleep(until: card.deadline, clock: .continuous) }
            catch { return }
            respond(.close, card)
        }
    }

    private func respond(_ action: WristCheckIn.Action, _ card: WristCheckIn.Card) {
        let ready = !session.active && scene == .active && choice == .checkIn
        guard card == check.card else { return }
        let effect = check.respond(action, from: card, available: ready)
        if effect == .startWristTaps { startTaps?() }
        if check.card == nil { close() }
    }

    private func row(_ text:String,_ detail:String? = nil,selected:Bool,navigates:Bool = false,action:@escaping () -> Void) -> some View {
        Button(action:action) {
            HStack {
                VStack(alignment:.leading,spacing:5) {
                    Text(text).font(.headline).fixedSize(horizontal: false, vertical: true)
                    if let detail { Text(detail).font(.subheadline).foregroundStyle(Color.mist).fixedSize(horizontal:false,vertical:true) }
                }
                Spacer()
                if selected { Image(systemName:"checkmark").foregroundStyle(Color.glow).accessibilityHidden(true) }
                if navigates { Image(systemName:"chevron.forward").foregroundStyle(Color.mist).accessibilityHidden(true) }
            }.padding(15).frame(minHeight:55).contentShape(Rectangle())
                .background(.white.opacity(selected ? 0.11 : 0.035),in:RoundedRectangle(cornerRadius:17))
                .overlay(RoundedRectangle(cornerRadius:17).stroke(selected ? Color.glow : Color.mist.opacity(0.2)))
        }
        .accessibilityLabel(Text(text))
        .accessibilityValue(Text(detail ?? ""))
        .accessibilityAddTraits(selected ? .isSelected : [])
    }
    @ViewBuilder private var support: some View {
        Text("If you’re in immediate danger").font(.headline)
        copy("Call your local emergency number or go to the nearest emergency department.")
        copy("You choose whether to call or send a message. If your device can’t call or text, use the numbers below on another phone.")
        Divider()
        Text("988 · US and Canada").font(.headline)
        copy("Call or text 988 for crisis support, day or night.")
        ViewThatFits(in: .horizontal) {
            HStack(spacing: 18) {
                contact("Call 988", "tel:988")
                contact("Text 988", "sms:988")
            }.fixedSize(horizontal: true, vertical: false)
            VStack(alignment: .leading, spacing: 8) {
                contact("Call 988", "tel:988")
                contact("Text 988", "sms:988")
            }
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
            copy("On your Watch, tap Start when it says With iPhone to play together. Tap the square to end. For 30 seconds of taps without the phone, choose Menu → Wrist only or tap Start when it says Wrist only.")
            copy("Keep Cove frontmost on your Watch. If the link drops, end each device separately.")
            copy("On your Watch, open Menu for a private Check in. Pulse check compares readings at rest and on steady walks without alerts. Use Tap timer to schedule wrist taps in 30 or 60 seconds.")
            if #available(iOS 18, *) {
                Divider()
                Label("Lock Screen", systemImage: "lock").font(.headline)
                copy("Hold your Lock Screen and choose Customize → Lock Screen. Replace the two bottom controls with Play Cove and Stop Cove. Hold either control to use it without opening Cove. Anyone holding the phone can use these controls. Chimes can play through the speaker.")
            }
            Divider()
        }
        Label("Siri and shortcuts",systemImage:"waveform").font(.headline)
        copy("Say “Play Cove chimes” or “End my Cove session.” You can assign Play Cove chimes to the Action button in Settings on supported iPhones.")
        copy("For a regular start, choose a time or Focus in Shortcuts → Automation, then add Play Cove chimes. Choose a safe time. Chimes may play over speakers, even in Silent Mode. Taps and Silent block this shortcut.")
        ReminderView()
        if phone {
            Divider()
            Toggle("Tap along with chimes",isOn:$session.phoneTaps).frame(minHeight:44)
            copy("Adds a soft tap to each cue while the phone app is open. Taps mode uses vibration where available. In Silent mode, open Menu to read the prompts.")
        }
    }
    @ViewBuilder private var settings: some View {
        HStack {
            Text("Sound level").font(.headline)
            Spacer()
            Text(soundLevel).monospacedDigit()
        }
        .accessibilityHidden(true)
        Slider(value:$session.options.volume,in:0.01...1)
            .frame(minHeight: 44)
            .accessibilityLabel("Sound level")
            .accessibilityValue(Text(soundLevel))
        Button { session.testSound() } label: {
            Label(session.testLabel.isEmpty ? "Test sound" : "Stop test · "+session.testLabel,
                  systemImage:session.testLabel.isEmpty ? "speaker.wave.2" : "stop.fill")
            .frame(maxWidth:.infinity,minHeight:48).contentShape(Rectangle())
            .background(.white.opacity(0.1),in:RoundedRectangle(cornerRadius:16))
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
        if session.voice {
            row("Turn off the guide", selected: false) { session.toggleGuide(); back() }
        } else if session.options.mode.muted {
            copy("Choose Spatial or Centered in Sound mode and connect your headphones to use the voice guide.")
        } else if let shown = session.sound.voiceRoute {
            copy("A recorded guide speaks at each step. Confirm that you’re listening through headphones in private, especially with Bluetooth.")
            copy("Cove turns the voice off when your audio output changes. Start at low volume.")
            if !session.active {
                row("These are my headphones", selected: false) { session.enableVoice(for: shown) }
            }
        } else {
            copy("Connect headphones to enable the spoken guide. The voice stays off through the built-in speaker.")
            copy("You can still use the chimes and read the prompts, or choose Silent.")
        }
    }
    @ViewBuilder private var about: some View {
        copy("Cove is a short grounding exercise for moments when things feel distant or unreal. You choose when to start.")
        Text("From sound to the room").font(.headline)
        copy("Tap Start. Follow the chimes, notice a texture or color, then listen for a sound around you. For spoken cues, connect headphones and turn on Voice guide.")
        Text("Set up a shortcut").font(.headline)
        copy("Find “Start a Cove session” in Shortcuts. You can add it to your Home Screen or assign a shortcut to the Action button on supported iPhones.")
        Text("You’re in control").font(.headline)
        copy("Stay somewhere you can pause safely. Never use this while driving. Skip anything that feels uncomfortable. Stop if you feel worse. Audio keeps playing when you lock your screen. Tap the square to stop. Open Menu for the current prompt, Pause, Repeat and Next. Text-only sessions pause in the background.")
        Text("Your privacy").font(.headline)
        copy("Cove works offline. A paired Watch can receive timing and cue settings. Only Pulse check reads your heart rate, walking averages, steps and motion on the Watch. Cove doesn’t save or send those readings or your answers. It doesn’t use the microphone or identify episodes.")
        Text("About this prototype").font(.headline)
        copy("Cove doesn’t diagnose or treat dissociation. If symptoms keep coming back or cause distress, consider talking with a healthcare professional. If you’re in immediate danger, contact local emergency services.")
        Link("Read Mind’s guidance on dissociation ↗",destination:URL(string:"https://www.mind.org.uk/information-support/types-of-mental-health-problems/dissociation-and-dissociative-disorders/how-to-cope-with-dissociation/")!)
            .foregroundStyle(Color.glow).padding(.bottom,12)
    }
    private func copy(_ text:String) -> some View {
        Text(text).foregroundStyle(Color.mist).lineSpacing(3).fixedSize(horizontal:false,vertical:true)
    }
}
