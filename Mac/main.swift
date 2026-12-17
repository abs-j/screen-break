import Cocoa
import CoreAudio
import AVFoundation

func busy() -> Bool {
    func read(_ id: AudioObjectID,_ selector: AudioObjectPropertySelector,_ scope: AudioObjectPropertyScope = kAudioObjectPropertyScopeGlobal) -> UInt32 {
        var a = AudioObjectPropertyAddress(mSelector: selector,mScope: scope,mElement: 0)
        var n: UInt32 = 4, v: UInt32 = 0
        return AudioObjectGetPropertyData(id,&a,0,nil,&n,&v) == 0 ? v : 0
    }
    let mic = read(1,kAudioHardwarePropertyDefaultInputDevice)
    if mic != 0 && read(mic,kAudioDevicePropertyDeviceIsRunningSomewhere) != 0 { return true }
    return AVCaptureDevice.DiscoverySession(deviceTypes: [.builtInWideAngleCamera,.external,.continuityCamera], mediaType:.video,position:.unspecified).devices.contains { $0.isInUseByAnotherApplication }
}
let mint = Color(red:0.59,green:0.88,blue:0.78)
import SwiftUI
class Model: ObservableObject {
    let cycle = Cycle()
    var demo:Cycle?
    var demoUntil = 0.0
    var hold:Double?
    @objc func testNotification(){
        if demo != nil { demo = nil }
        else if cycle.resting || cycle.warning(lead) || deviceBusy || presenting || asleep {
            NSSound.beep()
            editor?.feedback.stringValue = "Preview unavailable during a live warning, break or call."
            return
        } else {
            demo = cycle.preview(lead)
            demoUntil = ProcessInfo.processInfo.systemUptime + min(10,Double(lead))
        }
        tick()
    }
    func sampleStart(){
        guard let demo else {return}
        demo.start()
        demoUntil = ProcessInfo.processInfo.systemUptime + demo.duration
        tone()
        tick()
    }
    let item = NSStatusBar.system.statusItem(withLength:NSStatusItem.variableLength)
    var windows = [NSPanel](), mode = 0, blocked = false, asleep = false
    var last = ProcessInfo.processInfo.systemUptime, sensorTime = 0.0
    let store = UserDefaults.standard
    var lead: Int { store.integer(forKey:"lead") }
    var name: String { ["Rest your eyes","Take a breath","Move & hydrate"][cycle.index] }
    var tip = ""
    var deviceBusy = false, video = false, presenting = false, pauseEnd = 0.0
    var lastPresence = Date(), sleepSince:Date?
    var day = 0
    let today = NSMenuItem(), pauseMenu = NSMenuItem(), choices = NSMenu()
    var switches = [String:NSMenuItem]()
    lazy var audio = AVAudioEngine()
    lazy var player = AVAudioPlayerNode()
    func tone(test:Bool = false) {
        guard test || store.bool(forKey:"sound") else {return}
        let fmt = AVAudioFormat(standardFormatWithSampleRate:44100,channels:1)!
        if player.engine == nil {audio.attach(player); audio.connect(player,to:audio.mainMixerNode,format:fmt)}
        guard let b = AVAudioPCMBuffer(pcmFormat:fmt,frameCapacity:44100) else{return}
        b.frameLength = 44100
        for i in 0..<44100 {
            let t = Double(i)/44100
            b.floatChannelData![0][i] = Float(0.12 * sin(2 * .pi * 528 * t) * min(1,t*80) * exp(-6*t))
        }
        player.volume = Float(store.integer(forKey:"volume"))/100
        do {try audio.start(); player.scheduleBuffer(b); player.play()} catch {}
    }
    init(){
        store.register(defaults:Dictionary(uniqueKeysWithValues:timings.map { ($0.key,$0.initial) }))
        store.register(defaults:["video":true,"wait":false,"reset":true,"volume":50])
        cycle.recorded = { [weak self] done in self?.record(done) }
        loadTiming()
        let nc = NSWorkspace.shared.notificationCenter
        for (event,off) in [(NSWorkspace.screensDidSleepNotification,true),(NSWorkspace.screensDidWakeNotification,false),(NSWorkspace.sessionDidResignActiveNotification,true),(NSWorkspace.sessionDidBecomeActiveNotification,false)] {
            nc.addObserver(forName:event,object:nil,queue:.main){[weak self] _ in self?.sleepChanged(off)}
        }
        let menu = NSMenu()
        menu.addItem(withTitle:"",action:nil,keyEquivalent:"")
        func add(_ title:String,_ action:Selector,_ tag:Int = 0){
            let i = menu.addItem(withTitle:title,action:action,keyEquivalent:"")
            i.target = self; i.tag = tag
        }
        add("Start break now",#selector(start))
        menu.addItem(.separator())
        add("Settings…",#selector(settings))
        menu.items[3].keyEquivalent = ","
        add("Soft chimes",#selector(toggle))
        add("Test break notification",#selector(testNotification))
        menu.addItem(.separator())
        add("Reset session",#selector(resetSession))
        setupExtras(menu)
        menu.addItem(.separator())
        menu.addItem(withTitle:"Quit ScreenBreak",action:#selector(NSApplication.terminate(_:)),keyEquivalent:"q")
        item.menu = menu
        tick()
        RunLoop.main.add(Timer(timeInterval:0.1,repeats:true){[weak self] _ in self?.tick()},forMode:.common)
    }
    @objc func resetSession(){
        demo=nil
        hold=nil
        cycle.restartSession()
        lastPresence=Date()
        last=ProcessInfo.processInfo.systemUptime
        tick()
    }
    var editor: TimingEditor?
    @objc func settings(){
        if editor == nil { editor = TimingEditor(self) }
        syncLogin()
        editor?.show()
    }
    func loadTiming(){
        func value(_ key:String)->Int {store.integer(forKey:key)}
        cycle.configure(minutes:value("session"),lengths:["eyes","mind","move"].map(value),snoozeMinutes:value("snooze"),percent:value("extra"))
    }
    @objc func toggle(){store.set(!store.bool(forKey:"sound"),forKey:"sound"); tick()}
    @objc func start(){if !blocked && !asleep {cycle.start(); tone(); tick()}}
    func tick(){
        let now = ProcessInfo.processInfo.systemUptime
        let dt = now-last; last = now
        if now >= sensorTime {
            refreshSensors()
            sensorTime = now+1
        }
        let paused = now < pauseEnd
        blocked = paused || presenting || deviceBusy
        let keys = CGEventSource.secondsSinceLastEventType(.combinedSessionState,eventType:.keyDown)
        let idle = min(keys,CGEventSource.secondsSinceLastEventType(.combinedSessionState,eventType:.mouseMoved),CGEventSource.secondsSinceLastEventType(.combinedSessionState,eventType:.leftMouseDown),CGEventSource.secondsSinceLastEventType(.combinedSessionState,eventType:.scrollWheel)) 
        let active = video || idle < Double(store.integer(forKey:"idle"))
        if !asleep {
            if video || blocked || cycle.resting {lastPresence = Date()}
            else {
                let recent = Date().addingTimeInterval(-idle)
                if recent > lastPresence {lastPresence = recent}
                if !active && store.bool(forKey:"reset") {cycle.away(-lastPresence.timeIntervalSinceNow)}
            }
        }
        let before = cycle.resting
        if dt < 2 {cycle.advance(dt,active:active,busy:blocked || asleep,typing:keys < 2 && store.bool(forKey:"wait"))}
        if before != cycle.resting {tone()}
        if let sample = demo {
            if now >= demoUntil || deviceBusy || presenting || asleep || cycle.resting || cycle.warning(lead) {
                demo = nil
            } else if sample.resting {sample.left = demoUntil-now}
            else {sample.left = Double(lead)-min(10,Double(lead)) + demoUntil-now}
        }
        let text = paused ? "Paused "+clock(pauseEnd-now) : presenting ? "Presenting" : blocked ? "On call" : cycle.grace > 0 ? "Waiting" : !active && !cycle.resting ? "Idle" : clock(cycle.left)
        item.button?.title = "◷ " + text
        let menu = item.menu!
        menu.items[0].title = "\(name) · \(cycle.misses) skipped"
        menu.items[1].isHidden = blocked || cycle.resting
        menu.items[4].state = store.bool(forKey:"sound") ? .on : .off
        menu.items[5].title = demo == nil ? "Test break notification" : "End notification test"
        menu.items[5].isHidden = false
        if paused != (pauseMenu.submenu == nil) {
            pauseMenu.title = paused ? "Resume timer" : "Pause timer"
            pauseMenu.submenu = paused ? nil : choices
            pauseMenu.action = paused ? #selector(setPause(_:)) : nil
            pauseMenu.target = self
        }
        let next = demo != nil ? (demo!.resting ? 4 : 3) : blocked || asleep ? 0 : cycle.resting ? 2 : active && cycle.warning(lead) ? 1 : 0
        if next != mode { hold = nil
            windows.forEach{$0.orderOut(nil)}; windows.removeAll(); mode = next
            if mode != 0 {
                tip = chooseTip()
                let full = mode == 2 || mode == 4
                for screen in NSScreen.screens.prefix(full && mode == 2 ? NSScreen.screens.count : 1) {
                    let f = screen.visibleFrame
                    let rect = full ? screen.frame : NSRect(x:f.midX-215,y:f.maxY-86,width:430,height:68)
                    let p = NSPanel(contentRect:rect,styleMask:[.borderless,.nonactivatingPanel],backing:.buffered,defer:false)
                    p.isOpaque = false; p.backgroundColor = .clear; p.level = .screenSaver
                    p.collectionBehavior = [.canJoinAllSpaces,.fullScreenAuxiliary,.stationary]
                    p.hidesOnDeactivate = false
                    p.contentView = NSHostingView(rootView:Surface(m:self,full:full,sample:demo))
                    p.setFrame(rect,display:true); p.orderFrontRegardless(); windows.append(p)
                }
            }
        }
    }
}
func clock(_ t:Double)->String {let s = Int(ceil(max(0,t)));return String(format:"%d:%02d",s/60,s%60)}
struct Surface:View {
    let m:Model, full:Bool
    let sample:Cycle?
    var c:Cycle {sample ?? m.cycle}
    var body: some View {
        TimelineView(.animation){ _ in
            let now = ProcessInfo.processInfo.systemUptime
            let left = max(0,c.left - (now-m.last))
            let frac = min(1,left / max(1,full ? c.duration : Double(m.lead)))
            let elapsed = c.duration-left
            let progress = min(1,(now-(m.hold ?? now))/Double(m.store.integer(forKey:"hold")))
            if full {
                VStack(spacing:28){
                    Text(m.name).font(.system(size:38,weight:.light,design:.rounded))
                    ZStack {
                        Circle().stroke(.white.opacity(0.09),lineWidth:5)
                        Circle().trim(from:0,to:frac).stroke(mint,style:StrokeStyle(lineWidth:5,lineCap:.round)).rotationEffect(.degrees(-90))
                        if c.index == 1 {
                            Circle().fill(mint.opacity(0.12)).scaleEffect(0.69-0.21*cos(elapsed * .pi/4))
                            Text(elapsed.truncatingRemainder(dividingBy:8)<4 ? "Breathe in":"Breathe out").offset(y:46)
                        }
                        Text(clock(left)).font(.system(size:52,weight:.light)).monospacedDigit()
                    }.frame(width:248,height:248)
                    Text(m.tip).font(.title3)
                    if sample != nil {
                        Button("End preview"){m.demo = nil;m.tick()}.buttonStyle(.plain)
                    } else {
                    HStack(spacing:36){
                        snooze
                        VStack(spacing:5){
                            Text("Hold to skip").frame(width:110)
                            Capsule().fill(.white.opacity(0.15)).overlay(alignment:.leading){Capsule().fill(mint).frame(width:110*progress)}.frame(width:110,height:3)
                        }.padding().contentShape(Rectangle()).gesture(DragGesture(minimumDistance:0).onChanged{_ in if m.hold == nil {m.hold = ProcessInfo.processInfo.systemUptime}}.onEnded{_ in m.hold = nil})
                        .onChange(of:progress){_,p in if p>=1 {m.hold = nil;c.finish(false);m.tick()}}
                    }.opacity(0.72)
                    }
                }.frame(maxWidth:.infinity,maxHeight:.infinity).foregroundStyle(.white)
                .background(RadialGradient(colors:[Color(red:0.11,green:0.26,blue:0.26),Color(red:0.03,green:0.07,blue:0.11)],center:.center,startRadius:0,endRadius:680))
            } else {
                HStack(spacing:16){
                    VStack(alignment:.leading,spacing:6){
                        Text((sample == nil ? m.name : "Test · "+m.name)+"  "+clock(left)).font(.system(size:12)).monospacedDigit()
                        Capsule().fill(.white.opacity(0.15)).overlay(alignment:.leading){Capsule().fill(mint).frame(width:165*frac)}.frame(width:165,height:3)
                    }
                    Button("Start"){if sample != nil {m.sampleStart()} else {m.start()}}.buttonStyle(.borderedProminent).tint(mint).foregroundStyle(.black)
                    snooze
                }.frame(maxWidth:.infinity,maxHeight:.infinity).foregroundStyle(.white).background(Color(red:0.06,green:0.16,blue:0.18),in:Capsule())
            }
        }
    }
    @ViewBuilder var snooze:some View {
        if !c.delayed { Button("Snooze \(Int(c.snooze/60))m"){if sample != nil {m.demo = nil} else {c.postpone()};m.tick()}.buttonStyle(.plain).help("Adds \(c.extra)% to this break") }
    }
}
let app = NSApplication.shared
app.setActivationPolicy(.accessory)
let model = Model()
app.run()
