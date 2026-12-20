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
    private var token = UUID()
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
        let myToken = UUID(); token = myToken
        let p = AVPlayer(url: url); player = p
        p.play(); playing = true
    }
    func stop() {
        token = UUID()
        player?.pause(); player?.replaceCurrentItem(with: nil); player = nil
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
    
    let colors: [Color] = [.teal, .purple, .blue, .orange, .pink]
    
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    dashboard
                    radioCard
                    quickCenter
                    weatherCard
                    transportCard
                    fuelCard
                    toolsCard
                }
                .padding(.horizontal, 14)
                .padding(.bottom, 30)
            }
            .background(Color(red: 0.025, green: 0.04, blue: 0.06))
            .navigationTitle(title)
            .toolbarColorScheme(.dark, for: .navigationBar)
        }
        .onAppear { location.start() }
        .sheet(item: Binding(get: { showWeb.map(WebURL.init) }, set: { showWeb = $0?.url })) { item in
            SafariView(url: item.url)
        }
    }
    
    var title: String { ["DOMŮ","RÁDIO","POČASÍ","DOPRAVA","VÍCE"][min(tab,4)] }
    
    var dashboard: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("KJ / NA CESTÁCH").font(.caption.bold()).tracking(1.5).foregroundStyle(.teal)
            Text("NA CESTÁCH").font(.system(size: 32, weight: .heavy))
            Text(Date.now.formatted(.dateTime.weekday(.wide).day().month(.wide))).foregroundStyle(.secondary)
            Text(location.locationText).font(.subheadline.weight(.semibold))
            HStack {
                Text("—°").font(.system(size: 52, weight: .heavy))
                Spacer()
                Text("Počasí se načítá…").foregroundStyle(.secondary)
            }
            HStack {
                action("🧭 NAVIGOVAT", .teal) { open("https://mapy.com") }
                action("🗺 MAPA", .purple) { open("https://mapy.com") }
            }
        }
        .cardStyle()
    }
    
    var radioCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack { Text("RÁDIO • ŽIVĚ").font(.caption.bold()).foregroundStyle(.purple); Spacer(); Text(radio.playing ? "● HRAJE" : "○ PŘIPRAVENO").foregroundStyle(radio.playing ? .teal : .secondary).font(.caption.bold()) }
            Text(radio.stations[radio.stationIndex].name).font(.system(size: 30, weight: .heavy))
            Text(radio.stations[radio.stationIndex].subtitle).foregroundStyle(.secondary)
            EqualizerView(active: radio.playing).frame(height: 150)
            action(radio.playing ? "⏸ PAUZA" : "▶ PŘEHRÁT", .purple) { radio.toggle() }
            ScrollView(.horizontal, showsIndicators: false) {
                HStack {
                    ForEach(Array(radio.stations.enumerated()), id: \.offset) { i, s in
                        Button(s.name) { radio.select(i) }
                            .font(.caption.bold()).padding(.horizontal, 12).padding(.vertical, 9)
                            .background(i == radio.stationIndex ? Color.purple.opacity(0.35) : Color.white.opacity(0.06))
                            .clipShape(Capsule())
                    }
                }
            }
        }.cardStyle()
    }
    
    var quickCenter: some View {
        VStack(alignment: .leading, spacing: 10) {
            section("RYCHLÉ CENTRUM","Nejdůležitější věci pro řidiče")
            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 9) {
                quick("🅿 PARKOVÁNÍ",.blue) { search("parkoviště") }
                quick("📍 KOLEM MĚ",.teal) { search("co je kolem mě") }
                quick("⛽ PALIVO",.green) { open("https://www.mbenzin.cz/") }
                quick("📹 KAMERY",.purple) { open("https://kamery.ovanet.cz/") }
                quick("🏔 VÝLETY",.orange) { search("výlety") }
                quick("🚨 POMOC",.pink) { open("tel://112") }
                quick("🔧 AUTOSERVIS",.blue) { search("autoservis") }
                quick("☕ ODPOČÍVADLA",.green) { search("odpočívadlo") }
            }
        }.cardStyle()
    }
    
    var weatherCard: some View {
        VStack(alignment: .leading) {
            section("POČASÍ","Aktuální počasí a vývoj")
            ZStack {
                LinearGradient(colors:[.blue.opacity(0.45),.indigo.opacity(0.3)], startPoint:.topLeading, endPoint:.bottomTrailing)
                VStack { Text("🌤️").font(.system(size: 48)); Text("Ostrava • GPS").font(.headline) }
            }.frame(height:150).clipShape(RoundedRectangle(cornerRadius:18))
        }.cardStyle()
    }
    
    var transportCard: some View {
        VStack(alignment: .leading) {
            section("DOPRAVA","DPO, ČD a mapa")
            HStack {
                action("🚋 DPO",.orange){ open("https://www.dpo.cz/") }
                action("🚆 ČD",.blue){ open("https://www.cd.cz/") }
            }
        }.cardStyle()
    }
    
    var fuelCard: some View {
        VStack(alignment: .leading, spacing: 9) {
            section("TANKOVÁNÍ & SPOTŘEBA","Evidence tankování")
            Text("🚗 (carName)").font(.headline)
            HStack {
                action("⛽ mBENZIN",.green){ open("https://www.mbenzin.cz/") }
                action("➕ TANKOVÁNÍ",.teal){ addFuel() }
            }
            if !fuelLogs.isEmpty {
                Text("Poslední tankování: \(fuelLogs.last!.liters, specifier: "%.1f") l • \(fuelLogs.last!.price, specifier: "%.2f") Kč/l").font(.caption).foregroundStyle(.secondary)
            }
        }.cardStyle()
    }
    
    var toolsCard: some View {
        VStack(alignment: .leading, spacing: 9) {
            section("DALŠÍ NÁSTROJE","Praktické věci na cestu")
            HStack { action("📅 KALENDÁŘ",.orange){ open("calshow://") }; action("🇨🇿 ZNÁMKA",.blue){ open("https://edalnice.cz/") } }
            HStack { action("🏥 NEMOCNICE",.pink){ search("nemocnice") }; action("🏨 UBYTOVÁNÍ",.orange){ search("hotel") } }
        }.cardStyle()
    }
    
    func section(_ a:String,_ b:String) -> some View {
        VStack(alignment:.leading,spacing:3){ Text(a).font(.title3.bold()); Text(b).font(.subheadline).foregroundStyle(.secondary) }
    }
    func action(_ text:String,_ color:Color,_ fn:@escaping()->Void)->some View {
        Button(action:fn) { Text(text).font(.subheadline.bold()).frame(maxWidth:.infinity).padding(.vertical,14) }
            .foregroundStyle(.white).background(color.opacity(0.22)).overlay(RoundedRectangle(cornerRadius:13).stroke(color.opacity(0.65))).clipShape(RoundedRectangle(cornerRadius:13))
    }
    func quick(_ text:String,_ color:Color,_ fn:@escaping()->Void)->some View {
        action(text,color,fn).frame(minHeight:56)
    }
    func open(_ s:String) {
        if s.hasPrefix("tel://") { if let u=URL(string:s) { UIApplication.shared.open(u) }; return }
        guard let u=URL(string:s) else { return }; showWeb=u
    }
    func search(_ q:String) {
        let enc=q.addingPercentEncoding(withAllowedCharacters:.urlQueryAllowed) ?? q
        open("https://mapy.com/zakladni?q=\(enc)")
    }
    func addFuel() {
        fuelLogs.append(FuelLog(liters:10, price:35.0))
    }
}

struct FuelLog { let liters:Double; let price:Double }

struct EqualizerView: View {
    let active: Bool
    @State private var tick = 0
    var body: some View {
        TimelineView(.animation(minimumInterval: 0.06)) { _ in
            GeometryReader { geo in
                HStack(alignment:.bottom, spacing:2) {
                    ForEach(0..<48, id:\.self) { i in
                        let wave = active ? (0.25 + 0.7 * abs(sin(Double(i)*0.43 + Double(Date.timeIntervalSinceReferenceDate)*4.0))) : 0.08
                        RoundedRectangle(cornerRadius:2).fill(LinearGradient(colors:[.teal,.purple,.pink], startPoint:.bottom, endPoint:.top))
                            .frame(height:max(8,geo.size.height*wave))
                    }
                }
            }
        }
    }
}

struct WebURL: Identifiable { let id=UUID(); let url:URL }
struct SafariView: UIViewControllerRepresentable {
    let url:URL
    func makeUIViewController(context:Context)->SFSafariViewController { SFSafariViewController(url:url) }
    func updateUIViewController(_ vc:SFSafariViewController,context:Context){}
}
