import XCTest
import AVFAudio
@testable import Cove

final class CoveTests: XCTestCase {
    @MainActor func testHeadphonePolicy() async {
        XCTAssertFalse(Sound.allowed([]))
        XCTAssertFalse(Sound.allowed([.builtInSpeaker]))
        XCTAssertFalse(Sound.allowed([.builtInReceiver]))
        XCTAssertFalse(Sound.allowed([.airPlay]))
        XCTAssertFalse(Sound.allowed([.carAudio]))
        XCTAssertFalse(Sound.allowed([.headphones, .builtInSpeaker]))
        XCTAssertTrue(Sound.allowed([.headphones]))
        let sound = Sound()
        XCTAssertFalse(sound.canSpeak)
        XCTAssertFalse(sound.say("chime"))
    }

    @MainActor func testStepControlsDoNotSaveFeedback() async throws {
        let s = Session(persist: false)
        defer { s.home() }
        s.options.duration = 30
        s.options.mode = .silent
        s.options.anchor = .color
        s.start()
        XCTAssertEqual(s.instruction.0, "Look around.")
        XCTAssertEqual(s.remaining,"0:30")
        s.play(1)
        XCTAssertEqual(s.instruction.0, "Find a color.")
        s.pause()
        XCTAssertEqual(s.phase,.paused)
        s.toggle()
        XCTAssertEqual(s.step,1)
        s.play(1)
        XCTAssertEqual(s.remaining, "0:20")
        s.play(2)
        XCTAssertEqual(s.instruction.0, "Listen to the room.")
        s.play(3)
        XCTAssertEqual(s.phase,.complete)
        let revision = try XCTUnwrap(s.outcomeRevision)
        s.reflect("Uncomfortable", for: revision)
        XCTAssertEqual(s.feedback, "Uncomfortable")
        s.home()
        s.reflect("Helpful", for: revision)
        XCTAssertNil(s.feedback)
        XCTAssertEqual(s.phase,.home)
        s.start()
        s.finish()
        s.reflect("Helpful", for: revision)
        XCTAssertNil(s.feedback)
        s.reflect("No change", for: try XCTUnwrap(s.outcomeRevision))
        XCTAssertEqual(s.feedback, "No change")
        s.start()
        XCTAssertNil(s.feedback)
        s.home()
        XCTAssertFalse(UIApplication.shared.isIdleTimerDisabled)
    }

    @MainActor func testAudioLossAndQuietFallback() async {
        let s = Session(persist: false)
        defer { s.home() }
        s.start()
        XCTAssertEqual(s.phase,.playing)
        s.outputChanged()
        XCTAssertFalse(s.voice)
        XCTAssertEqual(s.phase,.paused)
        s.silence()
        XCTAssertTrue(s.silent)
        XCTAssertEqual(s.phase,.playing)
        XCTAssertNil(s.sound.activeOutput)
        s.interrupt()
        XCTAssertEqual(s.phase,.paused)
    }

    @MainActor func testAllRecordingsDecode() async throws {
        for name in ["hands","color","feet","chime","room","finish","test"] {
            let url = try XCTUnwrap(Bundle.main.url(forResource:name,withExtension:"mp3"))
            let audio = try AVAudioFile(forReading:url)
            let buffer = try XCTUnwrap(AVAudioPCMBuffer(pcmFormat:audio.processingFormat,frameCapacity:AVAudioFrameCount(audio.length)))
            try audio.read(into:buffer)
            let seconds = Double(buffer.frameLength)/audio.processingFormat.sampleRate
            XCTAssertGreaterThan(seconds,1)
            XCTAssertLessThan(seconds,name == "finish" ? 2.65 : 4.5)
        }
    }

    func testDirectionalAudio() throws {
        // Decode exactly the stereo recording passed to AVAudioPlayer.
        func render(_ side: Int) throws -> [Double] {
            let chimes = Chimes()
            let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString+".wav")
            defer { try? FileManager.default.removeItem(at:file) }
            let data = try chimes.recording(hz:330,side:side)
            try data.write(to:file)
            let player = try AVAudioPlayer(data:data,fileTypeHint:"com.microsoft.waveform-audio")
            XCTAssertEqual(player.numberOfChannels,2)
            XCTAssertTrue(player.prepareToPlay())
            XCTAssertEqual(player.duration,3,accuracy:0.01)
            let audio = try AVAudioFile(forReading:file)
            let samples = try XCTUnwrap(AVAudioPCMBuffer(pcmFormat:audio.processingFormat,frameCapacity:AVAudioFrameCount(audio.length)))
            try audio.read(into:samples)
            let channels = try XCTUnwrap(samples.floatChannelData)
            var energy = [0.0,0.0]
            for c in 0...1 {
                for i in 0..<Int(samples.frameLength) {
                    let value = Double(channels[c][i])
                    energy[c] += value*value
                }
            }
            print("Chime side", side, "rendered channel energies", energy)
            XCTAssertGreaterThan(energy[0]+energy[1],0.001)
            return energy
        }
        let left = try render(-1), right = try render(1), center = try render(0)
        XCTAssertGreaterThan(left[0],left[1])
        XCTAssertGreaterThan(right[1],right[0])
        XCTAssertEqual(center[0],center[1],accuracy:0.08*center[0])
    }
}

