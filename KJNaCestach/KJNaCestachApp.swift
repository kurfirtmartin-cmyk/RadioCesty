import SwiftUI

@main
struct KJNaCestachApp: App {
    @StateObject private var location = LocationManager()
    @StateObject private var weather = WeatherService()
    @StateObject private var fuel = FuelStore()

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(location)
                .environmentObject(weather)
                .environmentObject(fuel)
        }
    }
}