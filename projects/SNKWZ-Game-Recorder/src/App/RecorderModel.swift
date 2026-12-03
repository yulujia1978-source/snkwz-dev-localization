import AppKit
import AVFoundation
import Combine
import RecorderCore

@MainActor
final class RecorderModel: ObservableObject {
    enum Phase { case idle, starting, recording, saving }

    @Published private(set) var simulated: Bool
    @Published private(set) var phase: Phase = .idle
    @Published private(set) var configuring = false
    @Published private(set) var videos: [DeviceChoice] = []
    @Published private(set) var audios: [DeviceChoice] = []
    @Published private(set) var modes: [VideoMode] = []
    @Published private(set) var mode: VideoMode?
    @Published private(set) var videoID = ""
    @Published private(set) var gameID = "auto"
    @Published private(set) var micID = "auto"
    @Published private(set) var gameName = ""
    @Published private(set) var micName = ""
    @Published private(set) var formatDetails = ""
    @Published private(set) var session: AVCaptureSession?
    @Published private(set) var signal = SignalReport()
    @Published private(set) var report = CaptureReport()
    @Published private(set) var permission = ""
    @Published private(set) var status = ""
    @Published private(set) var test = ""
    @Published private(set) var testing = false
    @Published private(set) var hasComparison = false
    @Published var voiceMode = NoiseReductionMode.standard {
        didSet {
            if voiceMode != .off { lastVoiceMode = voiceMode }
            updateVoice()
        }
    }
    @Published var noiseGate = true { didSet { updateVoice() } }
    @Published var automaticLevel = true { didSet { updateVoice() } }
    private var lastVoiceMode = NoiseReductionMode.standard
    @Published private(set) var output: URL?
    @Published private(set) var folder: URL
    @Published var gameGain = 0.80 { didSet { updateAudio(.game) } }
    @Published var micGain = 0.50 { didSet { updateAudio(.microphone) } }
    @Published var gameMute = false { didSet { updateAudio(.game) } }
    @Published var micMute = false { didSet { updateAudio(.microphone) } }
    @Published var monitoring = false { didSet { pipeline.listen(monitoring) } }

    let simulatedPreview = SimulatedPreview()
    private var deviceObservers: [NSObjectProtocol] = []
    private var availableVideo: [AVCaptureDevice] = []
    private var availableAudio: [AVCaptureDevice] = []
    private var lastVideoID = ""
    private var lastMode: VideoMode?
    private var configuredVideoID: String?
    private var configuredGameID: String?
    private var configuredMicID: String?
    private var refreshAfterRecording = false
    private var termination: (() -> Void)?
    private var activated = false

    private lazy var pipeline = CapturePipeline(publish: { [weak self] event in
        DispatchQueue.main.async { self?.handle(event) }
    }, displayMockFrame: { [weak preview = simulatedPreview] sample in
        preview?.submit(sample)
    })

    init() {
        simulated = ProcessInfo.processInfo.arguments.contains("--simulate")
        if let path = UserDefaults.standard.string(forKey: "recordingDirectory") {
            folder = URL(fileURLWithPath: path, isDirectory: true)
        } else {
            folder = FileManager.default.urls(for: .moviesDirectory, in: .userDomainMask)[0]
                .appendingPathComponent("SNKWZ", isDirectory: true)
        }
    }

    deinit { deviceObservers.forEach(NotificationCenter.default.removeObserver) }

    var busy: Bool { phase != .idle }
    var canRecord: Bool { !busy && !configuring && signal.video && mode != nil }
    var canStop: Bool { phase == .starting || phase == .recording }

    func activate() {
        guard !activated else { return }
        activated = true
        for name in [AVCaptureDevice.wasConnectedNotification, AVCaptureDevice.wasDisconnectedNotification] {
            let observer = NotificationCenter.default.addObserver(forName: name, object: nil, queue: .main) { [weak self] note in
                let id = (note.object as? AVCaptureDevice)?.uniqueID
                let disconnected = note.name == AVCaptureDevice.wasDisconnectedNotification
                Task { @MainActor [weak self] in self?.deviceChanged(id: id, disconnected: disconnected) }
            }
            deviceObservers.append(observer)
        }
        updateAudio(.game)
        updateAudio(.microphone)
        updateVoice()
        refresh()
    }