extension CoveTests {
    func testSharedPlanAllLengthsAndModes() throws {
        for length in [30,90,180] {
            for spoken in [true,false] {
                for spatial in [true,false] {
                    let plan = CuePlan(duration:length,spatial:spatial,spoken:spoken)
                    let cues = plan.cues
                    XCTAssertTrue(cues.allSatisfy { $0.at >= 0 && $0.at < plan.length })
                    XCTAssertTrue(zip(cues,cues.dropFirst()).allSatisfy { $0.at < $1.at })
                    XCTAssertTrue(cues.filter { $0.at >= plan.third }.allSatisfy { $0.side == 0 })
                    XCTAssertEqual(Set(cues.map(\.side)),spatial ? [-1,0,1] : [0])
                    let encoded = try JSONEncoder().encode(Snapshot(state:.playing,plan:plan,origin:100))
                    let received = try JSONDecoder().decode(Snapshot.self,from:encoded)
                    XCTAssertEqual(received.plan.cues,cues)
                    XCTAssertEqual(received.position(now:99),0)
                    XCTAssertEqual(received.position(now:120),20)
                    XCTAssertEqual(received.position(now:400),Double(length))
                }
            }
        }
    }

    func testSevenNotesAndOneSilentRoomMarker() throws {
        let chimes = Chimes()
        let plan = CuePlan()
        let wav = try chimes.render(plan)
        let player = try AVAudioPlayer(data:wav,fileTypeHint:"com.microsoft.waveform-audio")
        XCTAssertEqual(player.duration,30,accuracy:0.001)
        XCTAssertEqual(player.numberOfChannels,2)
        XCTAssertEqual(plan.cues.count,8)
        XCTAssertEqual(plan.notes.count,7)
        XCTAssertEqual(plan.cues.filter { $0.gain == 0 }.map(\.at), [20])
        wav.withUnsafeBytes { raw in
            let pcm = raw.bindMemory(to:Int16.self)
            for cue in plan.notes {
                let start = Int((cue.at*24000).rounded())*2+22
                for channel in 0...1 {
                    let peak = stride(from:start+channel,to:start+4800,by:2).map { abs(Int(pcm[$0])) }.max() ?? 0
                    XCTAssertGreaterThan(peak,200)
                }
            }
            XCTAssertTrue(pcm[22..<8022].allSatisfy { $0 == 0 })
        }
    }

    func testCursorSkipsExpiredCuesAndPreventsDoubleTaps() {
        var clock = CueCursor(CuePlan())
        XCTAssertNil(clock.take(at:0))
        XCTAssertNil(clock.take(at:2.5))
        XCTAssertEqual(clock.take(at:2.96)?.pitch,392)
        XCTAssertNil(clock.take(at:2.96))
        XCTAssertNil(clock.take(at:19.99))
        XCTAssertEqual(clock.take(at:20)?.gain,0)
        XCTAssertNil(clock.take(at:21))
        var resumed = CueCursor(CuePlan(),from:2.95)
        XCTAssertNil(resumed.take(at:2.97))
    }

    func testRemoteControlFreshness() {
        let running = Snapshot(state:.playing,origin:10,revision:9)
        XCTAssertFalse(running.accepts(.start,revision:9,sent:11,now:11))
        XCTAssertTrue(running.accepts(.pause,revision:9,sent:11,now:11.3))
        XCTAssertFalse(running.accepts(.stop,revision:8,sent:11,now:11.1))
        XCTAssertFalse(Snapshot().accepts(.start,revision:0,sent:3,now:11))
        XCTAssertEqual(Snapshot(state:.paused,origin:20,offset:17).position(now:60),17)
    }

