import Foundation
import Network

/// Listens for the Android app on TCP port 48800 (advertised over Bonjour as _logicremote._tcp).
/// Wire format: each message is [length byte][MIDI bytes...]. Only a safe subset of MIDI is forwarded.
final class RemoteServer: ObservableObject {
    static let port = NWEndpoint.Port(rawValue: 48800)!

    @Published private(set) var clientCount = 0
    @Published private(set) var status = "Starting…"

    private final class Peer {
        let conn: NWConnection
        var buffer = [UInt8]()
        init(_ conn: NWConnection) { self.conn = conn }
    }

    private var peers: [ObjectIdentifier: Peer] = [:]
    private var listener: NWListener?
    private let midi = MIDIOut()

    func start() {
        midi.onReceive = { [weak self] bytes in
            DispatchQueue.main.async {
                self?.broadcastMIDI(bytes)
            }
        }
        do {
            let params = NWParameters.tcp
            if let tcp = params.defaultProtocolStack.transportProtocol as? NWProtocolTCP.Options {
                tcp.noDelay = true
            }
            let l = try NWListener(using: params, on: Self.port)
            l.service = NWListener.Service(name: Host.current().localizedName ?? "Mac", type: "_logicremote._tcp")
            l.stateUpdateHandler = { [weak self] state in
                switch state {
                case .ready: self?.status = "Ready"
                case .failed(let error): self?.status = "Error: \(error)"
                default: break
                }
            }
            l.newConnectionHandler = { [weak self] conn in self?.accept(conn) }
            l.start(queue: .main)
            listener = l
        } catch {
            status = "Error: \(error.localizedDescription)"
        }
    }

    private func accept(_ conn: NWConnection) {
        let peer = Peer(conn)
        peers[ObjectIdentifier(peer)] = peer
        clientCount = peers.count
        conn.stateUpdateHandler = { [weak self, weak peer] state in
            guard let self, let peer else { return }
            switch state {
            case .failed, .cancelled: self.drop(peer)
            default: break
            }
        }
        conn.start(queue: .main)
        read(peer)
    }

    private func read(_ peer: Peer) {
        peer.conn.receive(minimumIncompleteLength: 1, maximumLength: 4096) { [weak self, weak peer] data, _, done, error in
            guard let self, let peer else { return }
            if let data, !data.isEmpty {
                peer.buffer.append(contentsOf: data)
                self.drain(peer)
            }
            if error != nil || done {
                peer.conn.cancel()
                self.drop(peer)
            } else {
                self.read(peer)
            }
        }
    }

    private func drop(_ peer: Peer) {
        if peers.removeValue(forKey: ObjectIdentifier(peer)) != nil {
            clientCount = peers.count
        }
    }

    private func broadcastMIDI(_ bytes: [UInt8]) {
        guard !bytes.isEmpty else { return }
        var offset = 0
        while offset < bytes.count {
            let end = min(offset + 255, bytes.count)
            let chunk = Array(bytes[offset..<end])
            let frame = Data([UInt8(chunk.count)] + chunk)
            for peer in Array(peers.values) {
                peer.conn.send(content: frame, completion: .contentProcessed { [weak self, weak peer] error in
                    guard let self, let peer, error != nil else { return }
                    DispatchQueue.main.async {
                        peer.conn.cancel()
                        self.drop(peer)
                    }
                })
            }
            offset = end
        }
    }

    private func drain(_ peer: Peer) {
        while let len = peer.buffer.first.map({ Int($0) }) {
            if len == 0 || len > 16 {          // malformed stream: hang up
                peer.buffer.removeAll()
                peer.conn.cancel()
                return
            }
            guard peer.buffer.count >= 1 + len else { return }
            let msg = Array(peer.buffer[1...len])
            peer.buffer.removeFirst(1 + len)
            if Self.isAllowed(msg) { midi.send(msg) }   // keepalives (0xFE) are dropped here
        }
    }

    /// Allow only note/button, fader, control-change, and MMC transport messages.
    static func isAllowed(_ m: [UInt8]) -> Bool {
        guard let status = m.first else { return false }
        switch status & 0xF0 {
        case 0xB0, 0x90, 0x80:
            return m.count == 3 && m[1] < 0x80 && m[2] < 0x80
        case 0xE0:
            return m.count == 3 && (status & 0x0F) <= 8 && m[1] < 0x80 && m[2] < 0x80
        default:
            break
        }
        if m.count == 6, m[0] == 0xF0, m[1] == 0x7F, m[2] == 0x7F, m[3] == 0x06, m[5] == 0xF7 {
            return [0x01, 0x02, 0x04, 0x05, 0x06, 0x07, 0x09].contains(m[4])
        }
        return false
    }
}
