import SwiftUI
import SafariServices
import UIKit

extension View {
    func cardStyle() -> some View {
        self.padding(16)
            .background(
                LinearGradient(colors: [
                    Color(red:0.075,green:0.10,blue:0.14),
                    Color(red:0.11,green:0.13,blue:0.18)
                ], startPoint:.topLeading, endPoint:.bottomTrailing)
            )
            .overlay(RoundedRectangle(cornerRadius:20).stroke(Color.white.opacity(0.08)))
            .clipShape(RoundedRectangle(cornerRadius:20))
    }
}