    func changeSimulation(_ enabled: Bool) {
        guard !busy, !configuring, simulated != enabled else { return }
        simulated = enabled
        permission = ""
        updateModeCatalog()
        refresh()
    }

    func refresh() {
        guard !busy, !configuring else { return }
        configuring = true
        status = ""
        if simulated {
            availableVideo = []
            availableAudio = []
            videos = []
            audios = []
            updateModeCatalog()
            configure()
            return
        }
        Task {
            let video = await access(.video)
            let audio = await access(.audio)
            permission = [video ? nil : "摄像头权限未开启，真实视频预览不可用。",
                          audio ? nil : "麦克风权限未开启，HDMI 音频和麦克风不可用。"]
                .compactMap { $0 }.joined(separator: " ")
            availableVideo = video ? DeviceCatalog.video() : []
            availableAudio = audio ? DeviceCatalog.audio() : []
            videos = availableVideo.map { DeviceChoice(id: $0.uniqueID, name: $0.localizedName) }
            audios = availableAudio.map { DeviceChoice(id: $0.uniqueID, name: $0.localizedName) }
            resolveVideo()
            updateModeCatalog()
            configure()
        }
    }

    func chooseVideo(_ id: String) {
        guard !busy, !configuring else { return }
        lastVideoID = id
        lastMode = nil
        resolveVideo()
        updateModeCatalog()
        configure()
    }

    func chooseMode(_ value: VideoMode?) {
        guard !busy, !configuring, let value else { return }
        mode = value
        if !simulated { lastMode = value }
        configure()
    }

    func chooseAudio(_ source: AudioSource, id: String) {
        guard !busy, !configuring else { return }
        if source == .game { gameID = id } else { micID = id }
        configure()
    }

    func testMicrophone() {
        guard !configuring, !testing else { return }
        testing = true
        hasComparison = false
        test = "请说话，正在采集约 3 秒的麦克风对比片段…"
        pipeline.testMicrophone()
    }

    func toggleNoiseReduction(_ enabled: Bool) {
        voiceMode = enabled ? lastVoiceMode : .off
    }

    func playComparison(processed: Bool) {
        guard hasComparison, !busy, !testing else { return }
        pipeline.playComparison(processed: processed)
    }

    func record() {
        guard canRecord else { return }
        status = ""
        output = nil
        phase = .starting
        pipeline.begin(directory: folder)
    }

    func stop() {
        guard canStop else { return }
        phase = .saving
        pipeline.stop()
    }

    func selectFolder() {
        guard !busy else { return }
        let panel = NSOpenPanel()
        panel.title = "选择录制保存目录"
        panel.prompt = "选择"
        panel.directoryURL = folder
        panel.canChooseFiles = false
        panel.canChooseDirectories = true
        panel.canCreateDirectories = true
        panel.allowsMultipleSelection = false
        if panel.runModal() == .OK, let url = panel.url {
            folder = url
            UserDefaults.standard.set(url.path, forKey: "recordingDirectory")
        }
    }

    func openFolder() {
        do {
            try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
            if !NSWorkspace.shared.open(folder) { status = "访达无法打开该目录，请检查保存权限。" }
        } catch { status = "无法打开保存目录。\(error.localizedDescription)" }
    }

    func revealOutput() {
        if let output { NSWorkspace.shared.activateFileViewerSelecting([output]) }
    }

    func finishBeforeQuitting(_ completion: @escaping () -> Void) -> Bool {
        guard busy else { return false }
        termination = completion
        stop()
        return true
    }

    private func access(_ type: AVMediaType) async -> Bool {
        switch AVCaptureDevice.authorizationStatus(for: type) {
        case .authorized: return true
        case .notDetermined: return await AVCaptureDevice.requestAccess(for: type)
        default: return false
        }
    }

    private func resolveVideo() {
        if lastVideoID.isEmpty {
            videoID = (availableVideo.first(where: DeviceCatalog.isTarget) ?? availableVideo.first)?.uniqueID ?? ""
        } else {
            videoID = availableVideo.contains(where: { $0.uniqueID == lastVideoID }) ? lastVideoID : ""
        }
    }

    private func updateModeCatalog() {
        if simulated {
            modes = VideoMode.simulated
            mode = .preferred
            formatDetails = modes.map(\.label).joined(separator: "\n")
            return
        }
        let device = availableVideo.first { $0.uniqueID == videoID }
        modes = device.map { DeviceCatalog.modes(for: $0).map(\.mode) } ?? []
        mode = [lastMode, .preferred].compactMap { $0 }.first(where: modes.contains) ?? modes.first
        formatDetails = DeviceCatalog.reportedFormats(device)
    }

