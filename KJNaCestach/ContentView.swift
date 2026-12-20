import SwiftUI
import MapKit
import UIKit

struct ContentView: View {
    @EnvironmentObject var location: LocationManager
    @EnvironmentObject var weather: WeatherService
    @EnvironmentObject var fuel: FuelStore
    @State private var tab = 0
    @State private var weatherSheet = false
    @State private var locationSheet = false
    @State private var settingsSheet = false

    var body: some View {
        TabView(selection: $tab) {
            NavigationStack {
                HomeView(tab: $tab, weatherSheet: $weatherSheet, locationSheet: $locationSheet, settingsSheet: $settingsSheet)
            }.tabItem { Label("Domů", systemImage: "house.fill") }.tag(0)

            NavigationStack { FuelView() }.tabItem { Label("Tankování", systemImage: "fuelpump.fill") }.tag(1)
            NavigationStack { MapView() }.tabItem { Label("Mapa", systemImage: "map.fill") }.tag(2)
        }
        .sheet(isPresented: $weatherSheet) { WeatherDetailView() }
        .sheet(isPresented: $locationSheet) { LocationView() }
        .sheet(isPresented: $settingsSheet) { SettingsView() }
        .task { location.requestLocation() }
        .onChange(of: location.location) { _, loc in
            guard let loc else { return }
            Task { await weather.load(latitude: loc.coordinate.latitude, longitude: loc.coordinate.longitude) }
        }
    }
}

struct HomeView: View {
    @Binding var tab: Int
    @EnvironmentObject var location: LocationManager
    @EnvironmentObject var weather: WeatherService
    @Binding var weatherSheet: Bool
    @Binding var locationSheet: Bool
    @Binding var settingsSheet: Bool

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                HStack {
                    VStack(alignment: .leading) {
                        Text("KJ Na Cestách").font(.largeTitle.bold())
                        Text("Cestuj chytře a v klidu").foregroundStyle(.secondary)
                    }
                    Spacer()
                    Button { settingsSheet = true } label: { Image(systemName: "gearshape.fill").font(.title2) }
                        .buttonStyle(.bordered)
                }

                Button { locationSheet = true } label: {
                    HStack {
                        Image(systemName: "location.fill")
                        VStack(alignment: .leading) {
                            Text("Lokalita").font(.caption).foregroundStyle(.secondary)
                            Text(location.city).font(.headline)
                        }
                        Spacer(); Image(systemName: "chevron.right")
                    }.padding().background(.thinMaterial).clipShape(RoundedRectangle(cornerRadius: 18))
                }.buttonStyle(.plain)

                Button { weatherSheet = true } label: { WeatherCard() }.buttonStyle(.plain)

                QuickCard(title: "Tankování", subtitle: "Přehled spotřeby a historie", icon: "fuelpump.fill") { tab = 1 }
                QuickCard(title: "Mapa", subtitle: "Trasa a okolí", icon: "map.fill") { tab = 2 }

                if let error = weather.error {
                    Text(error).font(.footnote).foregroundStyle(.secondary)
                }
            }.padding()
        }.navigationBarHidden(true)
    }
}

struct WeatherCard: View {
    @EnvironmentObject var weather: WeatherService
    @EnvironmentObject var location: LocationManager

    var body: some View {
        HStack(spacing: 16) {
            Image(systemName: WeatherService.symbol(weather.current?.code ?? 0)).font(.system(size: 42))
            VStack(alignment: .leading) {
                Text("Počasí").font(.caption).foregroundStyle(.secondary)
                if let w = weather.current {
                    Text(String(format: "%.0f °C", w.temperature)).font(.title.bold())
                    Text(WeatherService.text(w.code))
                } else if weather.isLoading {
                    Text("Načítám…").font(.headline)
                } else {
                    Text("Klepni pro načtení").font(.headline)
                }
                Text(location.city).font(.caption).foregroundStyle(.secondary)
            }
            Spacer(); Image(systemName: "chevron.right")
        }.padding().background(.blue.opacity(0.12)).clipShape(RoundedRectangle(cornerRadius: 20))
    }
}

struct QuickCard: View {
    let title: String; let subtitle: String; let icon: String; let action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack {
                Image(systemName: icon).font(.title2).frame(width: 42)
                VStack(alignment: .leading) { Text(title).font(.headline); Text(subtitle).font(.subheadline).foregroundStyle(.secondary) }
                Spacer(); Image(systemName: "chevron.right").foregroundStyle(.secondary)
            }.padding().background(.thinMaterial).clipShape(RoundedRectangle(cornerRadius: 18))
        }.buttonStyle(.plain)
    }
}

struct WeatherDetailView: View {
    @Environment(\.dismiss) var dismiss
    @EnvironmentObject var weather: WeatherService
    @EnvironmentObject var location: LocationManager

