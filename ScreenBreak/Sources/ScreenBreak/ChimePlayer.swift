import AVFoundation
import Foundation

/// Synthesizes soft harmonic start and completion chimes in memory with zero external files.
final class ChimePlayer {
    private var player: AVAudioPlayer?

    func playStartChime(volume: Double = Prefs.chimeVolume) {
        let data = Self.buildChimeWAV(
            notes: [(523.25, 0.0, 1.35), (783.99, 0.04, 1.30)],
            totalDuration: 1.45
        )
        play(wavData: data, volume: volume)
    }

    func playEndChime(volume: Double = Prefs.chimeVolume) {
        let data = Self.buildChimeWAV(
            notes: [(659.25, 0.0, 0.70), (783.99, 0.22, 0.95)],
            totalDuration: 1.25
        )
        play(wavData: data, volume: volume)
    }

    private func play(wavData: Data, volume: Double) {
        do {
            let audioPlayer = try AVAudioPlayer(data: wavData)
            audioPlayer.volume = Float(min(1.0, max(0.0, volume)))
            audioPlayer.prepareToPlay()
            audioPlayer.play()
            player = audioPlayer
        } catch {
            // Silently ignore if audio output is unavailable.
        }
    }

    private static func buildChimeWAV(
        notes: [(frequency: Double, start: Double, duration: Double)],
        totalDuration: Double
    ) -> Data {
        let sampleRate = 44_100
        let sampleCount = Int(Double(sampleRate) * totalDuration)
        var samples = [Int16](repeating: 0, count: sampleCount)

        for index in 0..<sampleCount {
            let t = Double(index) / Double(sampleRate)
            var mixed = 0.0

            for note in notes {
                let localT = t - note.start
                guard localT >= 0, localT < note.duration else { continue }
                let attack = min(1.0, localT / 0.035)
                let decay = exp(-3.4 * localT / note.duration)
                let envelope = attack * decay
                let fundamental = sin(2.0 * .pi * note.frequency * localT)
                let harmonic = 0.22 * sin(2.0 * .pi * (note.frequency * 2.0) * localT) * exp(-5.0 * localT)
                mixed += (fundamental + harmonic) * envelope * 0.28
            }

            let clamped = max(-1.0, min(1.0, mixed))
            samples[index] = Int16(clamped * Double(Int16.max))
        }

        let dataSize = UInt32(sampleCount * MemoryLayout<Int16>.size)
        var wav = Data()
        wav.append("RIFF".data(using: .ascii)!)
        wav.append(littleEndian: UInt32(36) + dataSize)
        wav.append("WAVE".data(using: .ascii)!)
        wav.append("fmt ".data(using: .ascii)!)
        wav.append(littleEndian: UInt32(16))
        wav.append(littleEndian: UInt16(1))
        wav.append(littleEndian: UInt16(1))
        wav.append(littleEndian: UInt32(sampleRate))
        wav.append(littleEndian: UInt32(sampleRate * 2))
        wav.append(littleEndian: UInt16(2))
        wav.append(littleEndian: UInt16(16))
        wav.append("data".data(using: .ascii)!)
        wav.append(littleEndian: dataSize)

        samples.withUnsafeBufferPointer { ptr in
            wav.append(UnsafeBufferPointer(
                start: UnsafeRawPointer(ptr.baseAddress!).assumingMemoryBound(to: UInt8.self),
                count: Int(dataSize)
            ))
        }
        return wav
    }
}

private extension Data {
    mutating func append<T: FixedWidthInteger>(littleEndian value: T) {
        var le = value.littleEndian
        Swift.withUnsafeBytes(of: &le) { bytes in
            append(contentsOf: bytes)
        }
    }
}
