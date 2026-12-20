import Foundation
import Combine

struct WeatherData {
    let temperature: Double
    let feelsLike: Double
    let wind: Double
    let humidity: Double
    let code: Int
}

@MainActor
final class WeatherService: ObservableObject {
    @Published var current: WeatherData?
    @Published var isLoading = false
    @Published var error: String?

    func load(latitude: Double, longitude: Double) async {
        isLoading = true; error = nil
        defer { isLoading = false }
        let s = "https://api.open-meteo.com/v1/forecast?latitude=\(latitude)&longitude=\(longitude)&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m&timezone=auto"
        guard let url = URL(string: s) else { error = "Neplatná adresa počasí."; return }
        do {
            let (data, response) = try await URLSession.shared.data(from: url)
            guard let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode) else { throw URLError(.badServerResponse) }
            let r = try JSONDecoder().decode(Response.self, from: data)
            current = WeatherData(temperature: r.current.temperature_2m, feelsLike: r.current.apparent_temperature,
                                  wind: r.current.wind_speed_10m, humidity: r.current.relative_humidity_2m,
                                  code: r.current.weather_code)
        } catch { self.error = "Počasí se nepodařilo načíst." }
    }

    static func symbol(_ c: Int) -> String {
        switch c {
        case 0: return "sun.max.fill"
        case 1...3: return "cloud.sun.fill"
        case 45,48: return "cloud.fog.fill"
        case 51...67: return "cloud.drizzle.fill"
        case 71...77: return "snowflake"
        case 80...82: return "cloud.rain.fill"
        case 85...86: return "cloud.snow.fill"
        case 95...99: return "cloud.bolt.rain.fill"
        default: return "cloud.fill"
        }
    }

    static func text(_ c: Int) -> String {
        switch c {
        case 0: return "Jasno"
        case 1...3: return "Polojasno až oblačno"
        case 45,48: return "Mlha"
        case 51...67: return "Déšť"
        case 71...77: return "Sníh"
        case 80...82: return "Přeháňky"
        case 85...86: return "Sněhové přeháňky"
        case 95...99: return "Bouřka"
        default: return "Neznámé"
        }
    }

    private struct Response: Decodable {
        let current: Current
        struct Current: Decodable {
            let temperature_2m: Double
            let relative_humidity_2m: Double
            let apparent_temperature: Double
            let weather_code: Int
            let wind_speed_10m: Double
        }
    }
}