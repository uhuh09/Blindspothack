import AVFAudio
import Foundation

/// Mono sources in front of the listener, one for each direction. The iPhone
/// renders both independent ears. An intact stereo route is needed for direction.
final class Chimes {
    let engine = AVAudioEngine()
    private let space = AVAudioEnvironmentNode()
    private let players = [AVAudioPlayerNode(), AVAudioPlayerNode(), AVAudioPlayerNode()]
    private let mono = AVAudioFormat(standardFormatWithSampleRate: 48000, channels: 1)!
    private var cache = [Int: AVAudioPCMBuffer]()

    init() {
        engine.attach(space)
        engine.connect(space, to: engine.mainMixerNode,
                       format: AVAudioFormat(standardFormatWithSampleRate: 48000, channels: 2))
        for (slot, player) in players.enumerated() {
            engine.attach(player)
            engine.connect(player, to: space, format: mono)
            let a = Float(slot - 1) * 1.05
            player.position = AVAudio3DPoint(x: sin(a), y: 0, z: -cos(a))
            player.renderingAlgorithm = .HRTF
        }
    }

    private func buffer(_ hz: Int) -> AVAudioPCMBuffer {
        if let b = cache[hz] { return b }
        let n = 48000 * 3
        let b = AVAudioPCMBuffer(pcmFormat: mono, frameCapacity: AVAudioFrameCount(n))!
        b.frameLength = b.frameCapacity
        let ptr = b.floatChannelData![0]
        for i in 0..<n {
            let t = Double(i) / 48000
            let p = 2 * Double.pi * t * Double(hz)
            let strike = (sin(p) + 0.36 * sin(p + 2.1*t)) * exp(-1.25*t)
            let air = 0.24 * sin(p * 2.003) * exp(-2.1*t) + 0.14 * sin(p * 3.012) * exp(-3*t)
            ptr[i] = Float(0.18 * (strike + air) * (1 - exp(-24*t)) * min(1, (3-t)*5))
        }
        cache[hz] = b
        return b
    }

    func play(_ hz: Int, side: Int, level: Float) {
        guard engine.isRunning else { return }
        let node = players[side+1]
        node.volume = level
        node.scheduleBuffer(buffer(hz), at: nil, options: .interrupts)
        if !node.isPlaying { node.play() }
    }

    func clear() { players.forEach { $0.stop() } }
}

/// No microphone or live speech synthesis. Do not infer that a Bluetooth output
/// is headphones. Spoken prompts require confirming this specific route.
@MainActor final class Sound {
    private let session = AVAudioSession.sharedInstance()
    private var chimes: Chimes?
    private var speech: AVAudioPlayer?
    private var consentedOutput: String?
    private(set) var activeOutput: String?
    var level: Float = 0.4 { didSet { speech?.volume = level; chimes?.engine.mainMixerNode.outputVolume = level } }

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
        chimes.engine.mainMixerNode.outputVolume = level
        if !chimes.engine.isRunning { try chimes.engine.start() }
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
        chimes?.engine.stop()
        chimes = nil
        if used { try? session.setActive(false, options: .notifyOthersOnDeactivation) }
    }
}
