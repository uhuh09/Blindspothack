#if DEBUG && (targetEnvironment(simulator) || os(macOS))
/// Offline only. The extra measurement can veto a request, never create one.
enum VariabilityReplay: String, CaseIterable {
    case original, drop30, drop50

    struct Sample {
        var start: Int
        var end: Int
        var received: Int
        var milliseconds: Double
    }

    func evaluate(_ windows: [WristSignalReplay.Window], referenceBPM: Double?,
                  sdnn: Sample?, referenceMS: Double?) -> WristSignalReplay.Decision {
        let original = WristSignalReplay.evaluate(windows, reference: referenceBPM)
        guard self != .original else { return original }

        // Count complete observations consistently even when the first rule would say no.
        guard let last = windows.last, let sdnn, let referenceMS,
              referenceMS.isFinite, referenceMS > 0,
              sdnn.milliseconds.isFinite, sdnn.milliseconds > 0,
              sdnn.start >= 0, sdnn.end >= sdnn.start, sdnn.end == last.end,
              sdnn.end - sdnn.start == 60, sdnn.received >= sdnn.end,
              sdnn.received - sdnn.end <= 30 else { return .unavailable }

        guard case .ask(let received) = original else { return original }
        let fraction = self == .drop30 ? 0.70 : 0.50
        guard sdnn.milliseconds <= referenceMS * fraction else { return .noMatch }
        return .ask(receivedAt: max(received, sdnn.received))
    }
}
#endif
