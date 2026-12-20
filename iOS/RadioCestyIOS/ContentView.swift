import SwiftUI
import UIKit
import SafariServices
import AVFoundation
import CoreLocation
import Combine

struct RadioStation: Identifiable {
    let id = UUID()
    let name: String
    let subtitle: String
    let url: String
}

final class LocationManager: NSObject, ObservableObject, CLLocationManagerDelegate {
    private let manager = CLLocationManager()
    private let geocoder = CLGeocoder()
    @Published var locationText = "Zjišťuji polohu…"
    @Published var coordinatesText = ""
    @Published var authorized = false
    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyHundredMeters
        manager.distanceFilter = 100
    }
    func start() {
        let status = manager.authorizationStatus
        if status == .notDetermined {
            manager.requestWhenInUseAuthorization()
            return
        }
        authorized = (status == .authorizedWhenInUse || status == .authorizedAlways)
        guard authorized else {
            locationText = "Poloha není povolena"
            return
        }
        locationText = "Zjišťuji polohu…"
        manager.requestLocation()
    }
    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        let status = manager.authorizationStatus
        authorized = (status == .authorizedWhenInUse || status == .authorizedAlways)
        if authorized { manager.requestLocation() }
        else if status == .denied || status == .restricted { locationText = "Poloha není povolena" }
    }
    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let p = locations.last else { return }
        coordinatesText = String(format: "%.4f, %.4f", p.coordinate.latitude, p.coordinate.longitude)
        geocoder.reverseGeocodeLocation(p) { [weak self] placemarks, _ in
            DispatchQueue.main.async {
                guard let self else { return }
                if let pm = placemarks?.first {
                    let city = pm.locality ?? pm.subAdministrativeArea ?? pm.administrativeArea ?? "Neznámé místo"
                    let country = pm.country ?? ""
                    self.locationText = "📍 " + city + (country.isEmpty ? "" : ", " + country)
                } else {
                    self.locationText = "📍 GPS • " + self.coordinatesText
                }
            }
        }
    }
    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        if (error as NSError).code == CLError.locationUnknown.rawValue {
            locationText = "Získávám GPS…"
        } else {
            locationText = "Poloha není dostupná"
        }
    }
}

final class RadioPlayer: ObservableObject {
    @Published var playing = false
    @Published var stationIndex = 0
    private var player: AVPlayer?
    let stations = [
        RadioStation(name:"KISS", subtitle:"Nejlepší hity", url:"https://icecast1.play.cz/kissdelta128.mp3"),
        RadioStation(name:"BLANÍK", subtitle:"Česká muzika", url:"https://playerservices.streamtheworld.com/api/livestream-redirect/RADIO_BLANIK_128.mp3"),
        RadioStation(name:"HEY rádio", subtitle:"The Power Of Rock!", url:"http://icecast3.play.cz/hey-radio128.mp3"),
        RadioStation(name:"FRESH", subtitle:"POP • DANCE • ELECTRO", url:"https://icecast.beatzone.cz/radio/8000/128.mp3"),
        RadioStation(name:"EVROPA 2", subtitle:"Hudba • Zábava • Hity", url:"https://ice.actve.net/fm-evropa2-128")
    ]
    func toggle() {
        if playing { stop() } else { play() }
    }
    func play() {
        guard let url = URL(string: stations[stationIndex].url) else { return }
        player = AVPlayer(url: url)
        player?.play()
        playing = true
    }
    func stop() {
        player?.pause()
        player?.replaceCurrentItem(with: nil)
        player = nil
        playing = false
    }
    func select(_ i: Int) { stationIndex = i; if playing { stop(); play() } }
}

struct ContentView: View {
    @StateObject private var radio = RadioPlayer()
    @StateObject private var location = LocationManager()
    @State private var tab = 0
    @State private var showWeb: URL?
    @State private var fuelLogs: [FuelLog] = []
    @State private var carName = "Moje auto"
    @State private var showFuelForm = false
    @State private var showWeather = false
    @State private var showMore = false
    @State private var showKJ = false
    @State private var showSettings = false

