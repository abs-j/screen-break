import Cocoa

let timings: [(key:String,label:String,initial:Int,range:ClosedRange<Int>,unit:String)] = [
    ("session","Focus session",20,1...240,"min"),
    ("lead","Advance warning",60,1...60,"sec"),
    ("eyes","Rest your eyes",30,5...1800,"sec"),
    ("mind","Take a breath",60,5...1800,"sec"),
    ("move","Move & hydrate",120,5...1800,"sec"),
    ("snooze","Snooze length",5,1...60,"min"),
    ("extra","Extra time after snooze",50,0...200,"%"),
    ("hold","Hold to skip",3,1...15,"sec"),
    ("idle","Pause after inactivity",120,10...1800,"sec")
]

final class TimingEditor:NSObject {
    unowned let model:Model
    let window = NSWindow(contentRect:NSRect(x:0,y:0,width:748,height:510),styleMask:[.titled,.closable],backing:.buffered,defer:false)
    var fields = [NSTextField]()
    let feedback = NSTextField(labelWithString:"")
    var controls = [String:NSButton]()
    let volume = NSPopUpButton(frame:.zero,pullsDown:false)
    init(_ model:Model){
        self.model = model
        super.init()
        window.title = "ScreenBreak · Settings"
        window.collectionBehavior = [.moveToActiveSpace]
        window.isReleasedWhenClosed = false
        window.center()
        let root = window.contentView!
        func place(_ v:NSView,_ x:Int,_ y:Int,_ width:Int,_ height:Int){
            v.frame = NSRect(x:x,y:y,width:width,height:height)
            root.addSubview(v)
        }
        let heading = NSTextField(labelWithString:"Your break schedule")
        heading.font = .systemFont(ofSize:21,weight:.semibold)
        place(heading,24,456,380,32)
        for (n,t) in timings.enumerated(){
            let y = 418 - n*37
            place(NSTextField(labelWithString:t.label),24,y,190,21)
            let f = NSTextField()
            f.alignment = .right
            place(f,218,y,72,24)
            fields.append(f)
            let unit = NSTextField(labelWithString:"\(t.range.lowerBound)–\(t.range.upperBound) \(t.unit)")
            unit.textColor = .secondaryLabelColor
            place(unit,302,y,130,21)
        }
        let divider = NSBox()
        divider.boxType = .separator
        place(divider,432,98,1,390)
        let header = NSTextField(labelWithString:"Automatic controls")
        header.font = heading.font
        place(header,455,456,280,32)
        for (n,key) in ["video","wait","reset","full","boot","sound"].enumerated(){
            let label = model.switches[key]?.title ?? "Soft chimes"
            let check = NSButton(checkboxWithTitle:label,target:self,action:#selector(change(_:)))
            controls[key] = check
            place(check,455,417-n*32,280,24)
        }
        volume.addItems(withTitles:["10%","25%","50%","75%","100%"])
        volume.target=self
        volume.action = #selector(setVolume)
        place(volume,451,211,90,32)
        place(NSButton(title:"Preview chime",target:model,action:#selector(Model.previewSound)),546,211,168,32)
        place(NSButton(title:"Test break notification",target:self,action:#selector(preview)),450,159,270,34)
        place(NSButton(title:"Reset session",target:self,action:#selector(restart)),450,117,270,34)
        feedback.font = .systemFont(ofSize:12)
        place(feedback,24,76,705,24)
        let reset = NSButton(title:"Default timings",target:self,action:#selector(defaults))
        let save = NSButton(title:"Save",target:self,action:#selector(apply))
        save.keyEquivalent = "\r"
        place(reset,16,24,145,34)
        place(save,607,24,120,34)
    }
    func refresh(){
        for (key,button) in controls {
            button.state = model.switches[key]?.state ?? (model.store.bool(forKey:"sound") ? .on : .off)
        }
        volume.selectItem(withTitle:"\(model.store.integer(forKey:"volume"))%")
    }
    @objc func change(_ button:NSButton){
        guard let key=controls.first(where:{$0.value === button})?.key else{return}
        if let item=model.switches[key]{model.changeOption(item)}else{model.toggle()}
        refresh()
    }
    @objc func setVolume(){
        let level=[10,25,50,75,100][volume.indexOfSelectedItem]
        model.store.set(level,forKey:"volume")
        if let levels=model.item.menu?.item(withTitle:"Quick options")?.submenu?.item(withTitle:"Chime volume")?.submenu {
            for i in levels.items {i.state = i.tag==level ? .on : .off}
        }
    }
    @objc func preview(){
        feedback.stringValue="Preview uses saved timings. Start shows a five-second sample. Snooze dismisses it."
        model.testNotification()
    }
    @objc func restart(){
        model.resetSession()
        feedback.stringValue="Session reset to \(model.store.integer(forKey:"session")) minutes. Your next break and statistics are unchanged."
    }
    func show(){
        refresh()
        for (i,t) in timings.enumerated(){fields[i].integerValue = model.store.integer(forKey:t.key)}
        feedback.stringValue = "Save applies timings. Automatic controls and sound changes take effect immediately."
        NSApp.activate(ignoringOtherApps:true)
        window.orderFrontRegardless()
        window.makeKeyAndOrderFront(nil)
    }
    @objc func defaults(){
        for (i,t) in timings.enumerated(){fields[i].integerValue = t.initial}
        feedback.stringValue = "Choose Save to restore the default timings."
    }
    @objc func apply(){
        var values = [String:Int]()
        for (i,t) in timings.enumerated(){
            guard let v = Int(fields[i].stringValue),t.range.contains(v) else {
                fields[i].selectText(nil)
                feedback.stringValue = "Enter a whole number in the range shown."
                return
            }
            values[t.key] = v
        }
        for (k,v) in values {model.store.set(v,forKey:k)}
        model.loadTiming()
        window.orderOut(nil)
        model.tick()
    }
}
