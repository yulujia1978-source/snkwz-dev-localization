import AVFoundation
import CoreMedia
import RecorderCore
import VideoToolbox

struct RecorderError: LocalizedError {
    let message: String
    init(_ message: String) { self.message = message }
    var errorDescription: String? { message }
}

let hostClock = CMClockGetHostTimeClock()

final class MP4Recorder {
    let destination: URL
    private let partial: URL
    private let mode: VideoMode
    private let writer: AVAssetWriter
    private let video: AVAssetWriterInput
    private let audio: AVAssetWriterInput
    private let pcm: AVAudioPCMBuffer
    private let pcmDescription: CMAudioFormatDescription
    private let queue: DispatchQueue
    private var timeline = AudioTimeline()

    private(set) var origin: CMTime?
    private(set) var latestVideo: CMTime?
    private(set) var droppedVideo = 0
    private(set) var lateAudio = 0

    init(directory: URL, mode: VideoMode, simulated: Bool, queue: DispatchQueue) throws {
        self.mode = mode
        self.queue = queue
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "yyyy-MM-dd_HH-mm-ss"
        let prefix = simulated ? "SNKWZ-模拟" : "SNKWZ"
        let name = "\(prefix)_\(formatter.string(from: Date()))_\(UUID().uuidString.prefix(8))"
        destination = directory.appendingPathComponent(name + ".mp4")
        partial = directory.appendingPathComponent(name + ".partial.mp4")
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        writer = try AVAssetWriter(outputURL: partial, fileType: .mp4)

        let videoSettings: [String: Any] = [
            AVVideoCodecKey: AVVideoCodecType.h264,
            AVVideoWidthKey: mode.width,
            AVVideoHeightKey: mode.height,
            AVVideoEncoderSpecificationKey: [kVTVideoEncoderSpecification_RequireHardwareAcceleratedVideoEncoder as String: true],
            AVVideoCompressionPropertiesKey: [
                AVVideoAverageBitRateKey: 20_000_000,
                AVVideoAllowFrameReorderingKey: false,
                AVVideoMaxKeyFrameIntervalDurationKey: 2
            ]
        ]
        let audioSettings: [String: Any] = [
            AVFormatIDKey: kAudioFormatMPEG4AAC,
            AVSampleRateKey: stereoRate,
            AVNumberOfChannelsKey: 2,
            AVEncoderBitRateKey: 320_000
        ]
        let pcmFormat = AVAudioFormat(commonFormat: .pcmFormatFloat32, sampleRate: stereoRate,
                                      channels: 2, interleaved: true)!
        pcm = AVAudioPCMBuffer(pcmFormat: pcmFormat, frameCapacity: 1_024)!
        pcmDescription = pcmFormat.formatDescription
        guard writer.canApply(outputSettings: videoSettings, forMediaType: .video),
              writer.canApply(outputSettings: audioSettings, forMediaType: .audio) else {
            throw RecorderError("系统无法使用所选格式进行 Apple 硬件 H.264 或 AAC 编码。")
        }
        video = AVAssetWriterInput(mediaType: .video, outputSettings: videoSettings)
        audio = AVAssetWriterInput(mediaType: .audio, outputSettings: audioSettings, sourceFormatHint: pcmDescription)
        video.expectsMediaDataInRealTime = true
        audio.expectsMediaDataInRealTime = true
        guard writer.canAdd(video), writer.canAdd(audio) else {
            throw RecorderError("无法建立 MP4 视频和音频轨道。")
        }
        writer.add(video)
        writer.add(audio)
    }

    func videoSample(_ sample: CMSampleBuffer, at hostTime: CMTime) throws {
        guard hostTime.isNumeric,
              let frame = CMSampleBufferGetImageBuffer(sample),
              CVPixelBufferGetWidth(frame) == mode.width,
              CVPixelBufferGetHeight(frame) == mode.height else {
            throw RecorderError("视频实际尺寸或时间戳与当前录制格式不符。")
        }
        if origin == nil {
            guard writer.startWriting() else { throw failure("无法启动 MP4 写入，请检查编码器及目录权限。") }
            writer.startSession(atSourceTime: .zero)
            origin = hostTime
        }
        let relative = hostTime - origin!
        if let latestVideo, relative <= latestVideo { droppedVideo += 1; return }
        guard writer.status == .writing else { throw failure("视频写入中断。") }
        guard video.isReadyForMoreMediaData else { droppedVideo += 1; return }
        var timing = CMSampleTimingInfo(duration: CMTime(value: mode.timeValue, timescale: mode.timeScale),
                                        presentationTimeStamp: relative, decodeTimeStamp: .invalid)
        var copy: CMSampleBuffer?
        let status = CMSampleBufferCreateCopyWithNewTiming(allocator: kCFAllocatorDefault, sampleBuffer: sample,
                                                            sampleTimingEntryCount: 1, sampleTimingArray: &timing,
                                                            sampleBufferOut: &copy)
        guard status == noErr, let copy, video.append(copy) else { throw failure("无法写入视频帧。") }
        latestVideo = relative
        // Keep a short window for differently buffered USB and Bluetooth inputs.
        let target = frames(for: relative) - 12_000
        _ = try flushAudio(through: target, includeRemainder: false)
        if target - timeline.cursor > 48_000 {
            throw RecorderError("音频写入积压超过 1 秒，录制已中断。")
        }
    }