    var body: some View {
        GeometryReader { geo in
            ScrollView(showsIndicators: false) {
                VStack(spacing: 14) {
                    hero
                    radioCard
                    quickCenter
                    weatherCard
                    transportCard
                    fuelCard
                    toolsCard
                }
                .frame(maxWidth: 720)
                .padding(.horizontal, max(12, min(20, geo.size.width * 0.045)))
                .padding(.top, 8)
                .padding(.bottom, 18)
            }
            .safeAreaInset(edge: .bottom, spacing: 0) { bottomBar }
        }
        .background(Color.appBackground.ignoresSafeArea())
        .preferredColorScheme(.dark)
        .onAppear { location.start(); loadFuelLogs() }
        .sheet(item: Binding(get: { showWeb.map(WebURL.init) }, set: { showWeb = $0?.url })) { item in
            SafariView(url: item.url)
        }
        .sheet(isPresented: $showFuelForm) {
            FuelEntryView(carName: carName) { liters, price, odometer in
                fuelLogs.append(FuelLog(liters: liters, price: price, odometer: odometer))
                saveFuelLogs()
            }
        }
        .sheet(isPresented: $showWeather) { WeatherDetailView() }
        .sheet(isPresented: $showMore) {
            MoreMenuView(open: open, search: search, appleMaps: openAppleMaps, showKJ: {
                showMore = false
                showKJ = true
            })
            .presentationDetents([.medium, .large])
        }
        .sheet(isPresented: $showKJ) { AboutKJView() }
        .sheet(isPresented: $showSettings) { SettingsView(location: location, fuelLogs: $fuelLogs) }
    }

    var hero: some View {
        ZStack(alignment: .bottomLeading) {
            AsyncImage(url: URL(string: "https://images.unsplash.com/photo-1500534623283-312aade485b7?auto=format&fit=crop&w=1400&q=85")) { phase in
                switch phase {
                case .success(let image):
                    image.resizable().scaledToFill()
                default:
                    LinearGradient(colors: [.black, .blue.opacity(0.35)], startPoint: .top, endPoint: .bottom)
                }
            }
            .aspectRatio(1.55, contentMode: .fit)
            .clipped()
            .overlay(LinearGradient(colors: [.black.opacity(0.12), .black.opacity(0.92)], startPoint: .top, endPoint: .bottom))
            .overlay(LinearGradient(colors: [.cyan.opacity(0.10), .clear], startPoint: .topLeading, endPoint: .center))

            VStack(alignment: .leading, spacing: 7) {
                HStack {
                    VStack(alignment: .leading, spacing: 0) {
                        Text("KJ").font(.system(size: 38, weight: .black, design: .rounded)).italic()
                        Text("NA CESTÁCH").font(.system(size: 12, weight: .heavy)).tracking(2.2)
                    }
                    Spacer()
                    Button { showSettings = true } label: {
                        Image(systemName: "gearshape.fill")
                            .font(.title2)
                            .padding(13)
                            .background(.ultraThinMaterial)
                            .clipShape(Circle())
                    }
                    .buttonStyle(.plain)
                }
                Spacer()
                Text("NA CESTÁCH")
                    .font(.system(size: 26, weight: .black))
                Text(Date.now.formatted(.dateTime.weekday(.wide).day().month(.wide)))
                    .foregroundStyle(.white.opacity(0.82))
                Label(location.locationText.replacingOccurrences(of: "📍 ", with: ""), systemImage: "location.fill")
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(.cyan)
            }
            .padding(16)
        }
        .aspectRatio(1.55, contentMode: .fit)
        .clipShape(RoundedRectangle(cornerRadius: 28))
        .overlay(RoundedRectangle(cornerRadius: 28).stroke(.white.opacity(0.10)))
    }

