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
