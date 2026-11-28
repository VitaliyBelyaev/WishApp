// Кадры для Google Play: снимок экрана в рамке устройства и подпись сверху.
//
// swift scripts/store_frames.swift <config.json> <папка со снимками> <папка для кадров>
// DEVICE=tablet swift scripts/store_frames.swift …   # вертикальные снимки Pixel Tablet
//
// Рамки берутся из Android Studio (device-art-resources: pixel_7 для телефона,
// pixel_tablet для планшета, её поворачиваем вертикально), папку с ними можно задать
// переменной DEVICE_ART_DIR. Шрифты — Unbounded и Onest из app/src/main/res/font.
// Формат config.json: [{"shot": "01_wish_list", "title": "…", "tone": "peach"}], "subtitle" необязателен:
// в карусели Play на телефоне мелкий текст не читается, поэтому сейчас подписи без него.
// В заголовке слово в *звёздочках* выделяется фирменным цветом.
import AppKit
import CoreText

let args = CommandLine.arguments
guard args.count == 4 else {
    print("usage: swift scripts/store_frames.swift <config.json> <shots dir> <out dir>")
    exit(1)
}
let configPath = args[1], shotsDir = args[2], outDir = args[3]
let env = ProcessInfo.processInfo.environment
let artDir = env["DEVICE_ART_DIR"]
    ?? "/Applications/Android Studio Koala.app/Contents/plugins/android/resources/device-art-resources"
