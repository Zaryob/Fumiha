import SwiftUI

@main
struct FumihaApp: App {
    var body: some Scene {
        WindowGroup {
            LibraryView()
                .tint(.ink)
                .preferredColorScheme(.light)
        }
    }
}

extension Color {
    static let paper = Color(red: 0.97, green: 0.96, blue: 0.93)
    static let ink = Color(white: 0.13)
}