    @MainActor func testBackgroundAudioSurvivesWhileTextPauses() async throws {
        let s = Session(persist:false)
        defer { s.home() }
        s.options.duration = 30
        s.start()
        s.sceneChanged(.inactive)
        s.sceneChanged(.background)
        XCTAssertEqual(s.phase,.playing)
        try await Task.sleep(for:.seconds(1))
        XCTAssertGreaterThan(try XCTUnwrap(s.sound.playhead),0.1)
        s.sceneChanged(.active)
        XCTAssertGreaterThan(s.position,0.1)
        s.silence()
        s.sceneChanged(.background)
        XCTAssertEqual(s.phase,.paused)
        XCTAssertNil(s.sound.playhead)
    }

    @MainActor func testMutedRemoteStepsWaitForForeground() async {
        for mode in [OutputMode.silent, .taps] {
            for command in [Request.next, .repeatStep] {
                let s = Session(persist:false)
                defer { s.home() }
                s.options.duration = 30
                s.options.mode = mode
                s.sceneChanged(.active)
                s.start()
                s.play(1)
                s.sceneChanged(.background)

                // Backgrounding publishes a new revision. Use it so freshness checks pass.
                let paused = s.handle(.read, revision:0, sent:Date.now.timeIntervalSince1970)
                XCTAssertEqual(paused.state, .paused)
                let context = "\(mode) / \(command)"
                let blocked = s.handle(command, revision:paused.revision, sent:Date.now.timeIntervalSince1970)
                XCTAssertEqual(blocked.state, .paused, context)
                XCTAssertEqual(blocked.offset, paused.offset, context)
                XCTAssertEqual(blocked.revision, paused.revision, context)
                XCTAssertEqual(s.phase, .paused, context)
                XCTAssertEqual(s.step, 1, context)

                s.sceneChanged(.active)
                XCTAssertEqual(s.phase, .paused, context)
                let accepted = s.handle(command, revision:paused.revision, sent:Date.now.timeIntervalSince1970)
                XCTAssertEqual(accepted.state, .playing, context)
                XCTAssertEqual(accepted.offset, command == .next ? 20 : 10, context)
            }
        }
    }

    @MainActor func testBackgroundStepsAllowAudioAndStopWorksAfterSilencing() async {
        let s = Session(persist:false)
        defer { s.home() }
        s.options.duration = 30
        s.sceneChanged(.active)
        s.start()
        s.sceneChanged(.background)
        s.pause()
        let paused = s.handle(.read, revision:0, sent:Date.now.timeIntervalSince1970)
        XCTAssertEqual(paused.state, .paused)
        let next = s.handle(.next, revision:paused.revision, sent:Date.now.timeIntervalSince1970)
        XCTAssertEqual(next.state, .playing)
        XCTAssertEqual(next.offset, 10)
        let repeated = s.handle(.repeatStep, revision:next.revision, sent:Date.now.timeIntervalSince1970)
        XCTAssertEqual(repeated.state, .playing)
        XCTAssertGreaterThan(repeated.revision, next.revision)
        XCTAssertEqual(repeated.offset, 10)

        s.sceneChanged(.active)
        s.silence()
        s.sceneChanged(.background)
        let quiet = s.handle(.read, revision:0, sent:Date.now.timeIntervalSince1970)
        XCTAssertEqual(quiet.state, .paused)
        let blocked = s.handle(.next, revision:quiet.revision, sent:Date.now.timeIntervalSince1970)
        XCTAssertEqual(blocked.state, .paused)
        let stopped = s.handle(.stop, revision:blocked.revision, sent:Date.now.timeIntervalSince1970)
        XCTAssertEqual(stopped.state, .idle)
        XCTAssertEqual(s.phase, .home)
    }

    @MainActor func testUseSilenceKeepsTheCurrentPosition() async {
        var clock = 100.0
        let session = Session(persist: false, uptime: { clock })
        defer { session.home() }
        session.options = Preferences(duration: 30, mode: .centered, anchor: .color, volume: 0)
        session.sceneChanged(.active)
        session.start()
        clock += 14
        session.sceneChanged(.active)
        let position = session.position
        XCTAssertEqual(session.step, 1)
        XCTAssertGreaterThan(position, session.stepLength)
        session.silence()
        XCTAssertEqual(session.position, position)
        XCTAssertEqual(session.phase, .playing)
        XCTAssertTrue(session.silent)
        XCTAssertNil(session.sound.playhead)
        session.pause()
        clock += 60
        session.toggle()
        XCTAssertEqual(session.position, position)
        session.play(session.step)
        XCTAssertEqual(session.position, session.stepLength)
    }

