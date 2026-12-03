import AppKit
import AVFoundation
import CoreMedia
import QuartzCore
import RecorderCore
import SwiftUI

final class SimulatedPreview {
    private let lock = NSLock()
    private var pending: CMSampleBuffer?
    private var scheduled = false
    weak var layer: AVSampleBufferDisplayLayer?

    func submit(_ sample: CMSampleBuffer) {
        lock.lock()
        pending = sample
        let shouldSchedule = !scheduled
        scheduled = true
        lock.unlock()
        if shouldSchedule {
            DispatchQueue.main.async { [weak self] in self?.render() }
        }
    }

    func reset() {
        lock.lock()
        pending = nil
        lock.unlock()
        layer?.flushAndRemoveImage()
    }

    private func render() {
        lock.lock()
        let sample = pending
        pending = nil
        scheduled = false
        lock.unlock()
        guard let sample, let layer else { return }
        if layer.status == .failed { layer.flush() }
        if layer.isReadyForMoreMediaData { layer.enqueue(sample) }
    }
}

private final class PreviewView: NSView {
    let camera = AVCaptureVideoPreviewLayer()
    let simulated = AVSampleBufferDisplayLayer()

    override init(frame: NSRect) {
        super.init(frame: frame)
        wantsLayer = true
        layer?.backgroundColor = NSColor.black.cgColor
        layer?.addSublayer(camera)
        layer?.addSublayer(simulated)
        camera.videoGravity = .resizeAspect
        simulated.videoGravity = .resizeAspect
        var timebase: CMTimebase?
        if CMTimebaseCreateWithSourceClock(allocator: kCFAllocatorDefault, sourceClock: hostClock,
                                           timebaseOut: &timebase) == noErr, let timebase {
            CMTimebaseSetTime(timebase, time: CMClockGetTime(hostClock))
            CMTimebaseSetRate(timebase, rate: 1)
            simulated.controlTimebase = timebase
        }
    }

    required init?(coder: NSCoder) { nil }

    override func layout() {
        super.layout()
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        camera.frame = bounds
        simulated.frame = bounds
        CATransaction.commit()
    }
}

private struct PreviewSurface: NSViewRepresentable {
    var session: AVCaptureSession?
    var synthetic: Bool
    var showSignal: Bool
    var source: SimulatedPreview

    func makeNSView(context: Context) -> PreviewView {
        let view = PreviewView(frame: .zero)
        source.layer = view.simulated
        return view
    }

    func updateNSView(_ view: PreviewView, context: Context) {
        if view.camera.session !== session { view.camera.session = session }
        view.camera.isHidden = synthetic || !showSignal
        view.simulated.isHidden = !synthetic || !showSignal
    }
}

@MainActor
final class RecorderAppDelegate: NSObject, NSApplicationDelegate {
    weak var model: RecorderModel?

    func applicationShouldTerminate(_ sender: NSApplication) -> NSApplication.TerminateReply {
        let waiting = model?.finishBeforeQuitting { sender.reply(toApplicationShouldTerminate: true) } ?? false
        return waiting ? .terminateLater : .terminateNow
    }

    func applicationShouldTerminateAfterLastWindowClosed(_ sender: NSApplication) -> Bool { true }
}

@main
@MainActor
struct RecorderApp: App {
    @NSApplicationDelegateAdaptor(RecorderAppDelegate.self) private var delegate
    @StateObject private var model = RecorderModel()

    var body: some Scene {
        Window("SNKWZ Game Recorder", id: "main") {
            RecorderWindow(model: model)
                .preferredColorScheme(.dark)
                .onAppear {
                    delegate.model = model
                    model.activate()
                }
        }
        .defaultSize(width: 1000, height: 770)
        .commands { CommandGroup(replacing: .newItem) {} }
    }
}

@MainActor
private struct RecorderWindow: View {
    @ObservedObject var model: RecorderModel
    @State private var fullScreen = false
    @State private var showingFormats = false
    private let accent = Color(red: 0.39, green: 0.88, blue: 0.74)
    private let chrome = Color(red: 0.08, green: 0.10, blue: 0.13)
    private let panel = Color(red: 0.12, green: 0.15, blue: 0.19)

