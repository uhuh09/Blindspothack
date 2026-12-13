import AVFAudio
import XCTest
@testable import Cove

final class AcousticTests: XCTestCase {
    func testGuideNeedsTheSameOutputAndConnectionAtConfirmationAndPlayback() {
        var consent = Sound.VoiceConsent()
        let first = consent.route("first")
        let swap = consent.route("another headset with the same display name")
        consent.confirm(first, current: swap)
        XCTAssertFalse(consent.allows(swap))
        XCTAssertFalse(consent.allows(first))
        consent.confirm(first, current: first)
        XCTAssertTrue(consent.allows(first))
        XCTAssertFalse(consent.allows(nil))
        XCTAssertFalse(consent.allows(swap))
        consent.revoke()
        let reconnected = consent.route("first")
        consent.confirm(first, current: reconnected)
        XCTAssertFalse(consent.allows(reconnected))
        XCTAssertFalse(consent.allows(first))
        consent.confirm(reconnected, current: reconnected)
        XCTAssertTrue(consent.allows(reconnected))
    }

    func testEachScoreLeavesTheRoomClearAndFitsSpokenClips() throws {
        let chimes = Chimes()
        for length in [30, 90, 180] {
            for spatial in [false, true] {
                for spoken in [false, true] {
                    let plan = CuePlan(duration: length, spatial: spatial, spoken: spoken)
                    let track = try chimes.render(plan)
                    XCTAssertEqual(track.count, 44 + length * 24_000 * 4)
                    func checkQuiet(_ start: Double, _ end: Double) {
                        let lower = 44 + Int((start * 24_000).rounded()) * 4
                        let upper = 44 + Int((end * 24_000).rounded()) * 4
                        // Compare the actual mixed stereo frames, including tails.
                        XCTAssertEqual(track[lower..<upper], Data(count: upper - lower))
                    }
                    checkQuiet(plan.third * 2 - 0.55, spoken ? plan.length : plan.length - 2.65)
                    if spoken {
                        checkQuiet(0, 3)
                        checkQuiet(plan.third - 0.2, plan.third + 4.5)
                    }
                }
            }
        }
        // Even the last accepted delivery (<0.5 s late) fits before the next event.
        for (name, slot) in [("chime", 3.0), ("hands", 4.5), ("color", 4.5),
                             ("feet", 4.5), ("room", 7.35), ("finish", 2.65)] {
            let url = try XCTUnwrap(Bundle.main.url(forResource: name, withExtension: "mp3"))
            let player = try AVAudioPlayer(contentsOf: url)
            XCTAssertLessThan(player.duration + 0.5, slot, name)
        }
    }

    func testLateralNotesAreMirroredAndAllCenteredSamplesMatch() throws {
        let chimes = Chimes()
        for hz in [220, 247, 262, 294, 330, 370, 392] {
            let center = try chimes.recording(hz: hz, side: 0)
            XCTAssertTrue(center.withUnsafeBytes { raw in
                let pcm = raw.bindMemory(to: Int16.self)
                return stride(from: 22, to: pcm.count, by: 2).allSatisfy { pcm[$0] == pcm[$0+1] }
            })
            if ![330, 370, 392].contains(hz) { continue }
            let left = try chimes.recording(hz: hz, side: -1)
            let right = try chimes.recording(hz: hz, side: 1)
            XCTAssertNotEqual(left, right)
            XCTAssertTrue(left.withUnsafeBytes { lraw in
                right.withUnsafeBytes { rraw in
                    let l = lraw.bindMemory(to: Int16.self), r = rraw.bindMemory(to: Int16.self)
                    return (22..<l.count).allSatisfy { l[$0] == r[$0 ^ 1] }
                }
            })
        }
    }

    func testMissingAcousticAssetDoesNotSubstituteAnOscillator() throws {
        let empty = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let chimes = Chimes(directory: empty)
        XCTAssertThrowsError(try chimes.render(CuePlan()))
        XCTAssertThrowsError(try chimes.recording(hz: 330, side: 2))
    }
}
