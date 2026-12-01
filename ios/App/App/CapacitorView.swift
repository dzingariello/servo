import SwiftUI
import Capacitor
import UniformTypeIdentifiers
import WidgetKit

public struct CapacitorView: UIViewControllerRepresentable {
    public func makeUIViewController(context: Context) -> CAPBridgeViewController {
        AppBridgeViewController()
    }

    public func updateUIViewController(_ vc: CAPBridgeViewController, context: Context) {}
}

/// Registers the app's own native plugins once the Capacitor bridge is ready.
class AppBridgeViewController: CAPBridgeViewController {
    override func capacitorDidLoad() {
        bridge?.registerPluginInstance(CollectionFilePlugin())
        bridge?.registerPluginInstance(HomeWidgetPlugin())
    }
}

/// Keeps the collection in one JSON file the user picks (iCloud Drive, any Files provider)
/// or in the app's own Documents folder (visible in Files under "On My iPhone").
@objc(CollectionFilePlugin)
public class CollectionFilePlugin: CAPPlugin, CAPBridgedPlugin, UIDocumentPickerDelegate {
    public let identifier = "CollectionFilePlugin"
    public let jsName = "CollectionFile"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "status", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "createFile", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "openFile", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "useLocal", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "read", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "write", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "forget", returnType: CAPPluginReturnPromise)
    ]

    private let bookmarkKey = "collectionFile.bookmark"
    private let modeKey = "collectionFile.mode"
    private let ioQueue = DispatchQueue(label: "collection.file.io", qos: .userInitiated)
    private var pendingCall: CAPPluginCall?

    private var defaults: UserDefaults { UserDefaults.standard }
    private var mode: String { defaults.string(forKey: modeKey) ?? "none" }

    private var localURL: URL {
        let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        return docs.appendingPathComponent("Servo Collection.json")
    }

    // MARK: - URL handling

    private func currentURL() -> URL? {
        if mode == "local" { return localURL }
        guard mode == "cloud", let data = defaults.data(forKey: bookmarkKey) else { return nil }
        var stale = false
        guard let url = try? URL(resolvingBookmarkData: data, options: [], relativeTo: nil, bookmarkDataIsStale: &stale) else { return nil }
        if stale { saveBookmark(for: url) }
        return url
    }

    @discardableResult
    private func saveBookmark(for url: URL) -> Bool {
        let access = url.startAccessingSecurityScopedResource()
        defer { if access { url.stopAccessingSecurityScopedResource() } }
        guard let data = try? url.bookmarkData(options: [], includingResourceValuesForKeys: nil, relativeTo: nil) else { return false }
        defaults.set(data, forKey: bookmarkKey)
        defaults.set("cloud", forKey: modeKey)
        return true
    }

    private func info(_ url: URL?) -> [String: Any] {
        var out: [String: Any] = ["mode": mode, "platform": "ios"]
        guard let url = url else { return out }
        let access = url.startAccessingSecurityScopedResource()
        defer { if access { url.stopAccessingSecurityScopedResource() } }
        out["name"] = url.lastPathComponent
        out["location"] = url.deletingLastPathComponent().lastPathComponent
        let values = try? url.resourceValues(forKeys: [.contentModificationDateKey, .isUbiquitousItemKey])
        out["cloud"] = values?.isUbiquitousItem ?? false
        if let date = values?.contentModificationDate { out["modified"] = date.timeIntervalSince1970 * 1000 }
        out["exists"] = FileManager.default.fileExists(atPath: url.path) || (values?.isUbiquitousItem ?? false)
        return out
    }

    // MARK: - Coordinated file access (safe with iCloud sync)

    private func coordinatedRead(_ url: URL) throws -> String {
        let access = url.startAccessingSecurityScopedResource()
        defer { if access { url.stopAccessingSecurityScopedResource() } }
        try? FileManager.default.startDownloadingUbiquitousItem(at: url)
        var coordError: NSError?
        var result: Result<String, Error> = .failure(NSError(domain: "CollectionFile", code: 1, userInfo: [NSLocalizedDescriptionKey: "Could not read the file"]))
        NSFileCoordinator(filePresenter: nil).coordinate(readingItemAt: url, options: [], error: &coordError) { readURL in
            do { result = .success(try String(contentsOf: readURL, encoding: .utf8)) } catch { result = .failure(error) }
        }
        if let e = coordError { throw e }
        return try result.get()
    }

    private func coordinatedWrite(_ url: URL, _ content: String) throws {
        let access = url.startAccessingSecurityScopedResource()
        defer { if access { url.stopAccessingSecurityScopedResource() } }
        var coordError: NSError?
        var writeError: Error?
        NSFileCoordinator(filePresenter: nil).coordinate(writingItemAt: url, options: .forReplacing, error: &coordError) { writeURL in
            do { try content.write(to: writeURL, atomically: true, encoding: .utf8) } catch { writeError = error }
        }
        if let e = coordError { throw e }
        if let e = writeError { throw e }
    }

    // MARK: - Plugin methods

    @objc func status(_ call: CAPPluginCall) {
        call.resolve(info(currentURL()))
    }

    @objc func read(_ call: CAPPluginCall) {
        guard let url = currentURL() else { call.reject("No collection file chosen", "NO_FILE"); return }
        ioQueue.async {
            do {
                let text = try self.coordinatedRead(url)
                var out = self.info(url); out["content"] = text
                call.resolve(out)
            } catch {
                call.reject("Could not read the collection file: \(error.localizedDescription)", "READ_FAILED")
            }
        }
    }

    @objc func write(_ call: CAPPluginCall) {
        guard let content = call.getString("content") else { call.reject("Missing content"); return }
        guard let url = currentURL() else { call.reject("No collection file chosen", "NO_FILE"); return }
        ioQueue.async {
            do {
                try self.coordinatedWrite(url, content)
                call.resolve(self.info(url))
            } catch {
                call.reject("Could not save the collection file: \(error.localizedDescription)", "WRITE_FAILED")
            }
        }
    }

    @objc func useLocal(_ call: CAPPluginCall) {
        defaults.set("local", forKey: modeKey)
        let url = localURL
        ioQueue.async {
            if let content = call.getString("content"), !FileManager.default.fileExists(atPath: url.path) {
                try? content.write(to: url, atomically: true, encoding: .utf8)
            }
            call.resolve(self.info(url))
        }
    }

    @objc func forget(_ call: CAPPluginCall) {
        defaults.removeObject(forKey: bookmarkKey)
        defaults.removeObject(forKey: modeKey)
        call.resolve()
    }

    /// Lets the user choose where to save a new collection file (iCloud Drive, On My iPhone, other providers).
    @objc func createFile(_ call: CAPPluginCall) {
        let name = call.getString("name") ?? "Servo Collection.json"
        let content = call.getString("content") ?? "{}"
        let tmp = FileManager.default.temporaryDirectory.appendingPathComponent(name)
        do {
            try? FileManager.default.removeItem(at: tmp)
            try content.write(to: tmp, atomically: true, encoding: .utf8)
        } catch {
            call.reject("Could not prepare the file: \(error.localizedDescription)"); return
        }
        DispatchQueue.main.async {
            let picker = UIDocumentPickerViewController(forExporting: [tmp], asCopy: false)
            self.present(picker, call)
        }
    }

    /// Lets the user pick an existing collection file.
    @objc func openFile(_ call: CAPPluginCall) {
        DispatchQueue.main.async {
            let picker = UIDocumentPickerViewController(forOpeningContentTypes: [.json, .plainText, .data], asCopy: false)
            self.present(picker, call)
        }
    }

    private func present(_ picker: UIDocumentPickerViewController, _ call: CAPPluginCall) {
        pendingCall?.reject("Replaced by a new request", "CANCELLED")
        pendingCall = call
        picker.delegate = self
        picker.allowsMultipleSelection = false
        picker.shouldShowFileExtensions = true
        guard let vc = bridge?.viewController else { call.reject("No view to present from"); pendingCall = nil; return }
        vc.present(picker, animated: true)
    }

    public func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
        guard let call = pendingCall else { return }
        pendingCall = nil
        guard let url = urls.first else { call.reject("No file chosen", "CANCELLED"); return }
        if saveBookmark(for: url) {
            call.resolve(info(url))
        } else {
            call.reject("Could not keep access to that file", "BOOKMARK_FAILED")
        }
    }

    public func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
        pendingCall?.reject("Cancelled", "CANCELLED")
        pendingCall = nil
    }
}


