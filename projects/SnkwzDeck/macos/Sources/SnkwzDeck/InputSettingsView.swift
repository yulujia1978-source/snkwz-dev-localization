import SwiftUI

struct InputSettingsView: View {
    @EnvironmentObject var library: Library
    @EnvironmentObject var input: DeckInput
    @State private var control = 0
    @State private var status = ""
    var body: some View {
        VStack(alignment: .leading, spacing: 22) {
            Label(input.controllers, systemImage: "gamecontroller").foregroundStyle(.secondary)
            VStack(alignment: .leading, spacing: 12) {
                Text("按键连发").font(.title3.bold())
                Text("打开后，按住该键即可连发。").foregroundStyle(.secondary)
                LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible()), GridItem(.flexible())], spacing: 12) {
                    ForEach(Array(InputSettings.simpleButtons.enumerated()), id: \.offset) { index, button in
                        Toggle(button.0, isOn: turbo(button.1)).toggleStyle(.switch).padding(12)
                            .background(.quaternary, in: RoundedRectangle(cornerRadius: 10)).gamepadOutline(control == index)
                    }
                }
            }
            VStack(alignment: .leading, spacing: 12) {
                Text("一键组合").font(.title3.bold())
                Text("按住 L2 或 R2，即可同时输出所选按键。").foregroundStyle(.secondary)
                comboRow("L2", left: true, index: 6)
                comboRow("R2", left: false, index: 7)
            }
            Text("自动保存 · 下次启动生效 · 按键名称对应 RetroArch 键位").font(.caption).foregroundStyle(.secondary)
            Text(status).font(.caption).foregroundStyle(.secondary)
            Spacer(minLength: 0)
        }.padding(24)
        .onReceive(NotificationCenter.default.publisher(for: .deckSettingsAction)) { notification in
            guard let event = notification.object as? SettingsAction, event.tab == 4 else { return }
            if event.action == .up || event.action == .down { control = min(7, max(0, control + (event.action == .down ? 1 : -1))) }
            else if [.confirm,.left,.right].contains(event.action) {
                if control < 6 { let binding = turbo(InputSettings.simpleButtons[control].1); binding.wrappedValue.toggle() }
                else {
                    let binding = combo(left: control == 6)
                    let values = InputSettings.simpleCombos.map { $0.1 }; let i = values.firstIndex(of: binding.wrappedValue) ?? 0
                    binding.wrappedValue = values[(i + (event.action == .left ? values.count - 1 : 1)) % values.count]
                }
            }
        }
    }
    func turbo(_ button: Int) -> Binding<Bool> {
        Binding(get: { library.inputSettings.simpleTurboButtons?.contains(button) == true }, set: { enabled in
            var value = library.inputSettings.simplified()
            var buttons = Set(value.simpleTurboButtons ?? [])
            if enabled { buttons.insert(button) } else { buttons.remove(button) }
            value.simpleTurboButtons = buttons.sorted(); save(value)
        })
    }
    func combo(left: Bool) -> Binding<Int> {
        Binding(get: { (left ? library.inputSettings.simpleComboL2 : library.inputSettings.simpleComboR2) ?? 0 }, set: { mask in
            var value = library.inputSettings.simplified()
            if left { value.simpleComboL2 = mask } else { value.simpleComboR2 = mask }
            save(value)
        })
    }
    func comboRow(_ title: String, left: Bool, index: Int) -> some View {
        Picker(title, selection: combo(left: left)) {
            ForEach(InputSettings.simpleCombos, id: \.1) { Text($0.0).tag($0.1) }
        }.gamepadOutline(control == index)
    }
    func save(_ value: InputSettings) {
        do { try library.saveInputSettings(value); status = "" }
        catch { status = "保存失败：\(error.localizedDescription)" }
    }
}
