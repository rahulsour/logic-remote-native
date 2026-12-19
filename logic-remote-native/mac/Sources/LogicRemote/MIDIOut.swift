import CoreMIDI

/// Exposes the two virtual MIDI endpoints used by Logic's Mackie Control surface.
final class MIDIOut {
    private var client = MIDIClientRef()
    private var source = MIDIEndpointRef()
    private var destination = MIDIEndpointRef()

    var onReceive: (([UInt8]) -> Void)?

    init() {
        MIDIClientCreate("Logic Remote" as CFString, nil, nil, &client)
        MIDISourceCreate(client, "Logic Remote" as CFString, &source)
        MIDIDestinationCreateWithBlock(client, "Logic Remote" as CFString, &destination) { [weak self] packetList, _ in
            for packet in packetList.unsafeSequence() {
                let length = min(Int(packet.pointee.length), MemoryLayout.size(ofValue: packet.pointee.data))
                guard length > 0 else { continue }
                let bytes = withUnsafeBytes(of: packet.pointee.data) { Array($0.prefix(length)) }
                self?.onReceive?(bytes)
            }
        }
    }

    func send(_ bytes: [UInt8]) {
        guard !bytes.isEmpty, bytes.count <= 64 else { return }
        var buffer = [UInt8](repeating: 0, count: 256)
        buffer.withUnsafeMutableBytes { raw in
            let list = raw.baseAddress!.assumingMemoryBound(to: MIDIPacketList.self)
            let packet = MIDIPacketListInit(list)
            _ = MIDIPacketListAdd(list, raw.count, packet, 0, bytes.count, bytes)
            MIDIReceived(source, list)
        }
    }
}
