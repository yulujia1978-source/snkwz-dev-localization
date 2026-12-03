import RecorderCore
import XCTest

final class RecordingPolicyTests: XCTestCase {
    func testFixed5994DoesNotAdvertiseSixty() {
        let fractional = VideoMode(1920, 1080, 1001, 60_000)
        let rates = VideoMode.rates(from: fractional, through: fractional)
        XCTAssertEqual(rates, [fractional])
        XCTAssertFalse(rates.contains(.preferred))
        XCTAssertEqual(fractional.fpsLabel, "59.94")
        XCTAssertEqual(VideoMode(1920, 1080, 2, 120), .preferred)
    }

    func testVariableRangeNeverSelectsAnUnsupportedRate() {
        let rates = VideoMode.rates(from: VideoMode(1280, 720, 1, 24),
                                    through: VideoMode(1280, 720, 1, 120))
        XCTAssertEqual(rates.first?.fps, 60)
        XCTAssertEqual(rates.last?.fps, 24)
        XCTAssertTrue(rates.allSatisfy { (24...60).contains($0.fps) })
        XCTAssertTrue(VideoMode.rates(from: VideoMode(1920, 1080, 1, 120),
                                     through: VideoMode(1920, 1080, 1, 120)).isEmpty)
        XCTAssertFalse(VideoMode.eligibleSize(3840, 2160))
        XCTAssertFalse(VideoMode.eligibleSize(1281, 720))
    }

    func testNameAndIndependentGains() {
        XCTAssertTrue(isGC553G2("AVerMedia Live Gamer ULTRA 2.1"))
        XCTAssertTrue(isGC553G2("GC553G2 Audio"))
        XCTAssertFalse(isGC553G2("Live Gamer ULTRA GC553"))
        XCTAssertEqual(AudioControl(gain: 0.65).multiplier, 0.65)
        XCTAssertEqual(AudioControl(gain: 0.5, muted: true).multiplier, 0)
    }

    func testMixByTimestampWithIndependentGainClippingAndSilence() {
        var timeline = AudioTimeline()
        add(&timeline, .game, 0, left: [1, 1, 1, 1], right: [0.5, 0.5, 0.5, 0.5], gain: 0.5)
        add(&timeline, .microphone, 2, left: [1, 1], right: [-1, -1], gain: 0.75)
        let samples = read(&timeline, frames: 5)
        XCTAssertEqual(samples, [0.5, 0.25, 0.5, 0.25, 1, -0.5, 1, -0.5, 0, 0])
        XCTAssertEqual(timeline.cursor, 5)
    }

    func testOutOfOrderAndOutOfWindowAudioDoesNotOverwriteNewerSamples() {
        var timeline = AudioTimeline()
        _ = read(&timeline, frames: 4)
        add(&timeline, .game, 4, left: [0.5, 0.5, 0.5, 0.5], right: [0, 0, 0, 0], gain: 1)
        add(&timeline, .game, 4, left: [1, 1, 1, 1], right: [0, 0, 0, 0], gain: 1)
        add(&timeline, .microphone, 4 + Int64(AudioTimeline.capacity), left: [1], right: [1], gain: 1)
        XCTAssertEqual(read(&timeline, frames: 5), [0.5, 0, 0.5, 0, 0.5, 0, 0.5, 0, 0, 0])
    }

    func testCaptureBeforeOriginAndRingWrap() {
        var timeline = AudioTimeline()
        add(&timeline, .game, -2, left: [1, 1, 0.25, 0.25], right: [1, 1, 0.5, 0.5], gain: 1)
        XCTAssertEqual(read(&timeline, frames: 2), [0.25, 0.5, 0.25, 0.5])
        _ = read(&timeline, frames: AudioTimeline.capacity - 3)
        let start = timeline.cursor
        add(&timeline, .game, start, left: [0.25, 0.5], right: [0.75, 1], gain: 1)
        XCTAssertEqual(read(&timeline, frames: 3), [0.25, 0.75, 0.5, 1, 0, 0])
    }

    private func add(_ timeline: inout AudioTimeline, _ source: AudioSource, _ time: Int64,
                     left: [Float], right: [Float], gain: Float) {
        _ = left.withUnsafeBufferPointer { l in
            right.withUnsafeBufferPointer { r in
                timeline.add(source, at: time, left: l, right: r, gain: gain)
            }
        }
    }

    private func read(_ timeline: inout AudioTimeline, frames: Int) -> [Float] {
        var buffer = [Float](repeating: 0, count: frames * 2)
        buffer.withUnsafeMutableBufferPointer { timeline.read(into: $0, frames: frames) }
        return buffer
    }
}
