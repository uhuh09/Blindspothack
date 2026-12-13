import XCTest
@testable import Cove

final class LandingPreferencesTests: XCTestCase {
    @MainActor func testSingleControlAndMenuAcrossPlaybackStates() {
        let session = Session(persist: false)
        session.options = Preferences(duration: 30, mode: .silent, anchor: .color)
        session.sceneChanged(.active)
        defer { session.home() }
        XCTAssertEqual(session.primaryAction, .start)
        session.performPrimaryAction()
        XCTAssertEqual(session.primaryAction, .stop)
        XCTAssertNil(session.sheet)
        session.present(.menu)
        XCTAssertEqual(session.phase, .playing)
        session.pause()
        session.sheet = nil
        XCTAssertEqual(session.primaryAction, .resume)
        session.performPrimaryAction()
        XCTAssertEqual(session.primaryAction, .stop)
        session.performPrimaryAction()
        XCTAssertEqual(session.phase, .home)
        session.performPrimaryAction()
        session.finish()
        XCTAssertEqual(session.primaryAction, .start)
        session.performPrimaryAction()
        XCTAssertEqual(session.phase, .playing)
        XCTAssertEqual(session.step, 0)
        XCTAssertTrue(session.silent)
        session.present(.menu)
        session.sceneChanged(.background)
        XCTAssertNil(session.sheet)
        XCTAssertEqual(session.phase, .paused)
    }

    @MainActor func testMutedOptionsCannotAuthorizeVoice() {
        let session = Session(persist: false)
        session.options.mode = .taps
        session.present(.menu)
        session.enableVoice(for: Sound.VoiceRoute(uid: "headset", revision: 0))
        XCTAssertFalse(session.voice)
        XCTAssertEqual(session.sheet, .menu)
    }

    @MainActor func testSavedChoicesDriveTheNextStartWithoutRestoringVoice() async throws {
        let name = "CoveLandingTests." + UUID().uuidString
        let store = try XCTUnwrap(UserDefaults(suiteName: name))
        defer { store.removePersistentDomain(forName: name) }
        XCTAssertEqual(Preferences.load(from: store).mode, .spatial)
        for mode in [OutputMode.centered, .taps, .spatial, .silent] {
            Preferences(duration: 30, mode: mode, anchor: .color, volume: 0.24, ripples: false).save(to: store)
            let reopened = try XCTUnwrap(UserDefaults(suiteName: name))
            let restored = Preferences.load(from: reopened)
            XCTAssertEqual(restored.duration, 30)
            XCTAssertEqual(restored.mode, mode)
            XCTAssertEqual(restored.anchor, .color)
            XCTAssertEqual(restored.volume, 0.24)
            XCTAssertFalse(restored.ripples)
            let session = Session(persist: false)
            defer { session.home() }
            session.options = restored
            XCTAssertEqual(session.phase, .home)
            XCTAssertNil(session.sound.playhead)
            XCTAssertFalse(session.voice)
            if mode.muted {
                session.start()
                XCTAssertEqual(session.phase, .playing)
                XCTAssertTrue(session.silent)
                XCTAssertEqual(session.stepLength, 10)
                XCTAssertNil(session.sound.playhead)
                session.play(1)
                XCTAssertEqual(session.instruction.0, Anchor.color.title)
            }
        }
    }

    func testOnlyAnExplicitBooleanCanRestoreOptionalPhoneTaps() throws {
        let name = "CoveLandingTests." + UUID().uuidString
        let store = try XCTUnwrap(UserDefaults(suiteName: name))
        defer { store.removePersistentDomain(forName: name) }
        XCTAssertFalse(Preferences.loadPhoneTaps(from: store))
        for invalid in ["YES", "true", "1", 1, 2, 0.3, Data()] as [Any] {
            store.set(invalid, forKey: "cove.phoneTaps")
            XCTAssertFalse(Preferences.loadPhoneTaps(from: store))
        }
        for enabled in [true, false] {
            store.set(enabled, forKey: "cove.phoneTaps")
            XCTAssertEqual(Preferences.loadPhoneTaps(from: store), enabled)
        }
    }

    func testLegacyAnswersAndVoiceAreNotPartOfSavedOptions() throws {
        let name = "CoveLandingTests." + UUID().uuidString
        let store = try XCTUnwrap(UserDefaults(suiteName: name))
        defer { store.removePersistentDomain(forName: name) }
        for gain: Float in [0.01, 1] {
            let encoded = try JSONEncoder().encode(Preferences(duration: 180, mode: .centered, volume: gain))
            var record = try XCTUnwrap(JSONSerialization.jsonObject(with: encoded) as? [String: Any])
            record["voice"] = true
            record["feedback"] = "Helpful"
            store.set(try JSONSerialization.data(withJSONObject: record), forKey: "cove.options")
            let options = Preferences.load(from: store)
            XCTAssertEqual(options.volume, gain)
            XCTAssertEqual(options.mode, .centered)
            options.save(to: store)
            let saved = try XCTUnwrap(store.data(forKey: "cove.options"))
            let fields = try XCTUnwrap(JSONSerialization.jsonObject(with: saved) as? [String: Any])
            XCTAssertEqual(Set(fields.keys), ["duration", "mode", "anchor", "volume", "ripples"])
        }
    }

    @MainActor func testUnreadableSavedOptionsNeverEnableChimesOrOverwriteTheRecord() throws {
        let name = "CoveLandingTests." + UUID().uuidString
        let store = try XCTUnwrap(UserDefaults(suiteName: name))
        defer { store.removePersistentDomain(forName: name) }
        let records: [Data] = [
            Data("incomplete record".utf8),
            try JSONEncoder().encode(Preferences(duration: 42, mode: .silent)),
            try JSONEncoder().encode(Preferences(volume: 1.5)),
            try JSONEncoder().encode(Preferences(volume: 0)),
            try JSONEncoder().encode(Preferences(volume: 0.001)),
            Data(#"{"duration":30,"mode":"Old","anchor":"feet","volume":0.3,"ripples":true}"#.utf8),
        ]
        for data in records {
            store.set(data, forKey: "cove.options")
            XCTAssertEqual(Preferences.load(from: store).mode, .silent)
            XCTAssertEqual(store.data(forKey: "cove.options"), data)
        }
        store.set("wrong type", forKey: "cove.options")
        XCTAssertEqual(Preferences.load(from: store).mode, .silent)
    }
}