    func audioSample(_ buffer: AVAudioPCMBuffer, source: AudioSource, at hostTime: CMTime, gain: Float) {
        guard let channels = buffer.floatChannelData else { return }
        let count = Int(buffer.frameLength)
        mix(source, at: hostTime, left: UnsafeBufferPointer(start: channels[0], count: count),
            right: UnsafeBufferPointer(start: channels[1], count: count), gain: gain)
    }

    func microphoneSample(_ samples: [Float], at time: CMTime, gain: Float) {
        samples.withUnsafeBufferPointer { mix(.microphone, at: time, left: $0, right: $0, gain: gain) }
    }

    private func mix(_ source: AudioSource, at hostTime: CMTime, left: UnsafeBufferPointer<Float>,
                     right: UnsafeBufferPointer<Float>, gain: Float) {
        guard let origin, hostTime.isNumeric else { return }
        let position = frames(for: hostTime - origin)
        let count = left.count
        guard position + Int64(count) > 0 else { return }
        let written = timeline.add(source, at: position, left: left, right: right, gain: gain)
        if written < count, timeline.cursor > 0,
           position < timeline.cursor || position + Int64(count) > timeline.cursor + Int64(AudioTimeline.capacity) {
            lateAudio += 1
        }
    }

    func captureDroppedFrame() { droppedVideo += 1 }

    func finish(completion: @escaping (Result<URL, Error>) -> Void) {
        guard let latestVideo else {
            if writer.status == .writing { writer.cancelWriting() }
            try? FileManager.default.removeItem(at: partial)
            completion(.failure(RecorderError("未收到可写入的视频帧，未保存录制。")))
            return
        }
        let end = latestVideo + CMTime(value: mode.timeValue, timescale: mode.timeScale)
        finishAudio(end: end, deadline: .now() + 2, completion: completion)
    }

    func abort(_ error: Error) -> Error {
        if writer.status == .writing { writer.cancelWriting() }
        return recoveryMessage(error)
    }

    private func finishAudio(end: CMTime, deadline: DispatchTime,
                             completion: @escaping (Result<URL, Error>) -> Void) {
        do {
            guard writer.status == .writing else { throw failure("录制无法完成。") }
            if try !flushAudio(through: frames(for: end), includeRemainder: true) {
                guard DispatchTime.now() < deadline else { throw RecorderError("等待音频写入超时。") }
                queue.asyncAfter(deadline: .now() + 0.02) { self.finishAudio(end: end, deadline: deadline, completion: completion) }
                return
            }
            writer.endSession(atSourceTime: end)
            video.markAsFinished()
            audio.markAsFinished()
            writer.finishWriting {
                self.queue.async {
                    do {
                        guard self.writer.status == .completed else { throw self.failure("无法完成 MP4 封装。") }
                        try FileManager.default.moveItem(at: self.partial, to: self.destination)
                        completion(.success(self.destination))
                    } catch {
                        completion(.failure(self.recoveryMessage(error)))
                    }
                }
            }
        } catch {
            completion(.failure(abort(error)))
        }
    }

    private func frames(for time: CMTime) -> Int64 {
        CMTimeConvertScale(time, timescale: Int32(AudioTimeline.sampleRate), method: .roundHalfAwayFromZero).value
    }

    private func flushAudio(through target: Int64, includeRemainder: Bool) throws -> Bool {
        while target > timeline.cursor {
            let count = Int(min(1_024, target - timeline.cursor))
            if count < 1_024, !includeRemainder { return true }
            guard audio.isReadyForMoreMediaData else { return false }
            let pts = CMTime(value: timeline.cursor, timescale: Int32(AudioTimeline.sampleRate))
            pcm.frameLength = AVAudioFrameCount(count)
            let data = pcm.mutableAudioBufferList.pointee.mBuffers.mData!.assumingMemoryBound(to: Float.self)
            timeline.read(into: UnsafeMutableBufferPointer(start: data, count: count * 2), frames: count)
            var sample: CMSampleBuffer?
            let status = CMAudioSampleBufferCreateWithPacketDescriptions(
                allocator: kCFAllocatorDefault, dataBuffer: nil, dataReady: false,
                makeDataReadyCallback: nil, refcon: nil, formatDescription: pcmDescription,
                sampleCount: count, presentationTimeStamp: pts, packetDescriptions: nil, sampleBufferOut: &sample)
            guard status == noErr, let sample,
                  CMSampleBufferSetDataBufferFromAudioBufferList(sample, blockBufferAllocator: kCFAllocatorDefault,
                      blockBufferMemoryAllocator: kCFAllocatorDefault, flags: 0, bufferList: pcm.audioBufferList) == noErr,
                  CMSampleBufferSetDataReady(sample) == noErr,
                  audio.append(sample) else { throw failure("无法写入混音音轨。") }
        }
        return true
    }

    private func failure(_ message: String) -> Error {
        RecorderError([message, writer.error?.localizedDescription].compactMap { $0 }.joined(separator: " "))
    }

    private func recoveryMessage(_ error: Error) -> Error {
        guard FileManager.default.fileExists(atPath: partial.path) else { return error }
        return RecorderError("\(error.localizedDescription) 临时文件：\(partial.path)")
    }
}
