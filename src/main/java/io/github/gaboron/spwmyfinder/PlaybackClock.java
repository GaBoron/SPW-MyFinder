package io.github.gaboron.spwmyfinder;

/** An immutable anchor travels with the line from the host to the Win32 drawing thread. */
record PlaybackClock(long positionMs, long sampledNs, boolean playing) {
    static final PlaybackClock INITIAL = new PlaybackClock(-1, 0, true);

    long at(long nowNs) {
        if (!playing || positionMs < 0) return positionMs;
        return positionMs + Math.max(0, (nowNs - sampledNs) / 1_000_000L);
    }

    PlaybackClock withPlaying(boolean value, long nowNs) {
        return value == playing ? this : new PlaybackClock(at(nowNs), nowNs, value);
    }

    PlaybackClock withPosition(long ms, long nowNs) {
        return new PlaybackClock(Math.max(0, ms), nowNs, playing);
    }
}
