import SwiftUI
import SafariServices
import UIKit

extension Color {
    static let appBackground = Color(red: 0.018, green: 0.028, blue: 0.045)
}

struct PremiumCard: ViewModifier {
    func body(content: Content) -> some View {
        content
            .padding(16)
            .background(
                LinearGradient(
                    colors: [Color.white.opacity(0.075), Color.white.opacity(0.035)],
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                )
            )
            .overlay(RoundedRectangle(cornerRadius: 24).stroke(Color.white.opacity(0.09), lineWidth: 1))
            .clipShape(RoundedRectangle(cornerRadius: 24))
            .shadow(color: .black.opacity(0.25), radius: 16, y: 8)
    }
}

struct NeonButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .foregroundStyle(.black)
            .background(
                LinearGradient(colors: [.cyan, .teal], startPoint: .leading, endPoint: .trailing)
            )
            .clipShape(RoundedRectangle(cornerRadius: 16))
            .opacity(configuration.isPressed ? 0.75 : 1)
    }
}

struct GlassButtonStyle: ButtonStyle {
    let color: Color
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .foregroundStyle(.white)
            .background(color.opacity(configuration.isPressed ? 0.34 : 0.18))
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(color.opacity(0.45), lineWidth: 1))
            .clipShape(RoundedRectangle(cornerRadius: 14))
            .scaleEffect(configuration.isPressed ? 0.98 : 1)
    }
}

extension View {
    func premiumCard() -> some View { modifier(PremiumCard()) }
    func cardStyle() -> some View { premiumCard() }
}


struct FuelEntryView: View {
    let carName: String
    let onSave: (Double, Double, Double) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var odometer = ""
    @State private var liters = ""
    @State private var price = ""

    var valid: Bool {
        Double(odometer.replacingOccurrences(of: ",", with: ".")) != nil &&
        Double(liters.replacingOccurrences(of: ",", with: ".")) != nil &&
        Double(price.replacingOccurrences(of: ",", with: ".")) != nil
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("MOJE AUTO") { Label(carName, systemImage: "car.fill") }
                Section("TANKOVÁNÍ") {
                    TextField("Tachometr • km", text: $odometer).keyboardType(.decimalPad)
                    TextField("Natankováno • litry", text: $liters).keyboardType(.decimalPad)
                    TextField("Cena za litr • Kč", text: $price).keyboardType(.decimalPad)
                }
                Button("ULOŽIT TANKOVÁNÍ") {
                    guard let o = Double(odometer.replacingOccurrences(of: ",", with: ".")),
                          let l = Double(liters.replacingOccurrences(of: ",", with: ".")),
                          let p = Double(price.replacingOccurrences(of: ",", with: ".")),
                          o > 0, l > 0, p > 0 else { return }
                    onSave(l, p, o)
                    dismiss()
                }
                .frame(maxWidth: .infinity)
                .disabled(!valid)
            }
            .navigationTitle("Tankování")
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Zavřít") { dismiss() } } }
        }
        .presentationDetents([.medium])
    }
}

struct WeatherDetailView: View {
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        NavigationStack {
            VStack(spacing: 18) {
                Image(systemName: "cloud.sun.fill").font(.system(size: 70)).foregroundStyle(.cyan)
                Text("POČASÍ").font(.system(size: 30, weight: .black))
                Text("Aktuální počasí pro Ostravu a okolí.")
                    .multilineTextAlignment(.center).foregroundStyle(.secondary)
                Button("OTEVŘÍT POČASÍ") {
                    if let u = URL(string: "https://www.google.com/search?q=pocasi+Ostrava") {
                        UIApplication.shared.open(u)
                    }
                }
                .buttonStyle(NeonButtonStyle())
                Spacer()
            }
            .padding(28)
            .navigationTitle("Počasí")
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Hotovo") { dismiss() } } }
        }
        .presentationDetents([.medium])
    }
}

struct MoreMenuView: View {
    let open: (String) -> Void
    let search: (String) -> Void
    let appleMaps: (String) -> Void
    let showKJ: () -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                    moreItem("video.fill", "KAMERY", .purple) { open("https://kamery.ovanet.cz/") }
                    moreItem("map.fill", "APPLE MAPY", .blue) { appleMaps("Ostrava") }
                    moreItem("fuelpump.fill", "mBENZIN", .green) { open("https://www.mbenzin.cz/") }
                    moreItem("parkingsign.fill", "PARKOVÁNÍ", .cyan) { search("parkoviště") }
                    moreItem("mountain.2.fill", "VÝLETY", .orange) { search("výlety") }
                    moreItem("wrench.and.screwdriver.fill", "AUTOSERVIS", .blue) { search("autoservis") }
                    moreItem("cup.and.saucer.fill", "ODPOČÍVADLA", .green) { search("odpočívadlo") }
                    moreItem("cross.case.fill", "NEMOCNICE", .pink) { search("nemocnice") }
                    moreItem("bed.double.fill", "UBYTOVÁNÍ", .orange) { search("hotel") }
                    moreItem("calendar", "KALENDÁŘ", .orange) { open("calshow://") }
                    moreItem("ticket.fill", "DÁLNIČNÍ ZNÁMKA", .blue) { open("https://edalnice.cz/") }
                    moreItem("lifepreserver.fill", "POMOC 112", .pink) { open("tel://112") }
                    moreItem("info.circle.fill", "KJ NA CESTÁCH", .cyan) { showKJ() }
                }
                .padding()
            }
            .navigationTitle("Více")
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Hotovo") { dismiss() } } }
        }
    }

    func moreItem(_ icon: String, _ title: String, _ color: Color, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 8) {
                Image(systemName: icon).font(.title2).foregroundStyle(color)
                Text(title).font(.caption.bold()).multilineTextAlignment(.center).minimumScaleFactor(0.7)
            }
            .frame(maxWidth: .infinity, minHeight: 78)
            .background(Color.white.opacity(0.055))
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(color.opacity(0.2)))
            .clipShape(RoundedRectangle(cornerRadius: 16))
        }
        .foregroundStyle(.white)
    }
}

struct AboutKJView: View {
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        NavigationStack {
            VStack(spacing: 18) {
                Image(systemName: "car.fill").font(.system(size: 58)).foregroundStyle(.cyan)
                Text("KJ NA CESTÁCH").font(.system(size: 28, weight: .black))
                Text("Praktická aplikace pro cestování, rádio, počasí, dopravu, tankování a nástroje pro řidiče.")
                    .multilineTextAlignment(.center).foregroundStyle(.secondary)
                Text("iOS verze • moderní KJ design").font(.caption.bold()).foregroundStyle(.cyan)
                Spacer()
            }
            .padding(28)
            .navigationTitle("KJ Na Cestách")
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Hotovo") { dismiss() } } }
        }
        .presentationDetents([.medium])
    }
}