    var radioCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Label("RÁDIO", systemImage: "dot.radiowaves.left.and.right")
                    .font(.headline.weight(.heavy))
                    .foregroundStyle(.cyan)
                Text("• ŽIVĚ").font(.headline.weight(.heavy))
                Spacer()
                Circle().fill(radio.playing ? Color.green : Color.gray).frame(width: 8, height: 8)
                Text(radio.playing ? "HRAJE" : "PŘIPRAVENO").font(.caption.bold()).foregroundStyle(.secondary)
            }
            HStack(spacing: 14) {
                ZStack {
                    RoundedRectangle(cornerRadius: 16).fill(.black)
                    Text("KISS").font(.system(size: 18, weight: .black)).italic().foregroundStyle(.red)
                }
                .frame(width: 68, height: 62)
                VStack(alignment: .leading, spacing: 3) {
                    Text(radio.stations[radio.stationIndex].name).font(.system(size: 22, weight: .black)).lineLimit(1).minimumScaleFactor(0.75)
                    Text(radio.stations[radio.stationIndex].subtitle).foregroundStyle(.secondary)
                }
                Spacer()
            }
            EqualizerView(active: radio.playing).frame(height: 105)
            Button { radio.toggle() } label: {
                Label(radio.playing ? "PAUZA" : "PŘEHRÁT", systemImage: radio.playing ? "pause.fill" : "play.fill")
                    .font(.headline.bold()).frame(maxWidth: .infinity).padding(.vertical, 12)
            }
            .buttonStyle(NeonButtonStyle())
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(Array(radio.stations.enumerated()), id: \.offset) { i, s in
                        Button(s.name) { radio.select(i) }
                            .font(.caption.bold())
                            .padding(.horizontal, 13).padding(.vertical, 9)
                            .background(i == radio.stationIndex ? Color.cyan.opacity(0.22) : Color.white.opacity(0.06))
                            .overlay(Capsule().stroke(i == radio.stationIndex ? Color.cyan.opacity(0.7) : .white.opacity(0.08)))
                            .clipShape(Capsule())
                    }
                }
            }
        }
        .premiumCard()
        .overlay(RoundedRectangle(cornerRadius: 24).stroke(LinearGradient(colors: [.cyan, .purple, .pink], startPoint: .leading, endPoint: .trailing), lineWidth: 1.2).opacity(0.75))
    }

    var quickCenter: some View {
        VStack(alignment: .leading, spacing: 12) {
            section("RYCHLÉ CENTRUM", "Nejdůležitější věci pro řidiče", icon: "square.grid.2x2.fill")
            LazyVGrid(columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)], spacing: 10) {
                quick("parkingsign.fill", "PARKOVÁNÍ", .blue) { search("parkoviště") }
                quick("mappin.and.ellipse", "KOLEM MĚ", .cyan) { search("co je kolem mě") }
                quick("fuelpump.fill", "PALIVO", .teal) { open("https://www.mbenzin.cz/") }
                quick("video.fill", "KAMERY", .purple) { open("https://kamery.ovanet.cz/") }
                quick("mountain.2.fill", "VÝLETY", .orange) { search("výlety") }
                quick("lifepreserver.fill", "POMOC", .pink) { open("tel://112") }
                quick("wrench.and.screwdriver.fill", "AUTOSERVIS", .blue) { search("autoservis") }
                quick("cup.and.saucer.fill", "ODPOČÍVADLA", .green) { search("odpočívadlo") }
            }
        }
    }

    var weatherCard: some View {
        Button { showWeather = true } label: {
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    section("POČASÍ", "Vyber lokalitu nebo použij GPS", icon: "cloud.sun.fill")
                    Spacer()
                    Image(systemName: "chevron.right").foregroundStyle(.secondary)
                }
                HStack(spacing: 18) {
                    Image(systemName: "cloud.sun.fill").font(.system(size: 50)).foregroundStyle(.cyan)
                    VStack(alignment: .leading) {
                        Text("Ostrava").font(.title3.bold())
                        Text(location.locationText.replacingOccurrences(of: "📍 ", with: "GPS • "))
                            .font(.caption).foregroundStyle(.secondary)
                    }
                    Spacer()
                    Text("Otevřít").font(.caption.bold()).foregroundStyle(.cyan)
                }
            }
        }
        .buttonStyle(.plain)
        .premiumCard()
    }

    var transportCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            section("DOPRAVA", "MHD, vlak a mapa", icon: "tram.fill")
            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                action("DPO", "tram.fill", .orange) { open("https://www.dpo.cz/") }
                action("ČD", "train.side.front.car", .blue) { open("https://www.cd.cz/") }
                action("APPLE MAPY", "map.fill", .purple) { openAppleMaps(query: "Ostrava") }
            }
        }
        .premiumCard()
    }

    var fuelCard: some View {
        VStack(alignment: .leading, spacing: 11) {
            section("TANKOVÁNÍ & SPOTŘEBA", "Evidence tankování", icon: "fuelpump.fill")
            Label(carName, systemImage: "car.fill").font(.headline)
            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                action("mBENZIN", "fuelpump.fill", .green) { open("https://www.mbenzin.cz/") }
                action("TANKOVÁNÍ", "plus.circle.fill", .cyan) { showFuelForm = true }
            }
            if let last = fuelLogs.last {
                Text("Poslední: \(last.liters, specifier: "%.1f") l • \(last.price, specifier: "%.2f") Kč/l")
                    .font(.caption).foregroundStyle(.secondary)
            }
        }
        .premiumCard()
    }

    var toolsCard: some View {
        VStack(alignment: .leading, spacing: 11) {
            section("DALŠÍ NÁSTROJE", "Praktické věci na cestu", icon: "square.grid.3x3.fill")
            HStack {
                action("KALENDÁŘ", "calendar", .orange) { open("calshow://") }
                action("ZNÁMKA", "ticket.fill", .blue) { open("https://edalnice.cz/") }
            }
            HStack {
                action("NEMOCNICE", "cross.case.fill", .pink) { search("nemocnice") }
                action("UBYTOVÁNÍ", "bed.double.fill", .orange) { search("hotel") }
            }
        }
        .premiumCard()
    }

    var bottomBar: some View {
        HStack(spacing: 4) {
            tabButton("house.fill", "Domů", 0)
            tabButton("dot.radiowaves.left.and.right", "Rádio", 1)
            tabButton("cloud.sun.fill", "Počasí", 2)
            tabButton("map.fill", "Mapa", 3)
            tabButton("ellipsis.circle.fill", "Více", 4)
        }
        .padding(.horizontal, 12).padding(.top, 8).padding(.bottom, 6)
        .background(.ultraThinMaterial)
        .overlay(Rectangle().fill(.white.opacity(0.08)).frame(height: 1), alignment: .top)
    }

    func tabButton(_ icon: String, _ text: String, _ index: Int) -> some View {
        Button {
            tab = index
            if index == 1 { radio.play() }
            if index == 2 { showWeather = true }
            if index == 3 { openAppleMaps(query: "Ostrava") }
            if index == 4 { showMore = true }
        } label: {
            VStack(spacing: 3) {
                Image(systemName: icon).font(.system(size: 18, weight: .semibold))
                Text(text).font(.system(size: 10, weight: .bold)).lineLimit(1)
            }
            .foregroundStyle(tab == index ? Color.cyan : .secondary)
            .frame(maxWidth: .infinity)
        }
    }

    func section(_ a: String, _ b: String, icon: String) -> some View {
        HStack(alignment: .center, spacing: 10) {
            Image(systemName: icon).font(.title3).foregroundStyle(.cyan)
            VStack(alignment: .leading, spacing: 2) {
                Text(a).font(.title3.bold())
                Text(b).font(.subheadline).foregroundStyle(.secondary)
            }
        }
    }

    func action(_ text: String, _ icon: String, _ color: Color, _ fn: @escaping () -> Void) -> some View {
        Button(action: fn) {
            VStack(spacing: 6) {
                Image(systemName: icon)
                    .font(.system(size: 20, weight: .semibold))
                    .foregroundStyle(color)
                Text(text)
                    .font(.system(size: 11, weight: .bold))
                    .lineLimit(2)
                    .minimumScaleFactor(0.78)
                    .multilineTextAlignment(.center)
                    .foregroundStyle(.white)
            }
            .frame(maxWidth: .infinity, minHeight: 64)
            .padding(.horizontal, 5)
        }
        .buttonStyle(GlassButtonStyle(color: color))
    }

    func quick(_ icon: String, _ text: String, _ color: Color, _ fn: @escaping () -> Void) -> some View {
        Button(action: fn) {
            VStack(spacing: 8) {
                Image(systemName: icon).font(.title2.weight(.bold))
                Text(text).font(.system(size: 10, weight: .heavy))
            }
            .foregroundStyle(color)
            .frame(maxWidth: .infinity).frame(minHeight: 72, maxHeight: 78)
            .background(Color.white.opacity(0.045))
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(color.opacity(0.18)))
            .clipShape(RoundedRectangle(cornerRadius: 16))
        }
    }

    func open(_ s: String) {
        if s.hasPrefix("tel://") { if let u = URL(string: s) { UIApplication.shared.open(u) }; return }
        guard let u = URL(string: s) else { return }; showWeb = u
    }
    func openAppleMaps(query: String) {
        let enc = query.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? query
        if let maps = URL(string: "maps://?q=\(enc)") { UIApplication.shared.open(maps) }
    }
    func search(_ q: String) { openAppleMaps(query: q) }
    func loadFuelLogs() {
        if let data = UserDefaults.standard.data(forKey: "fuelLogs"), let logs = try? JSONDecoder().decode([FuelLog].self, from: data) { fuelLogs = logs }
    }
    func saveFuelLogs() {
        if let data = try? JSONEncoder().encode(fuelLogs) { UserDefaults.standard.set(data, forKey: "fuelLogs") }
    }
}