    @MainActor func testLateSilenceCannotRestartAStoppedOrFinishedSession() async {
        let session = Session(persist: false)
        defer { session.home() }
        session.options = Preferences(duration: 30, mode: .centered, volume: 0)
        session.start()
        session.home()
        session.silence()
        XCTAssertEqual(session.phase, .home)
        XCTAssertFalse(session.quiet)
        session.start()
        session.finish()
        session.silence()
        XCTAssertEqual(session.phase, .complete)
        XCTAssertNil(session.sound.playhead)
    }

    @MainActor func testOldRemoteStartCannotUndoStopOrFinish() async {
        let session = Session(persist: false)
        defer { session.home() }
        session.options = Preferences(duration: 30, mode: .silent)
        session.sceneChanged(.active)
        func request(_ action: Request, _ revision: Double) -> Snapshot {
            session.handle(action, revision: revision, sent: Date.now.timeIntervalSince1970)
        }
        // The first request can come from a Watch with an earlier phone process's state.
        let running = request(.start, 42)
        XCTAssertEqual(running.state, .playing)
        let stopped = request(.stop, running.revision)
        XCTAssertEqual(stopped.state, .idle)
        XCTAssertEqual(request(.start, 42).revision, stopped.revision)
        XCTAssertEqual(session.phase, .home)
        XCTAssertEqual(request(.start, stopped.revision).state, .playing)
        session.finish()
        let finished = request(.read, 0)
        XCTAssertEqual(request(.start, stopped.revision).revision, finished.revision)
        XCTAssertEqual(session.phase, .complete)
        XCTAssertEqual(request(.start, finished.revision).state, .playing)
    }

    @MainActor func testDelayedStepButtonsCannotReplayAfterEnd() async {
        for step in [0, 1] {
            let session = Session(persist: false)
            defer { session.home() }
            session.options.mode = .silent
            session.start()
            session.home()
            session.play(step)
            XCTAssertEqual(session.phase, .home)
            session.start()
            session.finish()
            session.play(step)
            XCTAssertEqual(session.phase, .complete)
        }
    }

    @MainActor func testPendingSoundPreviewStopsOnSecondTapOrMute() async {
        let session = Session(persist: false)
        defer { session.cancelPreview() }
        session.options = Preferences(duration: 30, mode: .spatial, volume: 0)
        // Both taps arrive before the preview task has populated the label.
        session.testSound()
        XCTAssertNotNil(session.sound.activeOutput)
        session.testSound()
        XCTAssertNil(session.sound.activeOutput)
        session.cancelPreview()
        session.testSound()
        XCTAssertNotNil(session.sound.activeOutput)
        session.options.mode = .silent
        XCTAssertNil(session.sound.activeOutput)
        XCTAssertTrue(session.testLabel.isEmpty)
    }

    @MainActor func testRemoteControlSequence() async throws {
        let s = Session(persist:false)
        defer { s.home() }
        s.options.duration = 30
        s.options.mode = .silent
        s.sceneChanged(.active)
        var state = Snapshot()
        func press(_ action:Request) {
            state = s.handle(action,revision:state.revision,sent:Date.now.timeIntervalSince1970)
        }
        press(.start)
        XCTAssertEqual(state.state,.playing)
        press(.next)
        XCTAssertEqual(state.offset,10)
        press(.pause)
        XCTAssertEqual(state.state,.paused)
        press(.resume)
        XCTAssertEqual(state.state,.playing)
        press(.repeatStep)
        XCTAssertEqual(state.offset,10)
        press(.stop)
        XCTAssertEqual(state.state,.idle)
        s.sceneChanged(.background)
        press(.start)
        XCTAssertEqual(state.state,.idle)
    }
}

extension CoveTests {
    func testAdaptiveWindowChoices() {
        XCTAssertFalse(CoveLayout.split(width: 320, height: 640))
        XCTAssertFalse(CoveLayout.split(width: 390, height: 840))
        XCTAssertFalse(CoveLayout.split(width: 834, height: 1194))
        XCTAssertTrue(CoveLayout.split(width: 780, height: 360))
        XCTAssertTrue(CoveLayout.split(width: 950, height: 669))
        XCTAssertTrue(CoveLayout.split(width: 1024, height: 768))
        XCTAssertTrue(CoveLayout.split(width: 740, height: 740))
    }

    @MainActor func testTapsAreAudioFreeAndPauseOnBackground() async {
        let session = Session(persist:false)
        defer { session.home() }
        session.options.mode = .taps
        session.sceneChanged(.active)
        session.start()
        XCTAssertEqual(session.instruction.0, "Notice each tap.")
        XCTAssertTrue(session.silent)
        XCTAssertNil(session.sound.playhead)
        session.sceneChanged(.background)
        XCTAssertEqual(session.phase,.paused)
    }
}
