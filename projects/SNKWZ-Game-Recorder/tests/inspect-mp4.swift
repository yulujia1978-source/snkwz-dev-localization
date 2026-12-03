import AVFoundation
import CoreMedia
import Foundation

@main
struct InspectMP4 {
    static func main() async throws {
        guard CommandLine.arguments.count == 2 else {
            FileHandle.standardError.write(Data("用法：inspect-mp4 录制文件.mp4\n".utf8))
            exit(2)
        }
        let asset = AVURLAsset(url: URL(fileURLWithPath: CommandLine.arguments[1]))
        let videos = try await asset.loadTracks(withMediaType: .video)
        let audios = try await asset.loadTracks(withMediaType: .audio)
        guard videos.count == 1, audios.count == 1, let video = videos.first, let audio = audios.first,
              let videoFormat = try await video.load(.formatDescriptions).first,
              let audioFormat = try await audio.load(.formatDescriptions).first,
              let pcm = CMAudioFormatDescriptionGetStreamBasicDescription(audioFormat)?.pointee else {
            throw NSError(domain: "需要一条视频轨及一条混音轨", code: 1)
        }
        let size = try await video.load(.naturalSize)
        let fps = try await video.load(.nominalFrameRate)
        let videoRate = try await video.load(.estimatedDataRate)
        let audioRate = try await audio.load(.estimatedDataRate)
        let duration = try await asset.load(.duration).seconds
        let videoRange = try await video.load(.timeRange)
        let audioRange = try await audio.load(.timeRange)
        print("时长 \(duration) 秒")
        print("视频 \(Int(size.width)) × \(Int(size.height))，轨道帧率 \(fps) FPS，估算码率 \(Int(videoRate)) bit/s")
        print("音频 \(pcm.mSampleRate) Hz，\(pcm.mChannelsPerFrame) 声道，估算码率 \(Int(audioRate)) bit/s")
        print("音轨相对视频起点差 \((audioRange.start - videoRange.start).seconds) 秒")
        print("音轨相对视频终点差 \((CMTimeRangeGetEnd(audioRange) - CMTimeRangeGetEnd(videoRange)).seconds) 秒")
        guard CMFormatDescriptionGetMediaSubType(videoFormat) == kCMVideoCodecType_H264,
              CMFormatDescriptionGetMediaSubType(audioFormat) == kAudioFormatMPEG4AAC,
              pcm.mSampleRate == 48_000, pcm.mChannelsPerFrame == 2, duration > 0 else {
            throw NSError(domain: "录制产物格式校验失败", code: 2)
        }
    }
}
