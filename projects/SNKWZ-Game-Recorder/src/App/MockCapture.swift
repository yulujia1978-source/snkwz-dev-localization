import AVFoundation
import CoreGraphics
import CoreMedia
import RecorderCore

final class MockCapture {
    private let mode: VideoMode
    private let queue: DispatchQueue
    private let video: (CMSampleBuffer, CMTime) -> Void
    private let audio: (AVAudioPCMBuffer, AudioSource, CMTime) -> Void
    private var timer: DispatchSourceTimer?
    private var pool: CVPixelBufferPool?
    private var description: CMVideoFormatDescription?
    private let colorSpace = CGColorSpaceCreateDeviceRGB()
    private let microphoneFormat = AVAudioFormat(standardFormatWithSampleRate: 44_100, channels: 1)!
    private var origin: CMTime = .invalid
    private var currentTick: Int64 = -1
    private var audioChunk: Int64 = 0

    init(mode: VideoMode, queue: DispatchQueue,
         video: @escaping (CMSampleBuffer, CMTime) -> Void,
         audio: @escaping (AVAudioPCMBuffer, AudioSource, CMTime) -> Void) {
        self.mode = mode
        self.queue = queue
        self.video = video
        self.audio = audio
    }

    func start() {
        let attributes: [String: Any] = [
            kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA,
            kCVPixelBufferWidthKey as String: mode.width,
            kCVPixelBufferHeightKey as String: mode.height,
            kCVPixelBufferCGImageCompatibilityKey as String: true,
            kCVPixelBufferCGBitmapContextCompatibilityKey as String: true,
            kCVPixelBufferIOSurfacePropertiesKey as String: [:] as [String: Any]
        ]
        CVPixelBufferPoolCreate(kCFAllocatorDefault, nil, attributes as CFDictionary, &pool)
        origin = CMClockGetTime(hostClock)
        let timer = DispatchSource.makeTimerSource(queue: queue)
        timer.schedule(deadline: .now(), repeating: .milliseconds(8), leeway: .milliseconds(1))
        timer.setEventHandler { [weak self] in self?.tick() }
        timer.resume()
        self.timer = timer
    }

    func stop() {
        timer?.cancel()
        timer = nil
    }

    private func tick() {
        let elapsed = max(0, (CMClockGetTime(hostClock) - origin).seconds)
        let index = Int64(elapsed * mode.fps)
        if index > currentTick {
            currentTick = index
            let time = origin + CMTime(value: index * mode.timeValue, timescale: mode.timeScale)
            if let sample = drawFrame(at: time, tick: index) { video(sample, time) }
        }
        let completedAudio = Int64(elapsed * 50)
        // Skip an excessive backlog after sleep; gaps remain visible on the timestamped timeline.
        audioChunk = max(audioChunk, completedAudio - 5)
        while audioChunk < completedAudio {
            let time = origin + CMTime(value: audioChunk, timescale: 50)
            tone(.game, format: stereoFloat, frequency: 440, level: 0.22, time: time)
            tone(.microphone, format: microphoneFormat, frequency: 660, level: 0.13, time: time)
            audioChunk += 1
        }
    }

    private func tone(_ source: AudioSource, format: AVAudioFormat, frequency: Double, level: Double, time: CMTime) {
        let count = Int(format.sampleRate) / 50
        guard let pcm = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: AVAudioFrameCount(count)),
              let data = pcm.floatChannelData else { return }
        pcm.frameLength = AVAudioFrameCount(count)
        let initialFrame = audioChunk * Int64(count)
        for i in 0..<count {
            let phase = 2 * Double.pi * frequency * Double(initialFrame + Int64(i)) / format.sampleRate
            let envelope = source == .game ? 1 : (sin(Double(initialFrame + Int64(i)) / format.sampleRate * 5) + 1) * 0.4 + 0.2
            var sample = Float(sin(phase) * envelope * level)
            if source == .microphone {
                let offset = initialFrame + Int64(i)
                let noise = Float((UInt64(offset) &* 1_664_525 &+ 1_013_904_223) >> 12 & 1023) / 512 - 1
                let click = offset % 9_700 < 18 ? 0.06 * Float(1 - Double(offset % 9_700) / 18) : 0
                sample += noise * 0.014 + click
            }
            data[0][i] = sample
            if format.channelCount == 2 { data[1][i] = sample * 0.75 }
        }
        audio(pcm, source, time)
    }

    private func drawFrame(at time: CMTime, tick: Int64) -> CMSampleBuffer? {
        guard let pool else { return nil }
        var buffer: CVPixelBuffer?
        // Never allocate an unbounded number of 1080p preview surfaces if a consumer stalls.
        let limits = [kCVPixelBufferPoolAllocationThresholdKey as String: 12] as CFDictionary
        guard CVPixelBufferPoolCreatePixelBufferWithAuxAttributes(kCFAllocatorDefault, pool, limits, &buffer) == noErr,
              let buffer else { return nil }
        let width = CGFloat(mode.width), height = CGFloat(mode.height)
        guard CVPixelBufferLockBaseAddress(buffer, []) == noErr else { return nil }
        do {
            defer { CVPixelBufferUnlockBaseAddress(buffer, []) }
            guard let context = CGContext(data: CVPixelBufferGetBaseAddress(buffer), width: mode.width,
                                          height: mode.height, bitsPerComponent: 8,
                                          bytesPerRow: CVPixelBufferGetBytesPerRow(buffer), space: colorSpace,
                                          bitmapInfo: CGBitmapInfo.byteOrder32Little.rawValue
                                            | CGImageAlphaInfo.premultipliedFirst.rawValue) else { return nil }
            context.setFillColor(red: 0.05, green: 0.08, blue: 0.12, alpha: 1)
            context.fill(CGRect(x: 0, y: 0, width: width, height: height))
            let colors: [(CGFloat, CGFloat, CGFloat)] = [
                (0.71, 0.79, 0.86), (0.88, 0.77, 0.31), (0.28, 0.74, 0.75), (0.31, 0.69, 0.50),
                (0.66, 0.40, 0.73), (0.79, 0.36, 0.40), (0.31, 0.42, 0.75)
            ]
            for (index, color) in colors.enumerated() {
                context.setFillColor(red: color.0, green: color.1, blue: color.2, alpha: 1)
                context.fill(CGRect(x: width * CGFloat(index) / 7, y: height * 0.28,
                                    width: ceil(width / 7), height: height * 0.56))
            }
            let flash = tick.isMultiple(of: Int64(mode.fps.rounded()))
            context.setFillColor(red: flash ? 1 : 0.35, green: flash ? 1 : 0.90, blue: flash ? 1 : 0.66, alpha: 1)
            context.fill(CGRect(x: CGFloat(tick % 120) * (width - 48) / 119,
                                y: height * 0.1, width: 48, height: height * 0.075))
        }
        if description == nil {
            CMVideoFormatDescriptionCreateForImageBuffer(allocator: kCFAllocatorDefault,
                                                         imageBuffer: buffer, formatDescriptionOut: &description)
        }
        guard let description else { return nil }
        var timing = CMSampleTimingInfo(duration: CMTime(value: mode.timeValue, timescale: mode.timeScale),
                                        presentationTimeStamp: time, decodeTimeStamp: .invalid)
        var output: CMSampleBuffer?
        CMSampleBufferCreateReadyWithImageBuffer(allocator: kCFAllocatorDefault, imageBuffer: buffer,
                                                 formatDescription: description, sampleTiming: &timing,
                                                 sampleBufferOut: &output)
        return output
    }
}
