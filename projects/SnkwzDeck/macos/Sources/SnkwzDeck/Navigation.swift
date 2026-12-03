import Foundation
import AppKit
import GameController

enum DeckAction: String, CaseIterable { case up, down, left, right, confirm, back, favorite, previousPlatform, nextPlatform, settings, importGames }
struct NavigationPolicy {
    static func move(index: Int, count: Int, columns: Int, action: DeckAction) -> Int {
        guard count > 0 else { return 0 }; let index = min(max(0, index), count - 1); let columns = max(1, columns)
        switch action {
        case .left: return index % columns == 0 ? index : index - 1
        case .right: return index % columns == columns - 1 ? index : min(count - 1, index + 1)
        case .up: return max(index % columns, index - columns)
        case .down: return index + columns < count ? index + columns : (index / columns < (count - 1) / columns ? count - 1 : index)
        default: return index
        }
    }
}
struct InputRepeater {
    private var held = Set<DeckAction>()
    private var next: [DeckAction: TimeInterval] = [:]
    mutating func reset() { held = []; next = [:] }
    mutating func poll(_ pressed: Set<DeckAction>, time: TimeInterval, delay: Double = 0.38, interval: Double = 0.11) -> [DeckAction] {
        var actions: [DeckAction] = []
        for action in DeckAction.allCases where pressed.contains(action) {
            let direction = [DeckAction.up, .down, .left, .right].contains(action)
            if !held.contains(action) { actions.append(action); next[action] = time + delay }
            else if direction && time >= (next[action] ?? .infinity) { actions.append(action); next[action] = time + interval }
        }
        held = pressed; next = next.filter { pressed.contains($0.key) }; return actions
    }
}
@MainActor final class DeckInput: ObservableObject {
    @Published var controllers = "未连接手柄"
    @Published var physicalButtons = "松开全部按键"
    @Published var lastKey = "尚未按键"
    var settings = InputSettings()
    var action: ((DeckAction) -> Void)?
    var enabled = true
    private var timer: Timer?
    private var monitor: Any?
    private var observers: [NSObjectProtocol] = []
    private var menuTracking = false
    private var repeaters: [ObjectIdentifier: InputRepeater] = [:]
    private var rearm = true
    func start() {
        guard timer == nil else { return }
        GCController.shouldMonitorBackgroundEvents = false
        GCController.startWirelessControllerDiscovery(completionHandler: nil)
        timer = Timer.scheduledTimer(withTimeInterval: 1.0 / 60, repeats: true) { [weak self] _ in Task { @MainActor in self?.poll() } }
        observers.append(NotificationCenter.default.addObserver(forName: NSMenu.didBeginTrackingNotification, object: nil, queue: .main) { [weak self] _ in MainActor.assumeIsolated { self?.menuTracking = true } })
        observers.append(NotificationCenter.default.addObserver(forName: NSMenu.didEndTrackingNotification, object: nil, queue: .main) { [weak self] _ in MainActor.assumeIsolated { self?.menuTracking = false } })
        monitor = NSEvent.addLocalMonitorForEvents(matching: .keyDown) { [weak self] event in
            guard let self, self.enabled, !self.menuTracking, NSApp.isActive, NSApp.modalWindow == nil, NSApp.keyWindow?.attachedSheet == nil, !(NSApp.keyWindow?.firstResponder is NSTextView), !(NSApp.keyWindow?.firstResponder is NSTextField), event.modifierFlags.intersection([.command, .control, .option]).isEmpty else { return event }
            self.lastKey = DeckKey.all.first { $0.code == Int(event.keyCode) }?.name ?? "键码 \(event.keyCode)"
            guard let action = self.settings.action(keyCode: Int(event.keyCode)) else { return event }
            if event.isARepeat && ![DeckAction.up, .down, .left, .right].contains(action) { return nil }
            self.action?(action); return nil
        }
    }
    func stop() { timer?.invalidate(); timer = nil; if let monitor { NSEvent.removeMonitor(monitor) }; monitor = nil; observers.forEach { NotificationCenter.default.removeObserver($0) }; observers.removeAll(); GCController.stopWirelessControllerDiscovery() }
    private func poll() {
        let devices = GCController.controllers()
        let label = devices.isEmpty ? "未连接手柄" : devices.map { $0.vendorName ?? "手柄" }.joined(separator: "、")
        if controllers != label { controllers = label }
        let ids = Set(devices.map(ObjectIdentifier.init)); repeaters = repeaters.filter { ids.contains($0.key) }
        var detected = Set<String>()
        for device in devices { detected.formUnion(Self.readButtons(device)) }
        let detectedLabel = detected.isEmpty ? "松开全部按键" : detected.sorted().joined(separator: " · ")
        if physicalButtons != detectedLabel { physicalButtons = detectedLabel }
        guard NSApp.isActive, enabled, NSApp.modalWindow == nil, !menuTracking else { rearm = true; repeaters.removeAll(); return }
        var allPressed = Set<DeckAction>(); var events: [DeckAction] = []
        for device in devices {
            var pressed = settings.actions(buttons: Self.readButtons(device))
            let x: Float; let y: Float
            if let pad = device.extendedGamepad {
                x = abs(pad.dpad.xAxis.value) > Float(settings.deadzone) ? pad.dpad.xAxis.value : (settings.leftStick ? pad.leftThumbstick.xAxis.value : 0)
                y = abs(pad.dpad.yAxis.value) > Float(settings.deadzone) ? pad.dpad.yAxis.value : (settings.leftStick ? pad.leftThumbstick.yAxis.value : 0)
            } else if let pad = device.microGamepad { x = pad.dpad.xAxis.value; y = pad.dpad.yAxis.value }
            else { x = 0; y = 0 }
            if abs(x) > Float(settings.deadzone) || abs(y) > Float(settings.deadzone) { if abs(x) > abs(y) { pressed.insert(x > 0 ? .right : .left) } else { pressed.insert(y > 0 ? .up : .down) } }
            allPressed.formUnion(pressed)
            var repeater = repeaters[ObjectIdentifier(device)] ?? InputRepeater()
            events += repeater.poll(pressed, time: ProcessInfo.processInfo.systemUptime, delay: settings.repeatDelay, interval: settings.repeatInterval); repeaters[ObjectIdentifier(device)] = repeater
        }
        if rearm { if allPressed.isEmpty { rearm = false; repeaters.removeAll() }; return }
        // One physical action can be reported by multiple controllers in the same frame.
        var emitted = Set<DeckAction>()
        for event in events where emitted.insert(event).inserted { action?(event) }
    }
    static func readButtons(_ device: GCController) -> Set<String> {
        var result = Set<String>()
        if let pad = device.extendedGamepad {
            let values: [(String, GCControllerButtonInput?)] = [("a",pad.buttonA),("b",pad.buttonB),("x",pad.buttonX),("y",pad.buttonY),("l",pad.leftShoulder),("r",pad.rightShoulder),("lt",pad.leftTrigger),("rt",pad.rightTrigger),("menu",pad.buttonMenu),("options",pad.buttonOptions)]
            for (name, button) in values where button?.isPressed == true { result.insert(name) }
        } else if let pad = device.microGamepad {
            if pad.buttonA.isPressed { result.insert("a") }; if pad.buttonX.isPressed { result.insert("b") }
        }
        return result
    }
    static func sheetAction(_ action: DeckAction) {
        guard let window = NSApp.keyWindow else { return }
        if action == .down || action == .right { window.selectNextKeyView(nil) }
        else if action == .up || action == .left { window.selectPreviousKeyView(nil) }
        else if action == .confirm {
            if let button = window.firstResponder as? NSButton { button.performClick(nil) }
            else if let event = NSEvent.keyEvent(with: .keyDown, location: .zero, modifierFlags: [], timestamp: ProcessInfo.processInfo.systemUptime, windowNumber: window.windowNumber, context: nil, characters: " ", charactersIgnoringModifiers: " ", isARepeat: false, keyCode: 49) { window.sendEvent(event) }
        }
    }
}

extension Notification.Name {
    static let deckModalAction = Notification.Name("SnkwzDeck.modalAction")
    static let deckSettingsAction = Notification.Name("SnkwzDeck.settingsAction")
    static let deckDetailAction = Notification.Name("SnkwzDeck.detailAction")
}
struct SettingsAction { let tab: Int; let action: DeckAction }