final class WeatherService: ObservableObject {
    @Published var temperature: Double?
    @Published var humidity: Double?
    @Published var wind: Double?
    @Published var description = "Načítám počasí…"
    @Published var symbol = "cloud.sun.fill"
    @Published var loading = false

    func load(city: WeatherCity) {
        let urlString = "https://api.open-meteo.com/v1/forecast?latitude=\(city.lat)&longitude=\(city.lon)&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m&timezone=auto"
        guard let url = URL(string: urlString) else { return }
        loading = true
        URLSession.shared.dataTask(with: url) { data, _, _ in
            guard let data else { DispatchQueue.main.async { self.loading = false }; return }
            do {
                let r = try JSONDecoder().decode(OpenMeteoResponse.self, from: data)
                DispatchQueue.main.async {
                    self.temperature = r.current.temperature_2m
                    self.humidity = r.current.relative_humidity_2m
                    self.wind = r.current.wind_speed_10m
                    self.description = Self.desc(r.current.weather_code)
                    self.symbol = Self.symbolFor(r.current.weather_code)
                    self.loading = false
                }
            } catch { DispatchQueue.main.async { self.loading = false } }
        }.resume()
    }
    static func desc(_ code: Int) -> String {
        switch code {
        case 0: return "Jasno"
        case 1...3: return "Polojasno až zataženo"
        case 45,48: return "Mlha"
        case 51...57: return "Mrholení"
        case 61...67,80...82: return "Déšť"
        case 71...77,85,86: return "Sníh"
        case 95,96,99: return "Bouřka"
        default: return "Proměnlivé počasí"
        }
    }
    static func symbolFor(_ code: Int) -> String {
        switch code {
        case 0: return "sun.max.fill"
        case 1...3: return "cloud.sun.fill"
        case 45,48: return "cloud.fog.fill"
        case 51...67,80...82: return "cloud.rain.fill"
        case 71...77,85,86: return "cloud.snow.fill"
        case 95,96,99: return "cloud.bolt.rain.fill"
        default: return "cloud.fill"
        }
    }
}
struct OpenMeteoResponse: Decodable { let current: CurrentWeather }
struct CurrentWeather: Decodable {
    let temperature_2m: Double
    let relative_humidity_2m: Double
    let weather_code: Int
    let wind_speed_10m: Double
}
struct WeatherCity: Identifiable {
    let id: String
    let name: String
    let lat: Double
    let lon: Double
}
let weatherCities = [
    WeatherCity(id:"ostrava", name:"Ostrava", lat:49.8209, lon:18.2625),
    WeatherCity(id:"vsetin", name:"Vsetín", lat:49.3387, lon:17.9962),
    WeatherCity(id:"zlin", name:"Zlín", lat:49.2265, lon:17.6697),
    WeatherCity(id:"frydek", name:"Frýdek-Místek", lat:49.6819, lon:18.3673),
    WeatherCity(id:"novyjicin", name:"Nový Jičín", lat:49.5944, lon:18.0103),
    WeatherCity(id:"opava", name:"Opava", lat:49.9407, lon:17.9026),
    WeatherCity(id:"terlicko", name:"Těrlicko", lat:49.7505, lon:18.4821)
]

