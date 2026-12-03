import AVFoundation
import CoreMedia
import RecorderCore

struct DeviceChoice: Identifiable {
    let id: String
    let name: String
}

struct ModeChoice {
    let mode: VideoMode
    let format: AVCaptureDevice.Format
}

enum DeviceCatalog {
    static func video() -> [AVCaptureDevice] {
        AVCaptureDevice.DiscoverySession(deviceTypes: [.external, .builtInWideAngleCamera, .continuityCamera],
                                         mediaType: .video, position: .unspecified).devices
            .sorted { $0.localizedName.localizedStandardCompare($1.localizedName) == .orderedAscending }
    }

    static func audio() -> [AVCaptureDevice] {
        // The broad macOS audio enumeration includes system input routes such as wired and Bluetooth headsets.
        AVCaptureDevice.devices(for: .audio)
            .sorted { $0.localizedName.localizedStandardCompare($1.localizedName) == .orderedAscending }
    }

    static func isTarget(_ device: AVCaptureDevice) -> Bool {
        isGC553G2(device.localizedName) || isGC553G2(device.modelID)
    }

    static func gameInput(for video: AVCaptureDevice?, among audio: [AVCaptureDevice]) -> AVCaptureDevice? {
        guard let video else { return nil }
        if let direct = audio.first(where: { $0.uniqueID == video.uniqueID }) { return direct }
        let matches = audio.filter {
            $0.localizedName.caseInsensitiveCompare(video.localizedName) == .orderedSame
                || (isTarget(video) && isTarget($0))
        }
        return matches.count == 1 ? matches.first : nil
    }

    static func modes(for device: AVCaptureDevice) -> [ModeChoice] {
        var choices: [VideoMode: ModeChoice] = [:]
        for format in device.formats {
            let description = format.formatDescription
            let size = CMVideoFormatDescriptionGetDimensions(description)
            let width = Int(size.width), height = Int(size.height)
            let spaces = format.supportedColorSpaces
            guard VideoMode.eligibleSize(width, height),
                  spaces.isEmpty || spaces.contains(.sRGB),
                  fieldCount(description) <= 1 else { continue }
            for range in format.videoSupportedFrameRateRanges {
                let slow = range.maxFrameDuration
                let fast = range.minFrameDuration
                guard slow.isNumeric, fast.isNumeric, slow.value > 0, fast.value > 0 else { continue }
                let low = VideoMode(width, height, slow.value, slow.timescale)
                let high = VideoMode(width, height, fast.value, fast.timescale)
                for mode in VideoMode.rates(from: low, through: high) {
                    if choices[mode] == nil { choices[mode] = ModeChoice(mode: mode, format: format) }
                }
            }
        }
        return VideoMode.ordered(Array(choices.keys)).compactMap { choices[$0] }
    }

    static func reportedFormats(_ device: AVCaptureDevice?) -> String {
        guard let device else { return "当前没有选中的视频设备。" }
        var entries: [String] = []
        for format in device.formats {
            let size = CMVideoFormatDescriptionGetDimensions(format.formatDescription)
            let rates = format.videoSupportedFrameRateRanges.map {
                let start = String(format: "%.2f", $0.minFrameRate)
                let end = String(format: "%.2f", $0.maxFrameRate)
                return start == end ? end : "\(start)–\(end)"
            }.joined(separator: " / ")
            let scan = fieldCount(format.formatDescription) > 1 ? " · 隔行" : ""
            entries.append("\(size.width) × \(size.height) · \(rates) FPS\(scan)")
        }
        return Array(Set(entries)).sorted { $0.localizedStandardCompare($1) == .orderedDescending }.joined(separator: "\n")
    }
}

private func fieldCount(_ description: CMFormatDescription) -> Int {
    let value = CMFormatDescriptionGetExtension(description, extensionKey: kCMFormatDescriptionExtension_FieldCount)
    return (value as? NSNumber)?.intValue ?? 1
}
