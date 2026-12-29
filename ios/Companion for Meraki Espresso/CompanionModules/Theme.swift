import SwiftUI
import Foundation

let copper = Color(red: 176/255, green: 89/255, blue: 26/255)
let sage = Color(red: 144/255, green: 183/255, blue: 162/255)

struct Palette {
    let dark: Bool
    var background: Color { dark ? Color(red: 20/255, green: 25/255, blue: 22/255) : Color(red: 246/255, green: 248/255, blue: 246/255) }
    var card: Color { dark ? Color(red: 32/255, green: 40/255, blue: 35/255) : .white }
    var text: Color { dark ? Color(red: 237/255, green: 242/255, blue: 238/255) : Color(red: 22/255, green: 32/255, blue: 27/255) }
    var secondary: Color { dark ? Color(red: 180/255, green: 195/255, blue: 185/255) : Color(red: 86/255, green: 99/255, blue: 91/255) }
    var accent: Color { dark ? Color(red: 147/255, green: 198/255, blue: 166/255) : Color(red: 42/255, green: 112/255, blue: 73/255) }
    var weight: Color { dark ? Color(red: 212/255, green: 154/255, blue: 99/255) : copper }
    var line: Color { dark ? .white.opacity(0.13) : Color(red: 226/255, green: 232/255, blue: 227/255) }
    var soft: Color { dark ? accent.opacity(0.16) : Color(red: 233/255, green: 242/255, blue: 236/255) }
}