/// Saves the pixel-art widget pictures the app draws into the shared App Group folder,
/// then asks WidgetKit to show them.
@objc(HomeWidgetPlugin)
public class HomeWidgetPlugin: CAPPlugin, CAPBridgedPlugin {
    public let identifier = "HomeWidgetPlugin"
    public let jsName = "HomeWidget"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "update", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "shareImage", returnType: CAPPluginReturnPromise)
    ]
    static let appGroup = "group.io.github.dzingariello.servo"

    @objc func update(_ call: CAPPluginCall) {
        guard let dir = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: Self.appGroup) else {
            call.reject("The widget folder isn't available. Turn on the App Group \(Self.appGroup) in Xcode.")
            return
        }
        do {
            for key in ["small", "medium", "smallDark", "mediumDark"] {
                guard let b64 = call.getString(key), let data = Data(base64Encoded: b64) else { continue }
                try data.write(to: dir.appendingPathComponent("widget-\(key).png"), options: .atomic)
            }
            WidgetCenter.shared.reloadAllTimelines()
            call.resolve()
        } catch {
            call.reject(error.localizedDescription)
        }
    }

    /// Opens the share sheet with a picture the app drew (the year-in-review card).
    @objc func shareImage(_ call: CAPPluginCall) {
        guard let b64 = call.getString("png"), let data = Data(base64Encoded: b64), let image = UIImage(data: data) else {
            call.reject("No picture to share")
            return
        }
        DispatchQueue.main.async {
            guard let host = self.bridge?.viewController else { call.reject("Nothing to show the share sheet on"); return }
            let sheet = UIActivityViewController(activityItems: [image], applicationActivities: nil)
            if let pop = sheet.popoverPresentationController {
                pop.sourceView = host.view
                pop.sourceRect = CGRect(x: host.view.bounds.midX, y: host.view.bounds.midY, width: 0, height: 0)
                pop.permittedArrowDirections = []
            }
            sheet.completionWithItemsHandler = { _, completed, _, _ in call.resolve(["shared": completed]) }
            host.present(sheet, animated: true)
        }
    }
}