    var body: some View {
        NavigationStack {
            Group {
                if let w = weather.current {
                    VStack(spacing: 20) {
                        Image(systemName: WeatherService.symbol(w.code)).font(.system(size: 80))
                        Text("\(w.temperature, specifier: "%.0f") °C").font(.system(size: 54, weight: .bold))
                        Text(WeatherService.text(w.code)).font(.title2)
                        Text(location.city).foregroundStyle(.secondary)
                        HStack {
                            Metric(title: "Pocitově", value: String(format: "%.0f °C", w.feelsLike), icon: "thermometer")
                            Metric(title: "Vítr", value: String(format: "%.0f km/h", w.wind), icon: "wind")
                            Metric(title: "Vlhkost", value: String(format: "%.0f %%", w.humidity), icon: "humidity")
                        }
                        Spacer()
                    }.padding()
                } else { ProgressView("Načítám počasí…") }
            }
            .navigationTitle("Počasí")
            .toolbar { ToolbarItem(placement: .topBarTrailing) { Button("Hotovo") { dismiss() } } }
        }
        .task {
            if let l = location.location { await weather.load(latitude: l.coordinate.latitude, longitude: l.coordinate.longitude) }
        }
    }
}

struct Metric: View {
    let title: String; let value: String; let icon: String
    var body: some View { VStack { Image(systemName: icon); Text(value).font(.headline); Text(title).font(.caption).foregroundStyle(.secondary) }.frame(maxWidth: .infinity) }
}

struct LocationView: View {
    struct CityItem: Identifiable {
        let id = UUID()
        let name: String
        let latitude: Double
        let longitude: Double
    }

    @Environment(\.dismiss) var dismiss
    @EnvironmentObject var location: LocationManager
    @EnvironmentObject var weather: WeatherService
    @State private var search = ""

    let cities = [
        CityItem(name:"Ostrava",latitude:49.8209,longitude:18.2625),
        CityItem(name:"Vsetín",latitude:49.3387,longitude:17.9962),
        CityItem(name:"Zlín",latitude:49.2265,longitude:17.6680),
        CityItem(name:"Frýdek-Místek",latitude:49.6819,longitude:18.3673),
        CityItem(name:"Nový Jičín",latitude:49.5944,longitude:18.0103),
        CityItem(name:"Opava",latitude:49.9407,longitude:17.8948),
        CityItem(name:"Těrlicko",latitude:49.7518,longitude:18.4829),
        CityItem(name:"Praha",latitude:50.0755,longitude:14.4378),
        CityItem(name:"Brno",latitude:49.1951,longitude:16.6068),
        CityItem(name:"Olomouc",latitude:49.5938,longitude:17.2509)
    ]

    var filtered: [CityItem] {
        search.isEmpty ? cities : cities.filter { $0.name.localizedCaseInsensitiveContains(search) }
    }

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Button { location.requestLocation(); dismiss() } label: {
                        Label("Použít moji aktuální polohu", systemImage: "location.fill")
                    }
                }
                Section("Vyber lokalitu") {
                    ForEach(filtered) { city in
                        Button {
                            location.useCity(city.name, latitude: city.latitude, longitude: city.longitude)
                            Task { await weather.load(latitude: city.latitude, longitude: city.longitude) }
                            dismiss()
                        } label: {
                            HStack {
                                Text(city.name)
                                Spacer()
                                if location.city == city.name { Image(systemName: "checkmark") }
                            }
                        }
                    }
                }
            }
            .searchable(text: $search, prompt: "Hledej město")
            .navigationTitle("Lokalita")
            .toolbar { ToolbarItem(placement: .topBarTrailing) { Button("Hotovo") { dismiss() } } }
        }
    }
}

struct FuelView: View {
    @EnvironmentObject var fuel: FuelStore
    @State private var addSheet = false

    var body: some View {
        List {
            Section {
                HStack {
                    Stat(title:"Celkem",value:String(format:"%.0f Kč",fuel.totalSpent),icon:"creditcard.fill")
                    Stat(title:"Litry",value:String(format:"%.1f l",fuel.totalLiters),icon:"drop.fill")
                    Stat(title:"Cena/l",value:fuel.averagePrice.map{String(format:"%.2f Kč",$0)} ?? "—",icon:"tag.fill")
                }
                HStack {
                    Stat(title:"Spotřeba",value:fuel.averageConsumption.map{String(format:"%.1f l/100 km",$0)} ?? "—",icon:"chart.line.uptrend.xyaxis")
                    Stat(title:"Cena/km",value:fuel.pricePerKm.map{String(format:"%.2f Kč",$0)} ?? "—",icon:"road.lanes")
                }
            }
            Section("Historie tankování") {
                if fuel.entries.isEmpty {
                    VStack(spacing: 8) { Image(systemName:"fuelpump").font(.largeTitle); Text("Zatím žádné tankování"); Text("Přidej první tankování tlačítkem +").font(.footnote).foregroundStyle(.secondary) }.frame(maxWidth:.infinity).padding()
                } else {
                    ForEach(fuel.entries) { e in
                        VStack(alignment:.leading,spacing:5) {
                            HStack { Text(e.station.isEmpty ? "Tankování" : e.station).font(.headline); Spacer(); Text(String(format:"%.0f Kč",e.total)).bold() }
                            Text(String(format:"%.2f l × %.2f Kč/l",e.liters,e.pricePerLiter)).foregroundStyle(.secondary)
                            HStack { Text("Stav km: \(e.odometer, specifier: "%.0f")"); Spacer(); Text(e.date.formatted(date:.numeric,time:.shortened)) }.font(.caption).foregroundStyle(.secondary)
                            if !e.note.isEmpty { Text(e.note).font(.caption) }
                        }.padding(.vertical,4)
                    }.onDelete(perform:fuel.delete)
                }
            }
        }
        .navigationTitle("Tankování")
        .toolbar { ToolbarItem(placement:.topBarTrailing) { Button { addSheet = true } label:{Image(systemName:"plus")} } }
        .sheet(isPresented:$addSheet) { AddFuelView() }
    }
}