let isTablet = env["DEVICE"] == "tablet"
let fontDir = URL(fileURLWithPath: #filePath).deletingLastPathComponent()
    .appendingPathComponent("../app/src/main/res/font").standardized

// Размер кадра 9:16, в Play до 3840 по стороне.
let canvasW = 1440, canvasH = 2560
// Размеры из layout рамки. Pixel 7: фон 1200×2541, экран 1080×2400 со сдвигом 59, 58.
// Pixel Tablet в layout горизонтальный: фон 2798×1837, экран 2560×1600 со сдвигом 119, 117;
// после поворота по часовой стрелке фон 1837×2798, экран 1600×2560 со сдвигом 120, 119.
let (frameW, frameH, screenX, screenY, screenW, screenH) = isTablet
    ? (1837.0, 2798.0, 120.0, 119.0, 1600.0, 2560.0)
    : (1200.0, 2541.0, 59.0, 58.0, 1080.0, 2400.0)

func color(_ hex: UInt32) -> NSColor {
    NSColor(srgbRed: CGFloat((hex >> 16) & 0xFF) / 255, green: CGFloat((hex >> 8) & 0xFF) / 255,
            blue: CGFloat(hex & 0xFF) / 255, alpha: 1)
}
let ink = color(0x241A15), inkMuted = color(0x66574E), primary = color(0xC2410C)
// Тона карточек нового вида (PaperTone, светлая тема).
let tones: [String: UInt32] = [
    "surface": 0xFFF9F5, "peach": 0xFFE3D3, "butter": 0xFBEBB5, "mint": 0xD4EEDD, "sky": 0xD5E8F5,
    "lilac": 0xE8DFF5, "rose": 0xFADDE3, "lime": 0xE6F0B8, "aqua": 0xCDEDEC, "iris": 0xD8DEFB, "sand": 0xEBDFD0,
]

func font(_ file: String, _ size: CGFloat) -> NSFont {
    let url = fontDir.appendingPathComponent(file)
    guard let descs = CTFontManagerCreateFontDescriptorsFromURL(url as CFURL) as? [CTFontDescriptor],
          let desc = descs.first else { fatalError("Нет шрифта \(url.path)") }
    return CTFontCreateWithFontDescriptor(desc, size, nil) as NSFont
}

func image(_ path: String) -> NSImage {
    guard let img = NSImage(contentsOfFile: path) else { fatalError("Нет файла \(path)") }
    return img
}

func bitmap(_ w: Int, _ h: Int) -> NSBitmapImageRep {
    NSBitmapImageRep(bitmapDataPlanes: nil, pixelsWide: w, pixelsHigh: h, bitsPerSample: 8, samplesPerPixel: 4,
                     hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB, bytesPerRow: 0, bitsPerPixel: 0)!
}

func draw(into rep: NSBitmapImageRep, _ body: () -> Void) {
    NSGraphicsContext.saveGraphicsState()
    NSGraphicsContext.current = NSGraphicsContext(bitmapImageRep: rep)
    NSGraphicsContext.current?.imageInterpolation = .high
    body()
    NSGraphicsContext.restoreGraphicsState()
}

/// Поворот по часовой стрелке: горизонтальная рамка планшета становится вертикальной.
func rotatedClockwise(_ img: NSImage) -> NSImage {
    let src = img.representations.first!
    let w = src.pixelsWide, h = src.pixelsHigh
    let rep = bitmap(h, w)
    draw(into: rep) {
        let t = NSAffineTransform()
        t.translateX(by: 0, yBy: CGFloat(w))
        t.rotate(byDegrees: -90)
        t.concat()
        img.draw(in: NSRect(x: 0, y: 0, width: w, height: h))
    }
    let out = NSImage(size: NSSize(width: h, height: w))
    out.addRepresentation(rep)
    return out
}

let deviceArt = "\(artDir)/\(isTablet ? "pixel_tablet" : "pixel_7")"
let back = isTablet ? rotatedClockwise(image("\(deviceArt)/back.webp")) : image("\(deviceArt)/back.webp")
let mask = isTablet ? rotatedClockwise(image("\(deviceArt)/mask.webp")) : image("\(deviceArt)/mask.webp")

/// Экран с вырезом камеры и скруглёнными углами по маске рамки.
func maskedScreen(_ shotPath: String) -> NSImage {
    let rep = bitmap(Int(screenW), Int(screenH))
    let rect = NSRect(x: 0, y: 0, width: screenW, height: screenH)
    draw(into: rep) {
        image(shotPath).draw(in: rect)
        // Маска непрозрачна только в углах и на камере, поверх экрана.
        mask.draw(in: rect)
    }
    let img = NSImage(size: rect.size)
    img.addRepresentation(rep)
    return img
}

/// Заголовок: *слово* выделяется цветом.
func titleString(_ text: String, _ f: NSFont, _ style: NSParagraphStyle) -> NSAttributedString {
    let result = NSMutableAttributedString()
    for (i, part) in text.components(separatedBy: "*").enumerated() {
        result.append(NSAttributedString(string: part, attributes: [
            .font: f, .foregroundColor: i % 2 == 1 ? primary : ink, .paragraphStyle: style,
        ]))
    }
    return result
}

struct Slide: Decodable { let shot: String; let title: String; let subtitle: String?; let tone: String? }
let slides = try JSONDecoder().decode([Slide].self, from: Data(contentsOf: URL(fileURLWithPath: configPath)))
try FileManager.default.createDirectory(atPath: outDir, withIntermediateDirectories: true)

let titleFont = font("unbounded_600.ttf", 100), subtitleFont = font("onest_500.ttf", 50)
// Под текст отведена одна и та же высота, чтобы телефон на всех кадрах был одного размера.
let sidePadding = 90.0, textArea = 430.0, gap = 36.0, bottomPadding = 50.0, deviceSideMargin = 70.0

for (index, slide) in slides.enumerated() {
    let rep = bitmap(canvasW, canvasH)
    let W = Double(canvasW), H = Double(canvasH)
    draw(into: rep) {
        color(tones[slide.tone ?? "surface"] ?? tones["surface"]!).setFill()
        NSRect(x: 0, y: 0, width: W, height: H).fill()

        let style = NSMutableParagraphStyle()
        style.alignment = .center
        style.lineHeightMultiple = 1.08
        let textW = W - sidePadding * 2
        let title = titleString(slide.title, titleFont, style)
        let titleH = ceil(title.boundingRect(with: NSSize(width: textW, height: 1000),
                                             options: [.usesLineFragmentOrigin]).height)
        let sub = slide.subtitle.map {
            NSAttributedString(string: $0, attributes: [
                .font: subtitleFont, .foregroundColor: inkMuted, .paragraphStyle: style,
            ])
        }
        let subH = sub.map { ceil($0.boundingRect(with: NSSize(width: textW, height: 1000),
                                                  options: [.usesLineFragmentOrigin]).height) } ?? 0
        let blockH = titleH + (sub == nil ? 0 : gap + subH)
        if blockH > textArea - 60 { print("⚠ \(slide.shot): подпись не помещается") }
        // AppKit: начало координат внизу. Текст по центру своей полосы.
        var y = H - (textArea - blockH) / 2 - 10
        y -= titleH
        title.draw(with: NSRect(x: sidePadding, y: y, width: textW, height: titleH), options: [.usesLineFragmentOrigin])
        if let sub {
            y -= gap + subH
            sub.draw(with: NSRect(x: sidePadding, y: y, width: textW, height: subH), options: [.usesLineFragmentOrigin])
        }

        // Устройство занимает всё место под текстом; широкий планшет ограничен шириной кадра.
        let scale = min((H - textArea - bottomPadding) / frameH, (W - deviceSideMargin * 2) / frameW)
        let deviceW = frameW * scale, deviceH = frameH * scale
        let deviceY = bottomPadding + (H - textArea - bottomPadding - deviceH) / 2
        let deviceRect = NSRect(x: (W - deviceW) / 2, y: deviceY, width: deviceW, height: deviceH)
        let shadow = NSShadow()
        shadow.shadowColor = NSColor(white: 0, alpha: 0.22)
        shadow.shadowBlurRadius = 60
        shadow.shadowOffset = NSSize(width: 0, height: -24)
        NSGraphicsContext.saveGraphicsState()
        shadow.set()
        back.draw(in: deviceRect)
        NSGraphicsContext.restoreGraphicsState()
        let screenRect = NSRect(x: deviceRect.minX + screenX * scale,
                                y: deviceRect.minY + (frameH - screenY - screenH) * scale,
                                width: screenW * scale, height: screenH * scale)
        maskedScreen("\(shotsDir)/\(slide.shot).png").draw(in: screenRect)
    }
    let name = String(format: "%02d_", index + 1) + String(slide.shot.drop { $0.isNumber || $0 == "_" }) + ".png"
    try rep.representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: "\(outDir)/\(name)"))
    print("✓ \(name)")
}
