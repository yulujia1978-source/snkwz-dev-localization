import AVFoundation
import CoreMedia
import RecorderCore

let stereoRate = Double(AudioTimeline.sampleRate)
let stereoFloat = AVAudioFormat(standardFormatWithSampleRate: stereoRate, channels: 2)!

final class AudioNormalizer {
    private var inputFormat: AVAudioFormat?
    private var converter: AVAudioConverter?
    private(set) var formatRevision = 0

    func convert(_ sample: CMSampleBuffer) -> AVAudioPCMBuffer? {
        guard let description = CMSampleBufferGetFormatDescription(sample),
              let stream = CMAudioFormatDescriptionGetStreamBasicDescription(description),
              stream.pointee.mFormatID == kAudioFormatLinearPCM,
              stream.pointee.mSampleRate.isFinite, stream.pointee.mSampleRate > 0 else { return nil }
        let format = AVAudioFormat(cmAudioFormatDescription: description)
        let count = CMSampleBufferGetNumSamples(sample)
        guard (1...65_536).contains(count),
              let input = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: AVAudioFrameCount(count)) else { return nil }
        input.frameLength = AVAudioFrameCount(count)
        guard CMSampleBufferCopyPCMDataIntoAudioBufferList(sample, at: 0, frameCount: Int32(count),
                                                           into: input.mutableAudioBufferList) == noErr else { return nil }
        return convert(input)
    }

    func convert(_ input: AVAudioPCMBuffer) -> AVAudioPCMBuffer? {
        let format = input.format
        if inputFormat != format {
            inputFormat = format
            formatRevision += 1
            converter = format == stereoFloat ? nil : AVAudioConverter(from: format, to: stereoFloat)
            converter?.primeMethod = .none
            if format.channelCount == 1 { converter?.channelMap = [0, 0] }
        }
        if format == stereoFloat { return input }
        let capacity = ceil(Double(input.frameLength) * stereoRate / format.sampleRate) + 32
        guard capacity.isFinite, (1...262_144).contains(capacity),
              let converter,
              let output = AVAudioPCMBuffer(pcmFormat: stereoFloat,
                                            frameCapacity: AVAudioFrameCount(capacity)) else { return nil }
        var supplied = false
        var error: NSError?
        let status = converter.convert(to: output, error: &error) { _, state in
            if supplied {
                state.pointee = .noDataNow
                return nil
            }
            supplied = true
            state.pointee = .haveData
            return input
        }
        guard status != .error, output.frameLength > 0 else { return nil }
        return output
    }
}

final class GameMonitor {
    private let queue: DispatchQueue
    private let engine = AVAudioEngine()
    private let player = AVAudioPlayerNode()
    private var observer: NSObjectProtocol?
    private var pending = 0
    private var generation = 0

    init(queue: DispatchQueue) {
        self.queue = queue
        engine.attach(player)
        engine.connect(player, to: engine.mainMixerNode, format: stereoFloat)
        observer = NotificationCenter.default.addObserver(forName: .AVAudioEngineConfigurationChange,
                                                          object: engine, queue: nil) { [weak self] _ in
            self?.queue.async { [weak self] in self?.stop() }
        }
    }

    deinit {
        if let observer { NotificationCenter.default.removeObserver(observer) }
    }

    func stop() {
        generation += 1
        pending = 0
        player.stop()
        engine.stop()
    }

    func playClip(_ mono: [Float]) throws {
        stop()
        guard !mono.isEmpty,
              let buffer = AVAudioPCMBuffer(pcmFormat: stereoFloat, frameCapacity: AVAudioFrameCount(mono.count)),
              let channels = buffer.floatChannelData else { return }
        buffer.frameLength = AVAudioFrameCount(mono.count)
        for (index, sample) in mono.enumerated() {
            channels[0][index] = sample
            channels[1][index] = sample
        }
        player.volume = 1
        try engine.start()
        let batch = generation
        player.scheduleBuffer(buffer, completionCallbackType: .dataPlayedBack) { [weak self] _ in
            self?.queue.async { [weak self] in
                guard let self, generation == batch else { return }
                stop()
            }
        }
        player.play()
    }

    func enqueue(_ buffer: AVAudioPCMBuffer, gain: Float) throws {
        player.volume = gain
        if !engine.isRunning { try engine.start() }
        let frames = Int(buffer.frameLength)
        guard pending + frames <= 9_600 else { return }
        pending += frames
        let batch = generation
        player.scheduleBuffer(buffer, completionCallbackType: .dataPlayedBack) { [weak self] _ in
            self?.queue.async { [weak self] in
                guard let self, generation == batch else { return }
                pending -= frames
            }
        }
        if !player.isPlaying { player.play() }
    }
}