struct Stat: View {
    let title:String; let value:String; let icon:String
    var body: some View { VStack(spacing:5){Image(systemName:icon);Text(value).font(.headline).minimumScaleFactor(0.7);Text(title).font(.caption).foregroundStyle(.secondary)}.frame(maxWidth:.infinity) }
}

struct AddFuelView: View {
    @Environment(\.dismiss) var dismiss
    @EnvironmentObject var fuel: FuelStore
    @State private var liters=""; @State private var price=""; @State private var odometer=""; @State private var station=""; @State private var note=""

    private func num(_ s:String)->Double { Double(s.replacingOccurrences(of:",",with:".")) ?? 0 }

    var body: some View {
        NavigationStack {
            Form {
                Section("Tankování") {
                    TextField("Litry",text:$liters).keyboardType(.decimalPad)
                    TextField("Cena za litr (Kč)",text:$price).keyboardType(.decimalPad)
                    TextField("Stav tachometru (km)",text:$odometer).keyboardType(.decimalPad)
                    TextField("Čerpací stanice",text:$station)
                    TextField("Poznámka",text:$note)
                }
                Section("Souhrn") { if num(liters)>0 && num(price)>0 { HStack { Text("Celkem"); Spacer(); Text(String(format: "%.2f Kč", num(liters)*num(price))).bold() } } }
            }
            .navigationTitle("Přidat tankování")
            .toolbar {
                ToolbarItem(placement:.cancellationAction){Button("Zrušit"){dismiss()}}
                ToolbarItem(placement:.confirmationAction){Button("Uložit"){
                    let l=num(liters),p=num(price),km=num(odometer)
                    guard l>0 && p>0 else{return}
                    fuel.add(liters:l,price:p,odometer:km,station:station,note:note); dismiss()
                }}
            }
        }
    }
}

struct MapView: View {
    @EnvironmentObject var location: LocationManager
    @State private var position = MapCameraPosition.region(MKCoordinateRegion(center:.init(latitude:49.8209,longitude:18.2625),span:.init(latitudeDelta:0.2,longitudeDelta:0.2)))
    var body: some View {
        Map(position:$position) {
            if let l=location.location { Marker(location.city,coordinate:l.coordinate) }
        }
        .navigationTitle("Mapa")
        .onAppear {
            if let l=location.location { position = .region(MKCoordinateRegion(center:l.coordinate,span:.init(latitudeDelta:0.15,longitudeDelta:0.15))) }
        }
    }
}

struct SettingsView: View {
    @Environment(\.dismiss) var dismiss
    @EnvironmentObject var location: LocationManager

    var status: String {
        switch location.authorization {
        case .authorizedAlways,.authorizedWhenInUse:return "Povoleno"
        case .denied,.restricted:return "Zakázáno"
        case .notDetermined:return "Nenastaveno"
        @unknown default:return "Neznámé"
        }
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Poloha") {
                    HStack { Label("Stav oprávnění",systemImage:"location.fill"); Spacer(); Text(status).foregroundStyle(.secondary) }
                    Button("Aktualizovat moji polohu"){ location.requestLocation() }
                    Button("Otevřít nastavení iPhonu") {
                        if let url=URL(string:UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
                    }
                    if let e=location.errorMessage { Text(e).font(.footnote).foregroundStyle(.secondary) }
                }
                Section("Aplikace") {
                    HStack{Text("Verze");Spacer();Text("1.0.0").foregroundStyle(.secondary)}
                    Text("Počasí využívá Open-Meteo. Výběr města funguje i bez GPS.").font(.footnote).foregroundStyle(.secondary)
                }
            }
            .navigationTitle("Nastavení")
            .toolbar { ToolbarItem(placement:.topBarTrailing){Button("Hotovo"){dismiss()}} }
        }
    }
}