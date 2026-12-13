import AVFAudio
import Accelerate
import Foundation

/// Synthesize stereo PCM directly. The far ear receives a quieter, slightly
/// delayed signal. Chimes stay fixed relative to the headphones.
final class Chimes {
    private var voices = [AVAudioPlayer]()
    private var cache = [Int:Data]()
    var level: Float = 0.38

    func recording(hz: Int, side: Int) -> Data {
        let key = hz * 3 + side
        if let data = cache[key] { return data }
        let rate = 24000
        let count = rate * 3
        var mono = [Double](repeating:0, count:count)
        for i in 0..<count {
            let t = Double(i) / Double(rate)
            let p = 2 * Double.pi * t * Double(hz)
            let strike = (sin(p) + 0.36 * sin(p + 2.1*t)) * exp(-1.25*t)
            let air = 0.24 * sin(p * 2.003) * exp(-2.1*t) + 0.14 * sin(p * 3.012) * exp(-3*t)
            mono[i] = 0.18 * (strike + air) * (1 - exp(-24*t)) * min(1, (3-t)*5)
        }
        var samples = [Int16](repeating:0,count:count*2)
        for i in 0..<count {
            let near = Int16(mono[i] * 32767).littleEndian
            let far = Int16((i < 10 ? 0 : mono[i-10]) * 0.57 * 32767).littleEndian
            samples[2*i] = side > 0 ? far : near
            samples[2*i+1] = side < 0 ? far : near
        }
        let data = wave(samples)
        cache[key] = data
        return data
    }

    /// One finite PCM track. The OS plays it through lock and app switches.
    /// Nothing loops. Speech stays separate for a fresh route check per prompt.
    func render(_ plan: CuePlan) -> Data {
        let size = plan.duration * 48000
        var mix = [Float](repeating:0,count:size)
        var scratch = [Float](repeating:0,count:3*48000)
        for cue in plan.cues {
            let offset = Int((cue.at * 24000).rounded()) * 2
            let note = recording(hz:cue.pitch,side:cue.side)
            note.withUnsafeBytes { raw in
                let samples = raw.bindMemory(to:Int16.self)
                let count = min(samples.count-22, size-offset)
                let n = vDSP_Length(count)
                vDSP_vflt16(samples.baseAddress! + 22, 1, &scratch, 1, n)
                if count < samples.count-22 {
                    for i in max(0,count-2400)..<count { scratch[i] *= Float(count-i)/2400 }
                }
                var gain = Float(cue.gain)
                mix.withUnsafeMutableBufferPointer { buffer in
                    let out = buffer.baseAddress! + offset
                    vDSP_vsma(scratch,1,&gain,out,1,out,1,n)
                }
            }
        }
        var pcm = [Int16](repeating:0,count:size)
        vDSP_vfix16(mix,1,&pcm,1,vDSP_Length(size))
        return wave(pcm)
    }

    private func wave(_ samples: [Int16]) -> Data {
        let rate = 24000, count = samples.count / 2
        var data = Data()
        func tag(_ value: String) { data.append(contentsOf: value.utf8) }
        func number<T: FixedWidthInteger>(_ value: T) {
            var n = value.littleEndian
            withUnsafeBytes(of: &n) { data.append(contentsOf:$0) }
        }
        tag("RIFF"); number(UInt32(36 + count*4)); tag("WAVEfmt ")
        number(UInt32(16)); number(UInt16(1)); number(UInt16(2))
        number(UInt32(rate)); number(UInt32(rate*4)); number(UInt16(4)); number(UInt16(16))
        tag("data"); number(UInt32(count*4))
        samples.withUnsafeBytes { data.append(contentsOf:$0) }
        return data
    }

    @discardableResult
    func play(_ hz: Int, side: Int, level gain: Float) -> Bool {
        voices.removeAll { !$0.isPlaying }
        guard let player = try? AVAudioPlayer(data:recording(hz:hz,side:side),fileTypeHint:"com.microsoft.waveform-audio") else { return false }
        player.volume = level * gain
        voices.append(player)
        return player.play()
    }
    func clear() {
        voices.forEach { $0.stop() }
        voices.removeAll()
    }
}

/// No microphone or live speech synthesis. Do not infer that a Bluetooth output
/// is headphones. Spoken prompts require confirming this specific route.
@MainActor final class Sound {
    private let session = AVAudioSession.sharedInstance()
    private var chimes: Chimes?
    private var track: AVAudioPlayer?
    private var cached: (CuePlan, Data)?
    var playhead: Double? { track?.currentTime }
    private var speech: AVAudioPlayer?
    private var consentedOutput: String?
    private(set) var activeOutput: String?
    var level: Float = 0.4 { didSet { track?.volume = level; speech?.volume = level; chimes?.level = level } }

    static func allowed(_ routes: [AVAudioSession.Port]) -> Bool {
        guard routes.count == 1, let only = routes.first else { return false }
        return [.headphones, .bluetoothA2DP, .bluetoothLE, .bluetoothHFP].contains(only)
    }
    private var outputs: [AVAudioSessionPortDescription] { session.currentRoute.outputs }
    var eligible: Bool { Self.allowed(outputs.map(\.portType)) }
    var output: String { outputs.first?.portName ?? "No output" }
    var routeID: String { outputs.map(\.uid).joined(separator: "|") }
    var canSpeak: Bool { eligible && consentedOutput == routeID }
    func confirm() { consentedOutput = eligible ? routeID : nil }
    func revoke() { consentedOutput = nil; speech?.stop(); speech = nil }

    func prepare() throws {
        try session.setCategory(.playback, mode: .default, options: [])
        try session.setPrefersInterruptionOnRouteDisconnect(true)
        try session.setActive(true)
        if chimes == nil { chimes = Chimes() }
        guard let chimes else { return }
        chimes.level = level
        activeOutput = routeID
    }
    func schedule(_ plan: CuePlan, from offset: Double, lead: Double) throws -> Double {
        guard let chimes else { throw PlaybackIssue.unavailable }
        if cached?.0 != plan { cached = (plan, chimes.render(plan)) }
        guard let data = cached?.1 else { throw PlaybackIssue.unavailable }
        #if DEBUG && targetEnvironment(simulator)
        if Trace.pairedRun { try? data.write(to:URL.documentsDirectory.appending(path:"cove-rehearsal.wav")) }
        #endif
        let player = try AVAudioPlayer(data:data,fileTypeHint:"com.microsoft.waveform-audio")
        player.volume = level
        player.currentTime = offset
        guard player.prepareToPlay() else { throw PlaybackIssue.unavailable }
        let target = player.deviceCurrentTime + lead
        let origin = Date.now.timeIntervalSince1970 + lead
        guard player.play(atTime:target) else { throw PlaybackIssue.unavailable }
        track = player
        return origin
    }
    private enum PlaybackIssue: Error { case unavailable }

    func ring(_ hz: Int, side: Int = 0, gain: Float = 1) {
        chimes?.play(hz, side: side, level: gain)
    }
    @discardableResult
    func say(_ file: String) -> Bool {
        guard canSpeak, let url = Bundle.main.url(forResource: file, withExtension: "mp3"),
              let player = try? AVAudioPlayer(contentsOf: url) else { return false }
        speech?.stop()
        player.volume = level
        speech = player
        guard canSpeak else { return false }
        return player.play()
    }
    func clear() { track?.stop(); track = nil; speech?.stop(); speech = nil; chimes?.clear() }
    func close() {
        let used = chimes != nil
        activeOutput = nil
        clear()
        chimes = nil; cached = nil
        if used { try? session.setActive(false, options: .notifyOthersOnDeactivation) }
    }
}
