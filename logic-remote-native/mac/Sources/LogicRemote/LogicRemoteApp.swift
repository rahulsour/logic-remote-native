import SwiftUI

@main
struct LogicRemoteApp: App {
    @StateObject private var server: RemoteServer

    init() {
        let s = RemoteServer()
        s.start()
        _server = StateObject(wrappedValue: s)
    }

    var body: some Scene {
        MenuBarExtra("Logic Remote", systemImage: "slider.vertical.3") {
            Text(server.clientCount == 0 ? "Waiting for your phone…" : "Phone connected")
            Text("Server: \(server.status)")
            Text("MIDI port: Logic Remote")
            Divider()
            Button("Quit Logic Remote") { NSApplication.shared.terminate(nil) }
        }
    }
}
