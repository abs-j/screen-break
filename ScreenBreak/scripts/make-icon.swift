import AppKit

// Draws the app icon (a white eye on a teal-to-blue rounded square) at every size macOS needs,
// then packs them into Resources/AppIcon.icns with iconutil.
func render(_ size: Int) -> Data {
    let rep = NSBitmapImageRep(bitmapDataPlanes: nil, pixelsWide: size, pixelsHigh: size, bitsPerSample: 8,
                               samplesPerPixel: 4, hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB,
                               bytesPerRow: 0, bitsPerPixel: 0)!
    NSGraphicsContext.saveGraphicsState()
    NSGraphicsContext.current = NSGraphicsContext(bitmapImageRep: rep)
    let s = CGFloat(size)
    let inset = s * 0.098
    let body = NSRect(x: inset, y: inset, width: s - 2 * inset, height: s - 2 * inset)

    let shadow = NSShadow()
    shadow.shadowColor = NSColor.black.withAlphaComponent(0.3)
    shadow.shadowOffset = NSSize(width: 0, height: -s * 0.012)
    shadow.shadowBlurRadius = s * 0.025
    NSGraphicsContext.saveGraphicsState()
    shadow.set()
    NSColor.black.setFill()
    NSBezierPath(roundedRect: body, xRadius: body.width * 0.225, yRadius: body.width * 0.225).fill()
    NSGraphicsContext.restoreGraphicsState()

    let bg = NSBezierPath(roundedRect: body, xRadius: body.width * 0.225, yRadius: body.width * 0.225)
    NSGradient(starting: NSColor(red: 0.13, green: 0.72, blue: 0.68, alpha: 1),
               ending: NSColor(red: 0.10, green: 0.28, blue: 0.62, alpha: 1))!.draw(in: bg, angle: -60)

    let cx = s / 2, cy = s / 2
    let w = body.width * 0.66, h = body.width * 0.36
    let eye = NSBezierPath()
    eye.move(to: NSPoint(x: cx - w / 2, y: cy))
    eye.curve(to: NSPoint(x: cx + w / 2, y: cy),
              controlPoint1: NSPoint(x: cx - w * 0.22, y: cy + h * 1.15),
              controlPoint2: NSPoint(x: cx + w * 0.22, y: cy + h * 1.15))
    eye.curve(to: NSPoint(x: cx - w / 2, y: cy),
              controlPoint1: NSPoint(x: cx + w * 0.22, y: cy - h * 1.15),
              controlPoint2: NSPoint(x: cx - w * 0.22, y: cy - h * 1.15))
    eye.close()
    NSColor.white.setFill(); eye.fill()

    func circle(_ r: CGFloat, _ color: NSColor) {
        color.setFill()
        NSBezierPath(ovalIn: NSRect(x: cx - r, y: cy - r, width: 2 * r, height: 2 * r)).fill()
    }
    NSGraphicsContext.saveGraphicsState()
    eye.addClip()
    circle(h * 0.62, NSColor(red: 0.12, green: 0.45, blue: 0.70, alpha: 1))
    circle(h * 0.30, NSColor(red: 0.05, green: 0.12, blue: 0.28, alpha: 1))
    NSGraphicsContext.restoreGraphicsState()
    NSColor.white.setFill()
    let hr = h * 0.11
    NSBezierPath(ovalIn: NSRect(x: cx + h * 0.12, y: cy + h * 0.14, width: hr * 2, height: hr * 2)).fill()

    NSGraphicsContext.restoreGraphicsState()
    return rep.representation(using: .png, properties: [:])!
}

let dir = CommandLine.arguments[1]
let set = dir + "/AppIcon.iconset"
try? FileManager.default.removeItem(atPath: set)
try! FileManager.default.createDirectory(atPath: set, withIntermediateDirectories: true)
for base in [16, 32, 128, 256, 512] {
    try! render(base).write(to: URL(fileURLWithPath: "\(set)/icon_\(base)x\(base).png"))
    try! render(base * 2).write(to: URL(fileURLWithPath: "\(set)/icon_\(base)x\(base)@2x.png"))
}
try! render(1024).write(to: URL(fileURLWithPath: dir + "/AppIcon-1024.png"))
