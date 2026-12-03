import AVFoundation
import CoreMedia
import RecorderCore
import VoiceDSP

enum NoiseReductionMode: Int32, CaseIterable, Identifiable {
    case off, light, standard, strong

    var id: Self { self }
    var label: String {
        switch self {
        case .off: return "关闭"
        case .light: return "轻度降噪"
        case .standard: return "标准降噪"
        case .strong: return "强力降噪"
        }
    }
}

struct VoiceSettings {
    var mode: NoiseReductionMode = .standard
    var gate = true
    var automatic = true
}

struct VoiceBlock {
    let sampleTime: Int64
    let dry: [Float]
    let wet: [Float]
    let fallback: Bool

    var time: CMTime { CMTime(value: sampleTime, timescale: Int32(AudioTimeline.sampleRate)) }
}

final class MicrophoneProcessor {
    static let frameSize = Int(SNKWZ_VOICE_FRAME)
    static let delay = Int64(SNKWZ_VOICE_DELAY)

    private let voice = snkwz_voice_create()
    private var frame = [Float](repeating: 0, count: MicrophoneProcessor.frameSize)
    private var dry = [Float](repeating: 0, count: MicrophoneProcessor.frameSize)
    private var wet = [Float](repeating: 0, count: MicrophoneProcessor.frameSize)
    private var used = 0
    private var nextTime: Int64?
    private var stream: Int?
    private var format: Int?

    deinit { snkwz_voice_destroy(voice) }

    static func sampleTime(_ time: CMTime) -> Int64 {
        CMTimeConvertScale(time, timescale: Int32(AudioTimeline.sampleRate), method: .roundHalfAwayFromZero).value
    }

    func process(_ buffer: AVAudioPCMBuffer, at time: CMTime, stream: Int, format: Int,
                 settings: VoiceSettings, gain: Float, emit: (VoiceBlock) -> Void) {
        guard let channels = buffer.floatChannelData else { return }
        let position = Self.sampleTime(time)
        // Small converter/clock rounding errors must not restart the two-frame lookahead.
        // Pull the projected sample grid toward the source clock by at most one sample per buffer.
        let delta = nextTime.map { position - $0 } ?? 0
        let reset = self.stream != stream || self.format != format || abs(delta) > 48
        if reset {
            self.stream = stream
            self.format = format
            used = 0
            nextTime = position
            snkwz_voice_reset(voice)
        }

        let count = Int(buffer.frameLength)
        let correction = reset ? 0 : (delta > 2 ? 1 : (delta < -2 ? -1 : 0))
        let start = nextTime ?? position
        if voice == nil {
            emit(Self.rawFallback(buffer, at: time, gain: gain))
            return
        }
        for index in 0..<count {
            frame[used] = (channels[0][index] + channels[1][index]) * 0.5
            used += 1
            if used == Self.frameSize {
                let status = snkwz_voice_process(voice, frame, settings.mode.rawValue, settings.gate ? 1 : 0,
                                                 settings.automatic ? 1 : 0, gain, &dry, &wet)
                if status != 0 {
                    let first = start + Int64(index + 1 - Self.frameSize) - Self.delay
                    emit(VoiceBlock(sampleTime: first, dry: dry, wet: wet, fallback: status < 0))
                }
                used = 0
            }
        }
        nextTime = start + Int64(count + correction)
    }

    static func rawFallback(_ buffer: AVAudioPCMBuffer, at time: CMTime, gain: Float) -> VoiceBlock {
        guard let channels = buffer.floatChannelData else {
            return VoiceBlock(sampleTime: sampleTime(time), dry: [], wet: [], fallback: true)
        }
        let dry: [Float] = (0..<Int(buffer.frameLength)).map {
            let sample = (channels[0][$0] + channels[1][$0]) * 0.5
            return sample.isFinite ? min(1, max(-1, sample)) : 0
        }
        return VoiceBlock(sampleTime: sampleTime(time), dry: dry, wet: dry.map { $0 * gain }, fallback: true)
    }
}

struct VoiceComparison {
    static let capacity = AudioTimeline.sampleRate * 3
    var dry: [Float] = []
    var wet: [Float] = []

    mutating func append(_ block: VoiceBlock, startingAt start: CMTime) {
        let startSample = MicrophoneProcessor.sampleTime(start)
        let offset = max(0, startSample - block.sampleTime)
        let end = min(Int64(block.dry.count), startSample + Int64(Self.capacity) - block.sampleTime)
        guard offset < end else { return }
        let first = Int(offset)
        let length = min(Self.capacity - dry.count, Int(end - offset))
        guard length > 0 else { return }
        dry.append(contentsOf: block.dry[first..<(first + length)])
        wet.append(contentsOf: block.wet[first..<(first + length)])
    }

    var peak: Float? { dry.lazy.map { abs($0) }.max() }
}
