// Картинка для страницы в Google Play (feature graphic 1024×500): значок, название,
// строка о приложении и два телефона нового вида.
//
// swift scripts/feature_graphic.swift <язык> <папка со снимками> <файл.png>
// swift scripts/feature_graphic.swift ru docs/screenshots/emulator_pixel_7_api36/new-ru-light ~/dev/wishapp/store/feature_ru.png
//
// Рамка Pixel 7 из Android Studio, как в store_frames.swift; папку можно задать DEVICE_ART_DIR.
import AppKit
import CoreText

let args = CommandLine.arguments
guard args.count == 4 else {
    print("usage: swift scripts/feature_graphic.swift <ru|en> <shots dir> <out.png>")
    exit(1)
}
let lang = args[1], shotsDir = args[2], outPath = args[3]
let texts: [String: (name: String, line: String)] = [
    "ru": ("Хотелки", "Список желаний, которым легко поделиться с\u{00a0}близкими"),
    "en": ("Wishapp", "A wish list that's easy to\u{00a0}share with loved\u{00a0}ones"),
]
guard let text = texts[lang] else { fatalError("Нет текста для \(lang)") }

let root = URL(fileURLWithPath: #filePath).deletingLastPathComponent().appendingPathComponent("..").standardized
let artDir = ProcessInfo.processInfo.environment["DEVICE_ART_DIR"]
    ?? "/Applications/Android Studio Koala.app/Contents/plugins/android/resources/device-art-resources"

func color(_ hex: UInt32) -> NSColor {
    NSColor(srgbRed: CGFloat((hex >> 16) & 0xFF) / 255, green: CGFloat((hex >> 8) & 0xFF) / 255,
            blue: CGFloat(hex & 0xFF) / 255, alpha: 1)
}
func font(_ file: String, _ size: CGFloat) -> NSFont {
    let url = root.appendingPathComponent("app/src/main/res/font/\(file)")
    guard let descs = CTFontManagerCreateFontDescriptorsFromURL(url as CFURL) as? [CTFontDescriptor],
          let desc = descs.first else { fatalError("Нет шрифта \(url.path)") }
    return CTFontCreateWithFontDescriptor(desc, size, nil) as NSFont
}
func image(_ path: String) -> NSImage {
    guard let img = NSImage(contentsOfFile: path) else { fatalError("Нет файла \(path)") }
    return img
}

let W = 1024.0, H = 500.0
let rep = NSBitmapImageRep(bitmapDataPlanes: nil, pixelsWide: Int(W), pixelsHigh: Int(H), bitsPerSample: 8,
                           samplesPerPixel: 4, hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB,
                           bytesPerRow: 0, bitsPerPixel: 0)!
NSGraphicsContext.saveGraphicsState()
NSGraphicsContext.current = NSGraphicsContext(bitmapImageRep: rep)
NSGraphicsContext.current?.imageInterpolation = .high

// Фон: тон peach и мягкие круги в цветах ярлыков.
color(0xFFE3D3).setFill()
NSRect(x: 0, y: 0, width: W, height: H).fill()
for (hex, x, y, r) in [(0xFBEBB5, 700.0, -120.0, 300.0), (0xE8DFF5, 980.0, 380.0, 220.0), (0xD5E8F5, 560.0, 430.0, 120.0)] {
    color(UInt32(hex)).setFill()
    NSBezierPath(ovalIn: NSRect(x: x - r, y: y - r, width: r * 2, height: r * 2)).fill()
}

// Слева: значок, название и строка.
let left = 64.0
let iconSize = 104.0
let iconRect = NSRect(x: left, y: H - 92 - iconSize, width: iconSize, height: iconSize)
NSGraphicsContext.saveGraphicsState()
NSBezierPath(roundedRect: iconRect, xRadius: iconSize * 0.22, yRadius: iconSize * 0.22).addClip()
image(root.appendingPathComponent("app/src/main/ic_launcher-playstore.png").path).draw(in: iconRect)
NSGraphicsContext.restoreGraphicsState()

let textW = 430.0
let name = NSAttributedString(string: text.name, attributes: [.font: font("unbounded_700.ttf", 64),
                                                              .foregroundColor: color(0x241A15)])
name.draw(at: NSPoint(x: left - 3, y: iconRect.minY - 30 - name.size().height))
let style = NSMutableParagraphStyle()
style.lineHeightMultiple = 1.1
let line = NSAttributedString(string: text.line, attributes: [
    .font: font("onest_500.ttf", 30), .foregroundColor: color(0x66574E), .paragraphStyle: style,
])
let lineH = ceil(line.boundingRect(with: NSSize(width: textW, height: 400), options: [.usesLineFragmentOrigin]).height)
line.draw(with: NSRect(x: left, y: iconRect.minY - 30 - name.size().height - 16 - lineH, width: textW, height: lineH),
          options: [.usesLineFragmentOrigin])

// Справа: два телефона, нижний край уходит за картинку.
let art = "\(artDir)/pixel_7"
let back = image("\(art)/back.webp"), mask = image("\(art)/mask.webp")
let frameW = 1200.0, frameH = 2541.0
func phone(_ shot: String, x: Double, top: Double, width: Double) {
    let scale = width / frameW
    let rect = NSRect(x: x, y: H - top - frameH * scale, width: width, height: frameH * scale)
    let shadow = NSShadow()
    shadow.shadowColor = NSColor(white: 0, alpha: 0.25)
    shadow.shadowBlurRadius = 24
    shadow.shadowOffset = NSSize(width: 0, height: -8)
    NSGraphicsContext.saveGraphicsState()
    shadow.set()
    back.draw(in: rect)
    NSGraphicsContext.restoreGraphicsState()
    let screen = NSRect(x: rect.minX + 59 * scale, y: rect.minY + (frameH - 58 - 2400) * scale,
                        width: 1080 * scale, height: 2400 * scale)
    image("\(shotsDir)/\(shot).png").draw(in: screen)
    mask.draw(in: screen)
}
phone("12_wish", x: 770, top: 40, width: 210)
phone("01_wish_list", x: 560, top: 80, width: 230)

NSGraphicsContext.restoreGraphicsState()
try FileManager.default.createDirectory(at: URL(fileURLWithPath: outPath).deletingLastPathComponent(),
                                        withIntermediateDirectories: true)
try rep.representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: outPath))
print("✓ \(outPath)")