    var body: some View {
        VStack(spacing: 12) {
            if !fullScreen { header }
            preview
            if !fullScreen {
                settings
                footer
            }
        }
        .padding(fullScreen ? 0 : 16)
        .frame(minWidth: 850, minHeight: 690)
        .background(chrome)
        .tint(accent)
        .onReceive(NotificationCenter.default.publisher(for: NSWindow.didEnterFullScreenNotification)) { _ in
            fullScreen = true
        }
        .onReceive(NotificationCenter.default.publisher(for: NSWindow.didExitFullScreenNotification)) { _ in
            fullScreen = false
        }
        .onExitCommand { if fullScreen { NSApp.keyWindow?.toggleFullScreen(nil) } }
        .sheet(isPresented: $showingFormats) {
            VStack(alignment: .leading, spacing: 12) {
                Text("设备报告的格式").font(.headline)
                Text("录制列表仅提供 V0.1 支持的逐行 SDR 格式，分辨率最高 1920 × 1080，帧率最高 60 FPS。")
                    .foregroundStyle(.secondary)
                ScrollView {
                    Text(model.formatDetails.isEmpty ? "设备没有报告可读的视频格式。" : model.formatDetails)
                        .font(.system(.body, design: .monospaced)).textSelection(.enabled)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
                Button("关闭") { showingFormats = false }.keyboardShortcut(.defaultAction)
            }
            .padding(20)
            .frame(width: 550, height: 380)
        }
    }

    private var header: some View {
        HStack(spacing: 10) {
            Image(systemName: "record.circle.fill").foregroundStyle(accent).font(.title2)
            Text("SNKWZ Game Recorder").font(.system(size: 19, weight: .semibold))
            Text("V0.1").font(.system(.caption, design: .monospaced)).foregroundStyle(.secondary)
            Spacer()
            Toggle("模拟模式", isOn: Binding(get: { model.simulated }, set: model.changeSimulation))
                .toggleStyle(.switch).controlSize(.small)
                .disabled(model.busy || model.configuring)
        }
    }

    private var preview: some View {
        GeometryReader { geometry in
            let width = min(geometry.size.width, geometry.size.height * 16 / 9)
            PreviewSurface(session: model.session, synthetic: model.simulated,
                           showSignal: model.signal.video, source: model.simulatedPreview)
                .frame(width: width, height: width * 9 / 16)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(.black)
                .overlay {
                    if !model.signal.video {
                        VStack(spacing: 8) {
                            Image(systemName: "display").font(.system(size: 26))
                            Text(model.configuring ? "正在连接设备…" :
                                    model.simulated ? "等待模拟测试画面" : "等待视频信号")
                                .font(.headline)
                            if !model.configuring && !model.simulated {
                                Text(model.videos.isEmpty ? "连接采集卡后刷新设备" :
                                        model.modes.isEmpty ? "请选择支持 V0.1 录制格式的设备" : "检查 HDMI 信号和所选格式")
                                    .foregroundStyle(.secondary)
                            }
                        }
                    }
                }
                .overlay(alignment: .topLeading) {
                    HStack(spacing: 8) {
                        if model.simulated { pill("模拟 · 测试图与测试音", tone: .orange) }
                        if model.busy { pill(model.phase == .saving ? "正在保存" : "录制 · \(elapsed)", tone: .red) }
                    }
                    .padding(12)
                }
                .overlay(alignment: .topTrailing) {
                    Button {
                        NSApp.keyWindow?.toggleFullScreen(nil)
                    } label: {
                        Image(systemName: fullScreen ? "arrow.down.right.and.arrow.up.left" : "arrow.up.left.and.arrow.down.right")
                            .padding(7)
                    }
                    .buttonStyle(.bordered)
                    .help(fullScreen ? "退出全屏预览" : "全屏预览")
                    .accessibilityLabel(fullScreen ? "退出全屏预览" : "全屏预览")
                    .padding(12)
                }
                .clipShape(RoundedRectangle(cornerRadius: fullScreen ? 0 : 11))
        }
        .frame(minHeight: 230, maxHeight: .infinity)
    }

    private func pill(_ label: String, tone: Color) -> some View {
        Text(label).font(.caption.weight(.semibold)).foregroundStyle(tone)
            .padding(.horizontal, 9).padding(.vertical, 5)
            .background(.black.opacity(0.85), in: Capsule())
    }

    private var settings: some View {
        VStack(alignment: .leading, spacing: 8) {
            Grid(alignment: .leading, horizontalSpacing: 12, verticalSpacing: 7) {
                GridRow {
                    Text("采集设备")
                    if model.simulated {
                        Text("模拟视频输入").foregroundStyle(.secondary).frame(maxWidth: .infinity, alignment: .leading)
                    } else {
                        Picker("采集设备", selection: Binding(get: { model.videoID }, set: model.chooseVideo)) {
                            if model.videoID.isEmpty { Text("未连接或所选设备已断开").tag("") }
                            ForEach(model.videos) { Text($0.name).tag($0.id) }
                        }
                        .labelsHidden()
                        .disabled(model.busy || model.configuring)
                    }
                    Text(videoStatus).foregroundStyle(model.signal.video ? accent : Color.secondary)
                    Button("刷新", systemImage: "arrow.clockwise") { model.refresh() }
                        .disabled(model.configuring || model.busy || model.simulated)
                }
                GridRow {
                    Text("游戏音频")
                    audioPicker(.game)
                    Text(audioStatus(.game)).foregroundStyle(.secondary).lineLimit(1)
                        .help(model.gameName)
                    Toggle("监听", isOn: $model.monitoring).toggleStyle(.checkbox)
                        .disabled(!model.report.gameConnected)
                }
                GridRow {
                    Text("麦克风")
                    audioPicker(.microphone)
                    Text(audioStatus(.microphone)).foregroundStyle(.secondary).lineLimit(1)
                        .help(model.micName)
                    Button("测试") { model.testMicrophone() }.disabled(model.testing || model.configuring)
                }
            }
            Divider()
            voiceControls
            if !model.test.isEmpty { Text(model.test).font(.caption).foregroundStyle(.secondary) }
            Divider()
            HStack(spacing: 20) {
                meter("游戏声音", level: model.signal.game, gain: $model.gameGain, muted: $model.gameMute)
                meter("麦克风", level: model.signal.microphone, gain: $model.micGain, muted: $model.micMute)
            }
        }
        .controlSize(.small)
        .padding(12)
        .background(panel, in: RoundedRectangle(cornerRadius: 10))
    }

    private var voiceControls: some View {
        HStack(spacing: 10) {
            Group {
                Toggle("AI 降噪", isOn: Binding(get: { model.voiceMode != .off }, set: model.toggleNoiseReduction))
                    .toggleStyle(.checkbox)
                Picker("降噪模式", selection: $model.voiceMode) {
                    ForEach(NoiseReductionMode.allCases) { Text($0.label).tag($0) }
                }.fixedSize()
                Toggle("噪声门", isOn: $model.noiseGate).toggleStyle(.checkbox)
                Toggle("自动音量", isOn: $model.automaticLevel).toggleStyle(.checkbox)
                    .help("启用人声压缩和自动补偿增益")
            }.disabled(model.configuring || model.testing)
            Spacer(minLength: 0)
            Group {
                Button("原始声音") { model.playComparison(processed: false) }
                Button("降噪声音") { model.playComparison(processed: true) }
                    .help("试听麦克风测试时的完整处理效果")
            }.disabled(!model.hasComparison || model.testing || model.busy)
        }
    }

    @ViewBuilder
    private func audioPicker(_ source: AudioSource) -> some View {
        let name = source == .game ? model.gameName : model.micName
        if model.simulated {
            Text(name).foregroundStyle(.secondary)
        } else {
            Picker(source == .game ? "游戏音频" : "麦克风",
                   selection: Binding(get: { source == .game ? model.gameID : model.micID },
                                      set: { model.chooseAudio(source, id: $0) })) {
                Text("自动 · \(name)").tag("auto")
                Text("关闭").tag("off")
                let id = source == .game ? model.gameID : model.micID
                if id != "auto", id != "off", !model.audios.contains(where: { $0.id == id }) {
                    Text("所选设备已断开").tag(id)
                }
                ForEach(model.audios) { Text($0.name).tag($0.id) }
            }
            .labelsHidden().disabled(model.busy || model.configuring)
        }
    }

    private func meter(_ title: String, level: Float, gain: Binding<Double>, muted: Binding<Bool>) -> some View {
        let db = 20 * log10(max(0.001, level))
        let fraction = Double(min(1, max(0, (db + 60) / 60)))
        return VStack(alignment: .leading, spacing: 5) {
            HStack {
                Text(title).font(.caption.weight(.semibold))
                ProgressView(value: fraction)
                    .tint(accent)
                    .accessibilityLabel("\(title)电平")
                Toggle("静音", isOn: muted).toggleStyle(.checkbox)
                    .accessibilityLabel("\(title)静音")
            }
            Slider(value: gain, in: 0...1) {
                Text("\(Int((gain.wrappedValue * 100).rounded()))%").monospacedDigit()
            }
            .accessibilityLabel("\(title)音量")
        }
        .frame(maxWidth: .infinity)
    }

    private var footer: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Picker("录制格式", selection: Binding(get: { model.mode }, set: model.chooseMode)) {
                    if model.mode == nil { Text("无可用格式").tag(nil as VideoMode?) }
                    ForEach(model.modes) { Text($0.label).tag(Optional($0)) }
                }
                .fixedSize().disabled(model.busy || model.configuring || model.modes.isEmpty)
                Button("设备格式") { showingFormats = true }.disabled(model.configuring)
                Text("H.264 硬件编码 · MP4").foregroundStyle(.secondary)
                Spacer()
                Text(elapsed).font(.system(.title3, design: .monospaced)).monospacedDigit()
                    .foregroundStyle(model.busy ? accent : Color.secondary)
                    .accessibilityLabel("录制时间 \(elapsed)")
            }.controlSize(.small)
            if !model.simulated, model.mode != nil, !model.modes.contains(.preferred) {
                Text("设备未报告 1920 × 1080 · 60 FPS，已选择可用格式。")
                    .font(.caption).foregroundStyle(.orange)
            }
            HStack {
                Label("保存位置", systemImage: "folder").foregroundStyle(.secondary)
                Text(model.folder.path(percentEncoded: false)).lineLimit(1).truncationMode(.middle)
                    .help(model.folder.path(percentEncoded: false))
                Spacer()
                Button("修改") { model.selectFolder() }.disabled(model.busy)
                Button("打开文件夹") { model.openFolder() }
            }.controlSize(.small)
            let message = [model.permission, model.report.issues.joined(separator: " "), model.status]
                .filter { !$0.isEmpty }.joined(separator: " ")
            if !message.isEmpty {
                Text(message).font(.caption).foregroundStyle(.secondary)
                    .lineLimit(3).textSelection(.enabled).help(message)
            }
            HStack {
                Button("开始录制", systemImage: "record.circle") { model.record() }
                    .buttonStyle(.borderedProminent).tint(accent).foregroundStyle(.black)
                    .disabled(!model.canRecord)
                Button("停止录制", systemImage: "stop.fill") { model.stop() }.disabled(!model.canStop)
                if let output = model.output {
                    Text(output.lastPathComponent).font(.caption).lineLimit(1).truncationMode(.middle)
                        .help(output.path(percentEncoded: false))
                    if !model.busy { Button("在访达中显示") { model.revealOutput() }.controlSize(.small) }
                }
                Spacer(minLength: 0)
            }
        }
    }

    private var videoStatus: String {
        if model.configuring { return "连接中" }
        if model.signal.video {
            return model.signal.fps.map { String(format: "有信号 · 实测 %.1f FPS", $0) } ?? "有信号"
        }
        if model.session != nil { return "已连接 · 无信号" }
        return "未连接"
    }

    private func audioStatus(_ source: AudioSource) -> String {
        let connected = source == .game ? model.report.gameConnected : model.report.microphoneConnected
        let active = source == .game ? model.signal.gameActive : model.signal.microphoneActive
        if connected { return active ? "有音频输入" : "已连接 · 等待音频" }
        if model.configuring { return "连接中" }
        if (source == .game ? model.gameID : model.micID) == "off" { return "已关闭" }
        return source == .game ? "无输入" : "未连接"
    }

    private var elapsed: String {
        let seconds = max(0, Int(model.signal.elapsed))
        return String(format: "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    }
}
