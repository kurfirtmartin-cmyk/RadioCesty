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
    @Published var locationText = "Zjišťuji polohu…"
    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyHundredMeters
    }
    func start() {
        if CLLocationManager.authorizationStatus() == .notDetermined { manager.requestWhenInUseAuthorization() }
        manager.requestLocation()
    }
    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        if manager.authorizationStatus == .authorizedWhenInUse || manager.authorizationStatus == .authorizedAlways { manager.requestLocation() }
    }
    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let p = locations.last else { return }
        locationText = String(format: "📍 %.4f, %.4f", p.coordinate.latitude, p.coordinate.longitude)
    }
    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        locationText = "📍 Poloha není dostupná"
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
                    Image(systemName: "gearshape.fill")
                        .font(.title2)
                        .padding(13)
                        .background(.ultraThinMaterial)
                        .clipShape(Circle())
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
        VStack(alignment: .leading, spacing: 12) {
            section("POČASÍ", "Aktuální počasí", icon: "cloud.sun.fill")
            HStack(spacing: 18) {
                Image(systemName: "cloud.sun.fill").font(.system(size: 50)).foregroundStyle(.cyan)
                VStack(alignment: .leading) {
                    Text("Ostrava").font(.title3.bold())
                    Text("GPS • aktuální poloha").font(.caption).foregroundStyle(.secondary)
                }
                Spacer()
                Text("— °C").font(.system(size: 34, weight: .black))
            }
        }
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