    private func configure() {
        configuring = true
        signal = SignalReport()
        test = ""
        hasComparison = false
        report = CaptureReport()
        simulatedPreview.reset()
        let video = availableVideo.first { $0.uniqueID == videoID }
        let choice = video.flatMap { device in DeviceCatalog.modes(for: device).first { $0.mode == mode } }
        let autoGame = DeviceCatalog.gameInput(for: video, among: availableAudio)
        let game = gameID == "auto" ? autoGame : availableAudio.first { $0.uniqueID == gameID }
        let systemMic = availableAudio.isEmpty ? nil : AVCaptureDevice.default(for: .audio)
        let eligibleMics = availableAudio.filter { $0.uniqueID != game?.uniqueID && !DeviceCatalog.isTarget($0) }
        let autoMic = eligibleMics.first { $0.uniqueID == systemMic?.uniqueID } ?? eligibleMics.first
        let requested = micID == "auto" ? autoMic : availableAudio.first { $0.uniqueID == micID }
        let duplicate = game != nil && requested?.uniqueID == game?.uniqueID
        let mic = duplicate ? nil : requested
        configuredVideoID = video?.uniqueID
        configuredGameID = game?.uniqueID
        configuredMicID = mic?.uniqueID
        gameName = simulated ? "模拟 HDMI 测试音" : game?.localizedName ?? (gameID == "auto" ? "未匹配音频输入" : "未启用或设备已断开")
        micName = simulated ? "模拟单声道麦克风" : mic?.localizedName ?? (duplicate ? "与游戏声音重复，请选择其他输入" : "未启用或设备已断开")
        pipeline.configure(CaptureSettings(simulated: simulated, video: video, mode: choice, simulatedMode: mode ?? .preferred,
                                            game: game, microphone: mic))
    }

    private func updateVoice() {
        pipeline.updateVoice(VoiceSettings(mode: voiceMode, gate: noiseGate, automatic: automaticLevel))
    }

    private func updateAudio(_ source: AudioSource) {
        pipeline.update(source, gain: Float(source == .game ? gameGain : micGain),
                        muted: source == .game ? gameMute : micMute)
    }

    private func deviceChanged(id: String?, disconnected: Bool) {
        guard !simulated else { return }
        if configuring || busy {
            refreshAfterRecording = true
            if busy, disconnected, let id, [configuredVideoID, configuredGameID, configuredMicID].contains(id) {
                pipeline.stop(reason: "录制中的设备已断开。")
            }
        } else {
            refresh()
        }
    }

    private func handle(_ event: CaptureEvent) {
        switch event {
        case let .configured(session, report):
            self.session = session
            self.report = report
            configuring = false
            refreshIfNeeded()
        case let .signal(signal):
            self.signal = signal
        case let .armed(url):
            output = url
            if phase == .starting { phase = .recording }
        case .saving:
            phase = .saving
        case let .saved(url, dropped, audioWarnings, reason):
            output = url
            var parts = ["录制已保存。"]
            if let reason { parts.append(reason) }
            if dropped > 0 { parts.append("视频丢帧 \(dropped)。") }
            if audioWarnings > 0 { parts.append("部分音频缓冲超出混音窗口（\(audioWarnings)）。") }
            status = parts.joined(separator: " ")
            settled()
        case let .failed(message):
            status = message
            output = nil
            settled()
        case let .notice(message):
            status = message
            if message.hasPrefix("无法启动游戏监听") { monitoring = false }
        case let .microphoneTest(peak, hasComparison):
            testing = false
            self.hasComparison = hasComparison
            if let peak, peak > 0.001 {
                test = "原始输入峰值 \(Int((20 * log10(peak)).rounded())) dBFS。可试听对比。"
            } else {
                test = "未检测到有效输入。请检查麦克风、系统输入及权限。"
            }
        case .configurationLost:
            refreshAfterRecording = true
        }
    }

    private func refreshIfNeeded() {
        if refreshAfterRecording {
            refreshAfterRecording = false
            let previous = status
            refresh()
            status = previous
        }
    }

    private func settled() {
        phase = .idle
        if let termination {
            self.termination = nil
            termination()
        } else {
            refreshIfNeeded()
        }
    }
}
