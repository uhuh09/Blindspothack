import MediaPlayer

@MainActor final class MediaControls {
    func bind(_ respond: @escaping (Request) -> Void) {
        let remote = MPRemoteCommandCenter.shared()
        let commands: [(MPRemoteCommand,Request)] = [
            (remote.pauseCommand,.pause), (remote.playCommand,.resume),
            (remote.nextTrackCommand,.next), (remote.previousTrackCommand,.repeatStep),
            (remote.stopCommand,.stop)
        ]
        for (control, action) in commands {
            control.addTarget { _ in
                DispatchQueue.main.async { respond(action) }
                return .success
            }
        }
        remote.togglePlayPauseCommand.addTarget { _ in
            DispatchQueue.main.async {
                respond(remote.pauseCommand.isEnabled ? .pause : .resume)
            }
            return .success
        }
        update(active:false,playing:false,canResume:false,duration:0,position:0)
    }

    func update(active: Bool, playing: Bool, canResume: Bool, duration: Double, position: Double) {
        let remote = MPRemoteCommandCenter.shared()
        remote.pauseCommand.isEnabled = active && playing
        remote.playCommand.isEnabled = active && canResume
        remote.togglePlayPauseCommand.isEnabled = active && (playing || canResume)
        remote.stopCommand.isEnabled = active
        remote.nextTrackCommand.isEnabled = active && playing
        remote.previousTrackCommand.isEnabled = active && playing
        MPNowPlayingInfoCenter.default().nowPlayingInfo = active ? [
            MPMediaItemPropertyTitle: "Cove",
            MPMediaItemPropertyArtist: "Chimes",
            MPMediaItemPropertyPlaybackDuration: duration,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: position,
            MPNowPlayingInfoPropertyPlaybackRate: playing ? 1.0 : 0.0
        ] : nil
    }
}
