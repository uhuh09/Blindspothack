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

    @MainActor func testStepControlsDoNotSaveFeedback() async {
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
        s.feedback = "Uncomfortable"
        s.home()
        XCTAssertNil(s.feedback)
        XCTAssertEqual(s.phase,.home)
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
            let data = chimes.recording(hz:330,side:side)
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

    func testTrackContainsTheEightScheduledCues() throws {
        let chimes = Chimes()
        let plan = CuePlan()
        let wav = chimes.render(plan)
        let player = try AVAudioPlayer(data:wav,fileTypeHint:"com.microsoft.waveform-audio")
        XCTAssertEqual(player.duration,30,accuracy:0.001)
        XCTAssertEqual(player.numberOfChannels,2)
        XCTAssertEqual(plan.cues.count,8)
        wav.withUnsafeBytes { raw in
            let pcm = raw.bindMemory(to:Int16.self)
            for cue in plan.cues {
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
        XCTAssertEqual(clock.take(at:20)?.pitch,294)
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
