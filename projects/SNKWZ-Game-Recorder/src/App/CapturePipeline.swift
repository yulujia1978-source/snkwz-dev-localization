import AVFoundation
import CoreMedia
import RecorderCore

struct CaptureSettings {
    var simulated = false
    var video: AVCaptureDevice?
    var mode: ModeChoice?
    var simulatedMode = VideoMode.preferred
    var game: AVCaptureDevice?
    var microphone: AVCaptureDevice?
}

struct CaptureReport {
    var gameConnected = false
    var microphoneConnected = false
    var issues: [String] = []
}

struct SignalReport {
    var video = false
    var fps: Double?
    var game: Float = 0
    var microphone: Float = 0
    var gameActive = false
    var microphoneActive = false
    var elapsed: Double = 0
}

enum CaptureEvent {
    case configured(AVCaptureSession?, CaptureReport)
    case signal(SignalReport)
    case armed(URL)
    case saving
    case saved(URL, dropped: Int, audioWarnings: Int, reason: String?)
    case failed(String)
    case notice(String)
    case microphoneTest(Float?, hasComparison: Bool)
    case configurationLost
}

final class CapturePipeline: NSObject, AVCaptureVideoDataOutputSampleBufferDelegate,
                             AVCaptureAudioDataOutputSampleBufferDelegate {
    private struct Input {
        let session: AVCaptureSession
        let output: AVCaptureOutput
    }

    private let queue = DispatchQueue(label: "snkwz.recorder.capture", qos: .userInitiated)
    private let voiceQueue = DispatchQueue(label: "snkwz.recorder.microphone", qos: .userInitiated)
    private lazy var voiceProcessor = MicrophoneProcessor()
    private var voiceSettings = VoiceSettings()
    private var voiceStream = 0
    private var voiceJobs = 0
    private var voiceOverloaded = false
    private var warnedVoice = false
    private let publish: (CaptureEvent) -> Void
    private let displayMockFrame: (CMSampleBuffer) -> Void
    private var camera: Input?
    private var audioInputs: [AudioSource: Input] = [:]
    private var normalizers: [AudioSource: AudioNormalizer] = [:]
    private var controls: [AudioSource: AudioControl] = [.game: AudioControl(), .microphone: AudioControl()]
    private lazy var monitor = GameMonitor(queue: queue)
    private lazy var comparisonMonitor = GameMonitor(queue: queue)
    private var monitoring = false
    private var observer: NSObjectProtocol?
    private var statistics: DispatchSourceTimer?
    private var mock: MockCapture?
    private var selection: CaptureSettings?
    private var recorder: MP4Recorder?
    private var saving = false
    private var armedAt: CMTime?
    private var lastVideoArrival: CMTime?
    private var latestFPS: Double?
    private var rateStart: CMTime?
    private var rateFrames = 0
    private var levels: [AudioSource: Float] = [:]
    private var recentAudio: [AudioSource: CMTime] = [:]
    private var warnedAudio: Set<AudioSource> = []
    private var testStarted: CMTime?
    private var comparison: VoiceComparison?

    init(publish: @escaping (CaptureEvent) -> Void, displayMockFrame: @escaping (CMSampleBuffer) -> Void) {
        self.publish = publish
        self.displayMockFrame = displayMockFrame
        super.init()
        observer = NotificationCenter.default.addObserver(forName: AVCaptureSession.runtimeErrorNotification,
                                                          object: nil, queue: nil) { [weak self] notice in
            guard let session = notice.object as? AVCaptureSession else { return }
            self?.queue.async { [weak self] in self?.runtimeError(session) }
        }
        let timer = DispatchSource.makeTimerSource(queue: queue)
        timer.schedule(deadline: .now() + 0.15, repeating: .milliseconds(150), leeway: .milliseconds(20))
        timer.setEventHandler { [weak self] in self?.poll() }
        timer.resume()
        statistics = timer
    }

    deinit {
        statistics?.cancel()
        if let observer { NotificationCenter.default.removeObserver(observer) }
    }

    func configure(_ settings: CaptureSettings) {
        queue.async { [self] in
            guard recorder == nil else { return }
            stopInputs()
            selection = settings
            var report = CaptureReport()
            if settings.simulated {
                mock = MockCapture(mode: settings.simulatedMode, queue: queue) { [weak self] sample, time in
                    self?.displayMockFrame(sample)
                    self?.receiveVideo(sample, at: time)
                } audio: { [weak self] buffer, source, time in
                    self?.receiveMockAudio(buffer, from: source, at: time)
                }
                mock?.start()
                report.gameConnected = true
                report.microphoneConnected = true
            } else {
                if let device = settings.video, let mode = settings.mode {
                    do { camera = try startVideo(device, choice: mode) }
                    catch { report.issues.append("视频：\(error.localizedDescription)") }
                }
                for source in AudioSource.allCases {
                    let device = source == .game ? settings.game : settings.microphone
                    guard let device else { continue }
                    do {
                        audioInputs[source] = try startAudio(device)
                        report.gameConnected = audioInputs[.game] != nil
                        report.microphoneConnected = audioInputs[.microphone] != nil
                    } catch {
                        report.issues.append("\(source == .game ? "游戏声音" : "麦克风")：\(error.localizedDescription)")
                    }
                }
            }
            publish(.configured(camera?.session, report))
        }
    }

    func begin(directory: URL) {
        queue.async { [self] in
            guard recorder == nil else { return }
            guard let selection, let lastVideoArrival,
                  (CMClockGetTime(hostClock) - lastVideoArrival).seconds < 1,
                  let mode = selection.simulated ? selection.simulatedMode : selection.mode?.mode else {
                publish(.failed("没有收到连续视频信号，请检查输入设备或录制格式。"))
                return
            }
            do {
                let new = try MP4Recorder(directory: directory, mode: mode, simulated: selection.simulated, queue: queue)
                comparisonMonitor.stop()
                recorder = new
                armedAt = CMClockGetTime(hostClock)
                publish(.armed(new.destination))
            } catch {
                publish(.failed("无法开始录制。请检查硬件编码器和保存目录的写入权限。\(error.localizedDescription)"))
            }
        }
    }

    func stop(reason: String? = nil) {
        queue.async { [weak self] in self?.finish(reason: reason) }
    }

    func update(_ source: AudioSource, gain: Float, muted: Bool) {
        queue.async { [self] in
            controls[source] = AudioControl(gain: gain, muted: muted)
            if source == .game && muted && monitoring { monitor.stop() }
        }
    }

    func listen(_ enabled: Bool) {
        queue.async { [self] in
            monitoring = enabled
            if !enabled { monitor.stop() }
        }
    }

    func updateVoice(_ settings: VoiceSettings) {
        queue.async { [self] in voiceSettings = settings }
    }

    func testMicrophone() {
        queue.async { [self] in
            comparisonMonitor.stop()
            comparison = nil
            guard audioInputs[.microphone] != nil || mock != nil else {
                publish(.microphoneTest(nil, hasComparison: false))
                return
            }
            testStarted = CMClockGetTime(hostClock)
            comparison = VoiceComparison()
        }
    }

    func playComparison(processed: Bool) {
        queue.async { [self] in
            guard recorder == nil, testStarted == nil, let comparison else { return }
            do { try comparisonMonitor.playClip(processed ? comparison.wet : comparison.dry) }
            catch { publish(.notice("无法试听麦克风对比，请检查 macOS 声音输出设备。")) }
        }
    }

    private func startVideo(_ device: AVCaptureDevice, choice: ModeChoice) throws -> Input {
        let session = AVCaptureSession()
        let input = try AVCaptureDeviceInput(device: device)
        let output = AVCaptureVideoDataOutput()
        output.alwaysDiscardsLateVideoFrames = true
        session.beginConfiguration()
        do {
            defer { session.commitConfiguration() }
            guard session.canAddInput(input) else {
                throw RecorderError("系统无法连接该输入设备。")
            }
            session.addInput(input)
            guard session.canAddOutput(output) else { throw RecorderError("系统拒绝添加视频输出。") }
            session.addOutput(output)
            try device.lockForConfiguration()
            defer { device.unlockForConfiguration() }
            device.activeFormat = choice.format
            if choice.format.supportedColorSpaces.contains(.sRGB) { device.activeColorSpace = .sRGB }
            let duration = CMTime(value: choice.mode.timeValue, timescale: choice.mode.timeScale)
            if device.activeVideoMaxFrameDuration.isNumeric, duration > device.activeVideoMaxFrameDuration {
                device.activeVideoMaxFrameDuration = duration
            }
            device.activeVideoMinFrameDuration = duration
            device.activeVideoMaxFrameDuration = duration
            // Prefer native 8-bit NV12; BGRA is a fallback for devices that cannot expose NV12.
            let formats = output.availableVideoPixelFormatTypes
            let preferred = [kCVPixelFormatType_420YpCbCr8BiPlanarVideoRange,
                             kCVPixelFormatType_420YpCbCr8BiPlanarFullRange,
                             kCVPixelFormatType_32BGRA]
            guard let pixel = preferred.first(where: { formats.contains($0) }) else {
                throw RecorderError("设备未提供应用支持的 8 位 SDR 像素格式。")
            }
            output.videoSettings = [kCVPixelBufferPixelFormatTypeKey as String: pixel]
        }
        output.setSampleBufferDelegate(self, queue: queue)
        session.startRunning()
        guard session.isRunning, session.synchronizationClock != nil,
              device.activeFormat == choice.format else {
            session.stopRunning()
            throw RecorderError("视频设备未能以选定格式和时钟启动。")
        }
        return Input(session: session, output: output)
    }

    private func startAudio(_ device: AVCaptureDevice) throws -> Input {
        let session = AVCaptureSession()
        let input = try AVCaptureDeviceInput(device: device)
        let output = AVCaptureAudioDataOutput()
        output.audioSettings = nil
        session.beginConfiguration()
        do {
            defer { session.commitConfiguration() }
            guard session.canAddInput(input) else { throw RecorderError("系统拒绝添加音频输入。") }
            session.addInput(input)
            guard session.canAddOutput(output) else { throw RecorderError("系统拒绝添加音频输出。") }
            session.addOutput(output)
        }
        output.setSampleBufferDelegate(self, queue: queue)
        session.startRunning()
        guard session.isRunning, session.synchronizationClock != nil else {
            session.stopRunning()
            throw RecorderError("音频设备或时钟未能启动。")
        }
        return Input(session: session, output: output)
    }

    private func stopInputs() {
        mock?.stop()
        mock = nil
        camera?.session.stopRunning()
        camera = nil
        for input in audioInputs.values { input.session.stopRunning() }
        audioInputs.removeAll()
        normalizers.removeAll()
        recentAudio.removeAll()
        warnedAudio.removeAll()
        levels.removeAll()
        if monitoring { monitor.stop() }
        lastVideoArrival = nil
        latestFPS = nil
        rateStart = nil
        rateFrames = 0
        if testStarted != nil { publish(.microphoneTest(nil, hasComparison: false)) }
        testStarted = nil
        comparison = nil
        comparisonMonitor.stop()
        voiceStream += 1
        voiceOverloaded = false
        warnedVoice = false
    }

    private func runtimeError(_ session: AVCaptureSession) {
        guard camera?.session === session || audioInputs.values.contains(where: { $0.session === session }) else { return }
        let reason = "采集设备报告运行错误，请刷新设备。"
        if recorder != nil {
            publish(.configurationLost)
            finish(reason: reason)
        } else {
            stopInputs()
            selection = nil
            publish(.configured(nil, CaptureReport(issues: [reason])))
        }
    }

    func captureOutput(_ output: AVCaptureOutput, didOutput sampleBuffer: CMSampleBuffer,
                       from connection: AVCaptureConnection) {
        let pts = CMSampleBufferGetPresentationTimeStamp(sampleBuffer)
        guard pts.isNumeric else { return }
        if let camera, camera.output === output, let clock = camera.session.synchronizationClock {
            receiveVideo(sampleBuffer, at: CMSyncConvertTime(pts, from: clock, to: hostClock))
            return
        }
        guard let (source, input) = audioInputs.first(where: { $0.value.output === output }),
              let clock = input.session.synchronizationClock else { return }
        let normalizer = normalizers[source] ?? AudioNormalizer()
        normalizers[source] = normalizer
        guard let buffer = normalizer.convert(sampleBuffer) else {
            if warnedAudio.insert(source).inserted {
                publish(.notice("\(source == .game ? "游戏声音" : "麦克风")暂时无法转换该设备的 PCM 格式。"))
            }
            return
        }
        warnedAudio.remove(source)
        receiveAudio(buffer, from: source, at: CMSyncConvertTime(pts, from: clock, to: hostClock),
                     format: normalizer.formatRevision)
    }

    func captureOutput(_ output: AVCaptureOutput, didDrop sampleBuffer: CMSampleBuffer,
                       from connection: AVCaptureConnection) {
        if !saving, camera?.output === output { recorder?.captureDroppedFrame() }
    }

    private func receiveVideo(_ sample: CMSampleBuffer, at time: CMTime) {
        guard time.isNumeric else { return }
        if let image = CMSampleBufferGetImageBuffer(sample),
           let transfer = CVBufferCopyAttachment(image, kCVImageBufferTransferFunctionKey, nil) as? String,
           transfer == kCVImageBufferTransferFunction_SMPTE_ST_2084_PQ as String
             || transfer == kCVImageBufferTransferFunction_ITU_R_2100_HLG as String {
            if lastVideoArrival != nil || rateStart == nil { publish(.notice("检测到 HDR 信号，请将主机设为 SDR。")) }
            lastVideoArrival = nil
            rateStart = .invalid
            rateFrames = 0
            latestFPS = nil
            if recorder != nil { finish(reason: "检测到 HDR 信号，已结束本次录制。") }
            return
        }
        lastVideoArrival = CMClockGetTime(hostClock)
        if let start = rateStart, start.isNumeric, time > start {
            rateFrames += 1
            let interval = (time - start).seconds
            if interval >= 1 {
                latestFPS = Double(rateFrames) / interval
                rateStart = time
                rateFrames = 0
            }
        } else {
            rateStart = time
            rateFrames = 0
        }
        guard let recorder, !saving else { return }
        do { try recorder.videoSample(sample, at: time) }
        catch { failRecording(recorder.abort(error)) }
    }

    private func receiveMockAudio(_ raw: AVAudioPCMBuffer, from source: AudioSource, at time: CMTime) {
        let normalizer = normalizers[source] ?? AudioNormalizer()
        normalizers[source] = normalizer
        guard let buffer = normalizer.convert(raw) else { return }
        receiveAudio(buffer, from: source, at: time, format: normalizer.formatRevision)
    }

    private func receiveAudio(_ buffer: AVAudioPCMBuffer, from source: AudioSource, at time: CMTime, format: Int) {
        guard time.isNumeric, let channels = buffer.floatChannelData else { return }
        recentAudio[source] = CMClockGetTime(hostClock)
        if source == .microphone {
            processMicrophone(buffer, at: time, format: format)
            return
        }
        let count = Int(buffer.frameLength)
        var peak: Float = 0
        for index in 0..<count { peak = max(peak, abs(channels[0][index]), abs(channels[1][index])) }
        let gain = controls[.game]?.multiplier ?? 1
        levels[.game] = max(levels[.game] ?? 0, peak * gain)
        recorder?.audioSample(buffer, source: .game, at: time, gain: gain)
        if monitoring, gain > 0 {
            do { try monitor.enqueue(buffer, gain: gain) }
            catch {
                monitoring = false
                monitor.stop()
                publish(.notice("无法启动游戏监听，请检查 macOS 声音输出设备。"))
            }
        }
    }

    private func processMicrophone(_ buffer: AVAudioPCMBuffer, at time: CMTime, format: Int) {
        let settings = voiceSettings
        let gain = controls[.microphone]?.gain ?? 1
        if voiceJobs >= 12, !voiceOverloaded {
            voiceOverloaded = true
            voiceStream += 1
        } else if voiceJobs <= 4 {
            voiceOverloaded = false
        }
        if voiceOverloaded {
            acceptMicrophone(MicrophoneProcessor.rawFallback(buffer, at: time, gain: gain))
            return
        }
        let stream = voiceStream
        voiceJobs += 1
        voiceQueue.async { [self] in
            var blocks: [VoiceBlock] = []
            voiceProcessor.process(buffer, at: time, stream: stream, format: format, settings: settings, gain: gain) {
                blocks.append($0)
            }
            let output = blocks
            queue.async { [self] in
                voiceJobs -= 1
                guard voiceStream == stream else { return }
                output.forEach(acceptMicrophone)
            }
        }
    }

    private func acceptMicrophone(_ block: VoiceBlock) {
        if block.fallback, !warnedVoice {
            warnedVoice = true
            publish(.notice("麦克风降噪暂不可用，已切换到原始输入。"))
        } else if !block.fallback, warnedVoice {
            warnedVoice = false
            publish(.notice("麦克风处理已恢复。"))
        }
        let unmuted: Float = controls[.microphone]?.muted == true ? 0 : 1
        let peak = block.wet.lazy.map { abs($0) }.max() ?? 0
        levels[.microphone] = max(levels[.microphone] ?? 0, peak * unmuted)
        if let testStarted { comparison?.append(block, startingAt: testStarted) }
        recorder?.microphoneSample(block.wet, at: block.time, gain: unmuted)
    }

    private func poll() {
        let now = CMClockGetTime(hostClock)
        let videoAlive = lastVideoArrival.map { (now - $0).seconds < 2 } ?? false
        let elapsed = recorder?.latestVideo?.seconds ?? 0
        let gameActive = recentAudio[.game].map { (now - $0).seconds < 2 } ?? false
        let microphoneActive = recentAudio[.microphone].map { (now - $0).seconds < 2 } ?? false
        publish(.signal(SignalReport(video: videoAlive, fps: videoAlive ? latestFPS : nil,
                                    game: levels[.game] ?? 0, microphone: levels[.microphone] ?? 0,
                                    gameActive: gameActive, microphoneActive: microphoneActive,
                                    elapsed: elapsed)))
        levels.removeAll(keepingCapacity: true)
        if let testStarted, (comparison?.dry.count == VoiceComparison.capacity || (now - testStarted).seconds >= 3.25) {
            self.testStarted = nil
            let peak = comparison?.peak
            publish(.microphoneTest(peak, hasComparison: peak != nil))
        }
        if let recorder, !saving, let armedAt, (now - armedAt).seconds > 3 {
            let last = lastVideoArrival ?? armedAt
            if !videoAlive, (now - last).seconds > 2 {
                finish(reason: "视频信号丢失，已结束本次录制。")
            } else if recorder.latestVideo == nil {
                failRecording(recorder.abort(RecorderError("写入器未能接收视频帧。")))
            } else if let origin = recorder.origin,
                      (now - origin).seconds - elapsed > 3 {
                finish(reason: "视频写入持续阻塞，已结束本次录制。")
            }
        }
    }

    private func finish(reason: String?) {
        guard let recorder, !saving else { return }
        saving = true
        publish(.saving)
        queue.asyncAfter(deadline: .now() + 0.30) { [self] in
            recorder.finish { [self] result in
                self.recorder = nil
                self.saving = false
                self.armedAt = nil
                switch result {
                case let .success(url):
                    publish(.saved(url, dropped: recorder.droppedVideo, audioWarnings: recorder.lateAudio, reason: reason))
                case let .failure(error):
                    publish(.failed(error.localizedDescription))
                }
            }
        }
    }

    private func failRecording(_ error: Error) {
        recorder = nil
        armedAt = nil
        saving = false
        publish(.failed(error.localizedDescription))
    }
}
