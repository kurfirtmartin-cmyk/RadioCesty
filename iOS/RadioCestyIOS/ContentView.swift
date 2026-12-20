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

    var body: some View {
        ZStack(alignment: .bottom) {
            Color.appBackground.ignoresSafeArea()
            ScrollView(showsIndicators: false) {
                VStack(spacing: 18) {
                    hero
                    radioCard
                    quickCenter
                    weatherCard
                    transportCard
                    fuelCard
                    toolsCard
                    Color.clear.frame(height: 76)
                }
                .padding(.horizontal, 14)
                .padding(.top, 8)
            }

            bottomBar
        }
        .preferredColorScheme(.dark)
        .onAppear { location.start() }
        .sheet(item: Binding(get: { showWeb.map(WebURL.init) }, set: { showWeb = $0?.url })) { item in
            SafariView(url: item.url)
        }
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
            .frame(height: 330)
            .clipped()
            .overlay(LinearGradient(colors: [.black.opacity(0.12), .black.opacity(0.92)], startPoint: .top, endPoint: .bottom))
            .overlay(LinearGradient(colors: [.cyan.opacity(0.10), .clear], startPoint: .topLeading, endPoint: .center))

            VStack(alignment: .leading, spacing: 7) {
                HStack {
                    VStack(alignment: .leading, spacing: 0) {
                        Text("KJ").font(.system(size: 44, weight: .black, design: .rounded)).italic()
                        Text("NA CESTÁCH").font(.system(size: 15, weight: .heavy)).tracking(2.2)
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
                    .font(.system(size: 32, weight: .black))
                Text(Date.now.formatted(.dateTime.weekday(.wide).day().month(.wide)))
                    .foregroundStyle(.white.opacity(0.82))
                Label(location.locationText.replacingOccurrences(of: "📍 ", with: ""), systemImage: "location.fill")
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(.cyan)
            }
            .padding(20)
        }
        .frame(height: 330)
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
                    Text("KISS").font(.system(size: 22, weight: .black)).italic().foregroundStyle(.red)
                }
                .frame(width: 90, height: 82)
                VStack(alignment: .leading, spacing: 3) {
                    Text(radio.stations[radio.stationIndex].name).font(.system(size: 27, weight: .black))
                    Text(radio.stations[radio.stationIndex].subtitle).foregroundStyle(.secondary)
                }
                Spacer()
            }
            EqualizerView(active: radio.playing).frame(height: 128)
            Button { radio.toggle() } label: {
                Label(radio.playing ? "PAUZA" : "PŘEHRÁT", systemImage: radio.playing ? "pause.fill" : "play.fill")
                    .font(.headline.bold()).frame(maxWidth: .infinity).padding(.vertical, 15)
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
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10), count: 4), spacing: 10) {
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
            HStack {
                action("DPO", "tram.fill", .orange) { open("https://www.dpo.cz/") }
                action("ČD", "train.side.front.car", .blue) { open("https://www.cd.cz/") }
                action("MAPA", "map.fill", .purple) { open("https://mapy.com") }
            }
        }
        .premiumCard()
    }

    var fuelCard: some View {
        VStack(alignment: .leading, spacing: 11) {
            section("TANKOVÁNÍ & SPOTŘEBA", "Evidence tankování", icon: "fuelpump.fill")
            Label(carName, systemImage: "car.fill").font(.headline)
            HStack {
                action("mBENZIN", "fuelpump.fill", .green) { open("https://www.mbenzin.cz/") }
                action("TANKOVÁNÍ", "plus.circle.fill", .cyan) { addFuel() }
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
        HStack {
            tabButton("house.fill", "Domů", 0)
            tabButton("dot.radiowaves.left.and.right", "Rádio", 1)
            tabButton("map.fill", "Mapa", 2)
            tabButton("info.circle.fill", "Info", 3)
        }
        .padding(.horizontal, 18).padding(.top, 10).padding(.bottom, 8)
        .background(.ultraThinMaterial)
        .overlay(Rectangle().fill(.white.opacity(0.06)).frame(height: 1), alignment: .top)
    }

    func tabButton(_ icon: String, _ text: String, _ index: Int) -> some View {
        Button {
            tab = index
            if index == 1 { radio.play() }
            if index == 2 { open("https://mapy.com") }
        } label: {
            VStack(spacing: 4) {
                Image(systemName: icon).font(.title3)
                Text(text).font(.caption.weight(.bold))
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
            Label(text, systemImage: icon)
                .font(.subheadline.bold())
                .frame(maxWidth: .infinity)
                .padding(.vertical, 14)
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
            .frame(maxWidth: .infinity).frame(height: 82)
            .background(Color.white.opacity(0.045))
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(color.opacity(0.18)))
            .clipShape(RoundedRectangle(cornerRadius: 16))
        }
    }

    func open(_ s: String) {
        if s.hasPrefix("tel://") { if let u = URL(string: s) { UIApplication.shared.open(u) }; return }
        guard let u = URL(string: s) else { return }; showWeb = u
    }
    func search(_ q: String) {
        let enc = q.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? q
        open("https://mapy.com/zakladni?q=\(enc)")
    }
    func addFuel() { fuelLogs.append(FuelLog(liters: 10, price: 35.0)) }
}

struct FuelLog { let liters: Double; let price: Double }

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
