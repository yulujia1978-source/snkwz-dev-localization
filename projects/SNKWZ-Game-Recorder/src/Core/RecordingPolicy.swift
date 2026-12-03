import Foundation

public struct VideoMode: Hashable, Sendable, Identifiable {
    public let width: Int
    public let height: Int
    public let timeValue: Int64
    public let timeScale: Int32

    public init(_ width: Int, _ height: Int, _ timeValue: Int64, _ timeScale: Int32) {
        self.width = width
        self.height = height
        var numerator = timeValue
        var denominator = Int64(timeScale)
        while denominator != 0 {
            (numerator, denominator) = (denominator, numerator % denominator)
        }
        let divisor = max(1, numerator)
        self.timeValue = timeValue / divisor
        self.timeScale = Int32(Int64(timeScale) / divisor)
    }

    public var fps: Double { Double(timeScale) / Double(timeValue) }
    public var fpsLabel: String {
        fps.rounded() == fps ? String(Int(fps)) : String(format: "%.2f", locale: Locale(identifier: "en_US_POSIX"), fps)
    }
    public var id: Self { self }
    public var label: String { "\(width) × \(height) · \(fpsLabel) FPS" }

    public static let preferred = Self(1920, 1080, 1, 60)
    public static let simulated = [preferred, Self(1280, 720, 1, 30)]

    public static func eligibleSize(_ width: Int, _ height: Int) -> Bool {
        (2...1920).contains(width) && (2...1080).contains(height)
            && width.isMultiple(of: 2) && height.isMultiple(of: 2)
    }

    public static func ordered(_ modes: [Self]) -> [Self] {
        Array(Set(modes)).sorted {
            if $0.width * $0.height != $1.width * $1.height {
                return $0.width * $0.height > $1.width * $1.height
            }
            if $0.fps != $1.fps { return $0.fps > $1.fps }
            return $0.width > $1.width
        }
    }

    public static func rates(from minimum: Self, through maximum: Self) -> [Self] {
        guard minimum.fps > 0, minimum.fps <= maximum.fps, minimum.fps <= 60 else { return [] }
        let cadence: [(Int64, Int32)] = [
            (1, 60), (1001, 60_000), (1, 50), (1, 48), (1, 30), (1001, 30_000),
            (1, 25), (1, 24), (1001, 24_000), (1, 20), (1, 15), (1, 10), (1, 5)
        ]
        let standard = cadence.map { Self(minimum.width, minimum.height, $0.0, $0.1) }
        // Prefer conventional rational durations when an endpoint is effectively identical.
        return ordered((standard + [minimum, maximum])
            .filter { $0.fps >= minimum.fps && $0.fps <= maximum.fps && $0.fps <= 60 })
            .reduce(into: []) { result, mode in
                if !result.contains(where: { abs($0.fps - mode.fps) < 0.00001 }) { result.append(mode) }
            }
    }
}

public enum AudioSource: CaseIterable, Sendable {
    case game, microphone
}

public struct AudioControl: Sendable {
    public var gain: Float
    public var muted: Bool

    public init(gain: Float = 1, muted: Bool = false) {
        self.gain = gain
        self.muted = muted
    }

    public var multiplier: Float { muted ? 0 : min(1, max(0, gain)) }
}

public func isGC553G2(_ name: String) -> Bool {
    let normalized = name.lowercased().filter { $0.isLetter || $0.isNumber }
    return normalized.contains("gc553g2") || normalized.contains("livegamerultra21")
}

public struct AudioTimeline {
    public static let sampleRate = 48_000
    public static let capacity = sampleRate * 2
    public private(set) var cursor: Int64 = 0
    private var lastEnd: [AudioSource: Int64] = [:]
    private var left = [Float](repeating: 0, count: capacity)
    private var right = [Float](repeating: 0, count: capacity)

    public init() {}

    // Inputs are already in the host clock domain and converted to 48 kHz stereo.
    @discardableResult
    public mutating func add(_ source: AudioSource, at position: Int64,
                             left inputLeft: UnsafeBufferPointer<Float>,
                             right inputRight: UnsafeBufferPointer<Float>, gain: Float) -> Int {
        let count = min(inputLeft.count, inputRight.count)
        // Very small timestamp rounding gaps are expected after sample-rate conversion.
        var start = position
        if let end = lastEnd[source], position >= end, position - end <= 2 { start = end }
        let first = max(start, cursor, lastEnd[source] ?? start)
        let end = min(start + Int64(count), cursor + Int64(Self.capacity))
        guard first < end else { return 0 }
        lastEnd[source] = end
        for frame in first..<end {
            let index = Int(frame % Int64(Self.capacity))
            let offset = Int(frame - start)
            left[index] += inputLeft[offset] * gain
            right[index] += inputRight[offset] * gain
        }
        return Int(end - first)
    }

    public mutating func read(into output: UnsafeMutableBufferPointer<Float>, frames: Int) {
        precondition(frames >= 0 && frames <= Self.capacity && output.count >= frames * 2)
        for frame in 0..<frames {
            let index = Int((cursor + Int64(frame)) % Int64(Self.capacity))
            output[frame * 2] = min(1, max(-1, left[index]))
            output[frame * 2 + 1] = min(1, max(-1, right[index]))
            left[index] = 0
            right[index] = 0
        }
        cursor += Int64(frames)
    }
}
