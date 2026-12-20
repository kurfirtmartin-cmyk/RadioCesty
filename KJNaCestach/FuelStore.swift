import Foundation
import Combine

struct FuelEntry: Identifiable, Codable {
    let id: UUID
    let date: Date
    let liters: Double
    let pricePerLiter: Double
    let odometer: Double
    let station: String
    let note: String
    var total: Double { liters * pricePerLiter }
}

final class FuelStore: ObservableObject {
    @Published private(set) var entries: [FuelEntry] = [] { didSet { save() } }
    private let key = "KJNaCestach.fuel.entries"

    init() { load() }

    func add(liters: Double, price: Double, odometer: Double, station: String, note: String) {
        entries.insert(FuelEntry(id: UUID(), date: Date(), liters: liters, pricePerLiter: price, odometer: odometer, station: station, note: note), at: 0)
    }
    func delete(at offsets: IndexSet) { entries.remove(atOffsets: offsets) }

    var totalSpent: Double { entries.reduce(0) { $0 + $1.total } }
    var totalLiters: Double { entries.reduce(0) { $0 + $1.liters } }
    var averagePrice: Double? { totalLiters > 0 ? totalSpent / totalLiters : nil }

    var averageConsumption: Double? {
        guard entries.count >= 2 else { return nil }
        let a = entries.sorted { $0.odometer < $1.odometer }
        var liters = 0.0, km = 0.0
        for i in 1..<a.count { liters += a[i].liters; km += max(0, a[i].odometer - a[i-1].odometer) }
        return km > 0 ? liters / km * 100 : nil
    }

    var pricePerKm: Double? {
        guard entries.count >= 2 else { return nil }
        let a = entries.sorted { $0.odometer < $1.odometer }
        let km = max(0, a.last!.odometer - a.first!.odometer)
        return km > 0 ? totalSpent / km : nil
    }

    private func save() {
        if let d = try? JSONEncoder().encode(entries) { UserDefaults.standard.set(d, forKey: key) }
    }
    private func load() {
        if let d = UserDefaults.standard.data(forKey: key),
           let v = try? JSONDecoder().decode([FuelEntry].self, from: d) { entries = v }
    }
}