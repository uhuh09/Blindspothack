import AVFAudio
import Accelerate
import Foundation

/// Short, pre-rendered acoustic recordings, also used for the sound check.
/// The build tool supplies a directory. On the phone the only source is the app bundle.
final class Chimes {
    private static let rate = 24_000
    private static let frames = 3 * rate
    private static let header = waveHeader(frames: frames)
    private let directory: URL?
    private var voices = [AVAudioPlayer]()
    private var cache = [String: Data]()
    var level: Float = 0.38

    init(directory: URL? = nil) {
        self.directory = directory
    }

    func recording(hz: Int, side: Int) throws -> Data {
        let position: String
        switch side {
        case -1: position = "left"
        case 0: position = "center"
        case 1: position = "right"
        default: throw CocoaError(.fileReadCorruptFile)
        }
        let name = "cove_\(hz)_\(position)"
        if let data = cache[name] { return data }
        guard let url = directory?.appendingPathComponent(name + ".wav")
                ?? Bundle.main.url(forResource: name, withExtension: "wav") else {
            throw CocoaError(.fileNoSuchFile)
        }
        let data = try Data(contentsOf: url)
        // Only the generated canonical stereo PCM format can be mixed as interleaved Int16.
        guard data.count == Self.header.count + Self.frames * 4, data.starts(with: Self.header) else {
            throw CocoaError(.fileReadCorruptFile)
        }
        cache[name] = data
        return data
    }

    /// One finite track for the scheduled player. Speech stays separate and is checked
    /// against the confirmed headphone output before each prompt.
    func render(_ plan: CuePlan) throws -> Data {
        guard [30, 90, 180].contains(plan.duration) else { throw CocoaError(.fileReadCorruptFile) }
        let frames = plan.duration * Self.rate
        var mix = [Float](repeating: 0, count: frames * 2)
        var scratch = [Float](repeating: 0, count: Self.frames * 2)
        for cue in plan.notes {
            let start = Int((cue.at * Double(Self.rate)).rounded())
            let note = try recording(hz: cue.pitch, side: cue.side)
            // Leave space for the guide and a quiet lead-in to the room on both scores.
            let section = start / (frames / 3)
            let gap = section == 1 ? Self.rate * 3 / 5 : (plan.spoken ? Self.rate / 4 : 0)
            let end = (section + 1) * (frames / 3) - gap
            let count = min(Self.frames, end - start)
            guard start >= 0, count > 0, start + count <= frames else { throw CocoaError(.fileReadCorruptFile) }
            let n = vDSP_Length(count * 2)
            note.withUnsafeBytes { raw in
                let samples = raw.bindMemory(to: Int16.self)
                vDSP_vflt16(samples.baseAddress! + Self.header.count / 2, 1, &scratch, 1, n)
            }
            if count < Self.frames {
                let fade = min(count, Self.rate / 5)
                for i in 0..<fade {
                    let j = (count - 1 - i) * 2
                    let scale = Float(i) / Float(fade)
                    scratch[j] *= scale
                    scratch[j + 1] *= scale
                }
            }
            var gain = Float(cue.gain)
            mix.withUnsafeMutableBufferPointer { buffer in
                let out = buffer.baseAddress! + start * 2
                vDSP_vsma(scratch, 1, &gain, out, 1, out, 1, n)
            }
        }
        var pcm = [Int16](repeating: 0, count: mix.count)
        vDSP_vfix16(mix, 1, &pcm, 1, vDSP_Length(mix.count))
        var data = Self.waveHeader(frames: frames)
        pcm.withUnsafeBytes { data.append(contentsOf: $0) }
        return data
    }

    private static func waveHeader(frames: Int) -> Data {
        var data = Data()
        func tag(_ value: String) { data.append(contentsOf: value.utf8) }
        func number<T: FixedWidthInteger>(_ value: T) {
            var n = value.littleEndian
            withUnsafeBytes(of: &n) { data.append(contentsOf: $0) }
        }
        tag("RIFF"); number(UInt32(36 + frames * 4)); tag("WAVEfmt ")
        number(UInt32(16)); number(UInt16(1)); number(UInt16(2))
        number(UInt32(rate)); number(UInt32(rate * 4)); number(UInt16(4)); number(UInt16(16))
        tag("data"); number(UInt32(frames * 4))
        return data
    }

    @discardableResult
    func play(_ hz: Int, side: Int, level gain: Float) -> Bool {
        voices.removeAll { !$0.isPlaying }
        guard let data = try? recording(hz: hz, side: side),
              let player = try? AVAudioPlayer(data: data, fileTypeHint: "com.microsoft.waveform-audio")
        else { return false }
        player.volume = level * gain
        voices.append(player)
        return player.play()
    }

    func clear() {
        voices.forEach { $0.stop() }
        voices.removeAll()
    }
}
