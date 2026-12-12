import Foundation
final class Cycle {
    var left = 1200.0, index = 0, delayed = false, misses = 0
    var resting = false, duration = 0.0
    var session = 1200.0, breaks = [30.0,60,120], snooze = 300.0, extra = 50
    func configure(minutes:Int, lengths:[Int], snoozeMinutes:Int, percent:Int) {
        let updated = Double(minutes*60)
        if !resting && !delayed && updated != session {
            grace = 0
            left = max(0,left + updated - session)
        }
        session = updated
        breaks = lengths.map { Double($0) }
        snooze = Double(snoozeMinutes*60)
        extra = percent
    }
    var length: Double { breaks[index] * (delayed ? 1+Double(extra)/100 : 1) }
    func warning(_ lead:Int) -> Bool { !resting && left > 0 && left <= Double(lead) }
    func preview(_ lead:Int) -> Cycle {
        let demo = Cycle()
        demo.index = index
        demo.left = Double(lead)
        demo.snooze = snooze
        demo.breaks = [5,5,5]
        return demo
    }
    var grace = 0.0
    var recorded: ((Bool)->Void)?
    func restartSession() {
        left = session
        grace = 0
        duration = 0
        resting = false
        delayed = false
    }
    func away(_ seconds:Double) {
        if seconds >= 300 && !resting && !delayed {left = session; grace = 0}
    }
    func advance(_ seconds: Double, active: Bool, busy: Bool, typing:Bool = false) {
        guard !busy, active || resting else { return }
        left = max(0,left-seconds)
        if left == 0 && !resting && typing && grace < 90 {
            grace += seconds
            return
        }
        if left == 0 {
            if resting { finish(true) } else { start() }
        }
    }
    func start() {
        guard !resting else { return }
        grace = 0
        resting = true
        duration = length
        left = duration
    }
    func postpone() {
        guard !delayed else { return }
        delayed = true
        resting = false
        left = snooze
    }
    func finish(_ done: Bool) {
        guard resting else { return }
        recorded?(done)
        misses = done ? 0 : misses+1
        index = (index+1)%3
        left = session
        delayed = false
        resting = false
    }
}
