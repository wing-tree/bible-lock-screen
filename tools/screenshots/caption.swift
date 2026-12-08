// 스토어 스크린샷 문구(제목·부제)를 투명 PNG 로 그린다. macOS CoreText 라 한자·아랍어(오른쪽에서 왼쪽)도 제대로 잇는다.
//   swift caption.swift <out.png> <폭> <제목> <부제> [정렬 left|center|right] [제목 크기] [부제 크기]
import AppKit

let args = CommandLine.arguments
let out = args[1]
let width = CGFloat(Double(args[2])!)
let title = args[3]
let subtitle = args[4]
let align = args.count > 5 ? args[5] : "center"
let titleSize = CGFloat(args.count > 6 ? Double(args[6])! : 66)
let subtitleSize = CGFloat(args.count > 7 ? Double(args[7])! : 38)

let paragraph = NSMutableParagraphStyle()
paragraph.alignment = align == "left" ? .left : align == "right" ? .right : .center
paragraph.lineBreakMode = .byWordWrapping
paragraph.lineSpacing = 6

let text = NSMutableAttributedString(string: title, attributes: [
    .font: NSFont.systemFont(ofSize: titleSize, weight: .semibold),
    .foregroundColor: NSColor.white,
    .paragraphStyle: paragraph,
])
let sub = NSMutableParagraphStyle()
sub.setParagraphStyle(paragraph)
sub.paragraphSpacingBefore = 22
text.append(NSAttributedString(string: "\n" + subtitle, attributes: [
    .font: NSFont.systemFont(ofSize: subtitleSize, weight: .regular),
    .foregroundColor: NSColor(white: 1, alpha: 0.78),
    .paragraphStyle: sub,
]))

let bounds = text.boundingRect(with: NSSize(width: width, height: 2000), options: [.usesLineFragmentOrigin, .usesFontLeading])
let height = ceil(bounds.height) + 8

let rep = NSBitmapImageRep(bitmapDataPlanes: nil, pixelsWide: Int(width), pixelsHigh: Int(height), bitsPerSample: 8,
                           samplesPerPixel: 4, hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB,
                           bytesPerRow: 0, bitsPerPixel: 0)!
rep.size = NSSize(width: width, height: height)
NSGraphicsContext.saveGraphicsState()
NSGraphicsContext.current = NSGraphicsContext(bitmapImageRep: rep)
text.draw(with: NSRect(x: 0, y: 0, width: width, height: height), options: [.usesLineFragmentOrigin, .usesFontLeading])
NSGraphicsContext.restoreGraphicsState()
try! rep.representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: out))
