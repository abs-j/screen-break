import Cocoa
import IOKit.pwr_mgt
import ServiceManagement

extension Model {
    func setupExtras(_ menu:NSMenu) {
        menu.addItem(today)
        pauseMenu.target = self
        for n in [15,30,60] {
            let i = choices.addItem(withTitle:"\(n) minutes",action:#selector(setPause(_:)),keyEquivalent:"")
            i.tag=n; i.target=self
        }
        menu.addItem(pauseMenu)
        let more = NSMenu()
        let parent = menu.addItem(withTitle:"Quick options",action:nil,keyEquivalent:"")
        parent.submenu = more
        for (key,label) in [("video","Count video playback"),("wait","Wait for a typing pause"),("reset","Reset after 5 minutes away"),("full","Defer in full screen"),("boot","Launch at login")] {
            let i = more.addItem(withTitle:label,action:#selector(changeOption(_:)),keyEquivalent:"")
            switches[key]=i
            i.target=self
            i.representedObject=key
            i.state = store.bool(forKey:key) ? .on : .off
        }
        syncLogin()
        more.addItem(.separator())
        let sound = more.addItem(withTitle:"Chime volume",action:nil,keyEquivalent:"")
        let levels = NSMenu()
        sound.submenu=levels
        for n in [10,25,50,75,100] {
            let i=levels.addItem(withTitle:"\(n)%",action:#selector(volume(_:)),keyEquivalent:"")
            i.tag=n;i.target=self;i.state = store.integer(forKey:"volume")==n ? .on : .off
        }
        more.addItem(withTitle:"Preview chime",action:#selector(previewSound),keyEquivalent:"").target=self
    }
    @objc func volume(_ sender:NSMenuItem){
        store.set(sender.tag,forKey:"volume")
        for i in sender.menu?.items ?? [] {i.state = i === sender ? .on : .off}
    }
    @objc func previewSound(){tone(test:true)}
    @objc func setPause(_ i:NSMenuItem){
        pauseEnd = ProcessInfo.processInfo.systemUptime + Double(i.tag*60)
        tick()
    }
    func syncLogin(){
        let state = SMAppService.mainApp.status
        switches["boot"]?.state = state == .enabled ? .on : state == .requiresApproval ? .mixed : .off
    }
    @objc func changeOption(_ i:NSMenuItem){
        guard let key=i.representedObject as? String else{return}
        if key=="boot" {
            let service = SMAppService.mainApp
            do {
                if service.status == .enabled {try service.unregister()}
                else if service.status != .requiresApproval {try service.register()}
                if service.status == .requiresApproval {SMAppService.openSystemSettingsLoginItems()}
            } catch {
                let alert = NSAlert(error:error)
                alert.informativeText += " Move ScreenBreak to Applications and try again."
                alert.runModal()
            }
            syncLogin()
        }else{
            store.set(!store.bool(forKey:key),forKey:key)
            i.state = store.bool(forKey:key) ? .on : .off
            sensorTime=0
        }
    }
    func sleepChanged(_ off:Bool){
        if off && !asleep {sleepSince=Date()}
        if !off, let start=sleepSince {
            if pauseEnd <= ProcessInfo.processInfo.systemUptime && store.bool(forKey:"reset"){cycle.away(-start.timeIntervalSinceNow)}
            sleepSince=nil
            lastPresence=Date()
        }
        asleep=off
    }
    func refreshSensors(){
        deviceBusy = busy()
        video=false
        var data:Unmanaged<CFDictionary>?
        if store.bool(forKey:"video"), IOPMCopyAssertionsStatus(&data)==0,
           let status=data?.takeRetainedValue() as? [String:Any] {
            video = ["PreventUserIdleDisplaySleep","NoDisplaySleepAssertion"].contains{(status[$0] as? Int ?? 0)>0}
        }
        presenting=false
        if store.bool(forKey:"full"), let pid=NSWorkspace.shared.frontmostApplication?.processIdentifier,
           pid != ProcessInfo.processInfo.processIdentifier,
           let windows = CGWindowListCopyWindowInfo([.optionOnScreenOnly,.excludeDesktopElements],0) as? [[String:Any]] {
            presenting=windows.contains { w in
                guard w[kCGWindowOwnerPID as String] as? Int32 == pid, w[kCGWindowLayer as String] as? Int == 0,
                      let b=w[kCGWindowBounds as String] as? NSDictionary,
                      let rect=CGRect(dictionaryRepresentation:b) else{return false}
                return NSScreen.screens.contains { s in
                    guard let id=s.deviceDescription[NSDeviceDescriptionKey("NSScreenNumber")] as? NSNumber else{return false}
                    return rect.contains(CGDisplayBounds(id.uint32Value).insetBy(dx:2,dy:2))
                }
            }
        }
        let current = Int(Calendar.current.startOfDay(for:Date()).timeIntervalSince1970)
        if day != current {
            day=current
            if store.integer(forKey:"day") != day {
                store.set(day,forKey:"day");store.set(0,forKey:"taken");store.set(0,forKey:"passed")
            }
            updateTotals()
        }
    }
    func record(_ done:Bool){
        let key=done ? "taken":"passed"
        store.set(store.integer(forKey:key)+1,forKey:key)
        store.set(done ? store.integer(forKey:"run")+1 : 0,forKey:"run")
        updateTotals()
    }
    func updateTotals(){
        today.title="Today · \(store.integer(forKey:"taken")) done · \(store.integer(forKey:"passed")) skipped · \(store.integer(forKey:"run")) in a row"
    }
    func chooseTip()->String {
        let hour=Calendar.current.component(.hour,from:Date())
        let slot=hour<12 ? 0 : hour<18 ? 1 : 2
        let tips=[
            ["Look toward the morning sky, away from the sun.","Find a distant tree and soften your gaze.","Look past the screen into the room."],
            ["Start gently with one slow breath.","Unclench your jaw on the exhale.","Let the day go with each exhale."],
            ["Reach up gently and sip some water.","Take a few steps and refill your glass.","Roll your shoulders and sip some water."]]
        let alternate=["Blink slowly, then look across the room.","Let your shoulders drop as you breathe.","Stand tall, stretch and take a sip."]
        return (store.integer(forKey:"taken")+store.integer(forKey:"passed"))%2 == 0 ? tips[cycle.index][slot] : alternate[cycle.index]
    }
}
