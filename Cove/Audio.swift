import AVFAudio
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
        cache[key] = data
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
    private var speech: AVAudioPlayer?
    private var consentedOutput: String?
    private(set) var activeOutput: String?
    var level: Float = 0.4 { didSet { speech?.volume = level; chimes?.level = level } }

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
        try session.setCategory(.playback, mode: .default, options: [.mixWithOthers])
        try session.setPrefersInterruptionOnRouteDisconnect(true)
        try session.setActive(true)
        if chimes == nil { chimes = Chimes() }
        guard let chimes else { return }
        chimes.level = level
        activeOutput = routeID
    }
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
    func clear() { speech?.stop(); speech = nil; chimes?.clear() }
    func close() {
        let used = chimes != nil
        activeOutput = nil
        clear()
        chimes = nil
        if used { try? session.setActive(false, options: .notifyOthersOnDeactivation) }
    }
}
