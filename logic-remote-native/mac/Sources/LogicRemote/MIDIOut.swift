import CoreMIDI

/// Owns a virtual MIDI source called "Logic Remote". Logic Pro lists it as a MIDI input automatically.
final class MIDIOut {
    private var client = MIDIClientRef()
    private var source = MIDIEndpointRef()

    init() {
        MIDIClientCreate("Logic Remote" as CFString, nil, nil, &client)
        MIDISourceCreate(client, "Logic Remote" as CFString, &source)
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