struct WeatherDetailView: View {
    @Environment(\.dismiss) private var dismiss
    @StateObject private var weather = WeatherService()
    @State private var selected = "ostrava"
    var city: WeatherCity { weatherCities.first(where: { $0.id == selected })! }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 18) {
                    Picker("Lokalita", selection: $selected) {
                        ForEach(weatherCities) { c in Text(c.name).tag(c.id) }
                    }
                    .pickerStyle(.menu)
                    .onChange(of: selected) { _, _ in weather.load(city: city) }

                    VStack(spacing: 10) {
                        Image(systemName: weather.symbol).font(.system(size: 72)).foregroundStyle(.cyan)
                        Text(city.name).font(.system(size: 28, weight: .black))
                        if let t = weather.temperature {
                            Text(String(format: "%.1f °C", t)).font(.system(size: 46, weight: .black))
                            Text(weather.description).font(.headline)
                            HStack(spacing: 18) {
                                Text(String(format: "%.0f %%", weather.humidity ?? 0))
                                Text(String(format: "%.0f km/h", weather.wind ?? 0))
                            }.foregroundStyle(.secondary)
                        } else if weather.loading {
                            ProgressView("Načítám…")
                        } else {
                            Text("Počasí se nepodařilo načíst.").foregroundStyle(.secondary)
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .padding(24)
                    .premiumCard()
                    Button("OBNOVIT POČASÍ") { weather.load(city: city) }
                        .buttonStyle(NeonButtonStyle())
                }
                .padding()
            }
            .navigationTitle("Počasí")
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Hotovo") { dismiss() } } }
        }
        .presentationDetents([.medium, .large])
        .onAppear { weather.load(city: city) }
    }
}

struct SettingsView: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var location: LocationManager
    @Binding var fuelLogs: [FuelLog]
    var body: some View {
        NavigationStack {
            Form {
                Section("POLOHA") {
                    HStack {
                        Label("Stav polohy", systemImage: "location.fill")
                        Spacer()
                        Text(location.locationText.replacingOccurrences(of: "📍 ", with: ""))
                            .foregroundStyle(.secondary)
                            .multilineTextAlignment(.trailing)
                    }
                    Button("OBNOVIT POLOHU") { location.start() }
                    Button("OTEVŘÍT NASTAVENÍ IPHONE") {
                        if let u = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(u) }
                    }
                }
                Section("DATA") {
                    Button("SMAZAT HISTORII TANKOVÁNÍ", role: .destructive) {
                        fuelLogs.removeAll()
                        UserDefaults.standard.removeObject(forKey: "fuelLogs")
                    }
                }
                Section("KJ NA CESTÁCH") {
                    Text("Rádio • počasí • mapy • doprava • tankování • nástroje pro řidiče")
                }
            }
            .navigationTitle("Nastavení")
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Hotovo") { dismiss() } } }
        }
        .presentationDetents([.medium, .large])
    }
}

struct FuelLog: Codable, Identifiable { let id: UUID; let liters: Double; let price: Double; let odometer: Double; let date: Date
    init(liters: Double, price: Double, odometer: Double) { id=UUID(); self.liters=liters; self.price=price; self.odometer=odometer; date=Date() } }

struct EqualizerView: View {
    let active: Bool
    var body: some View {
        TimelineView(.animation(minimumInterval: 0.06)) { _ in
            GeometryReader { geo in
                HStack(alignment: .bottom, spacing: 2) {
                    ForEach(0..<48, id: \.self) { i in
                        let wave = active ? (0.18 + 0.76 * abs(sin(Double(i) * 0.43 + Date.timeIntervalSinceReferenceDate * 4.0))) : 0.07
                        RoundedRectangle(cornerRadius: 2)
                            .fill(LinearGradient(colors: [.cyan, .blue, .purple, .pink], startPoint: .bottom, endPoint: .top))
                            .frame(height: max(8, geo.size.height * wave))
                    }
                }
            }
        }
    }
}

struct WebURL: Identifiable { let id = UUID(); let url: URL }
struct SafariView: UIViewControllerRepresentable {
    let url: URL
    func makeUIViewController(context: Context) -> SFSafariViewController { SFSafariViewController(url: url) }
    func updateUIViewController(_ vc: SFSafariViewController, context: Context) {}
}
