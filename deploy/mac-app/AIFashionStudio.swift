import AppKit
import WebKit

private let serverURL = URL(string: "http://127.0.0.1:8080")

// Keeps process and health work away from the menu's main thread.
final class ServerControl {
    let script: URL?

    init() {
        guard let path = Bundle.main.object(forInfoDictionaryKey: "AIFSProjectPath") as? String,
              !path.isEmpty else {
            script = nil
            return
        }
        let candidate = URL(fileURLWithPath: path).appendingPathComponent("deploy/mac.sh")
        script = FileManager.default.fileExists(atPath: candidate.path) ? candidate : nil
    }

    func checkHealth(_ completion: @escaping (Bool) -> Void) {
        guard let base = serverURL else {
            DispatchQueue.main.async { completion(false) }
            return
        }
        var request = URLRequest(url: base.appendingPathComponent("actuator/health"))
        request.timeoutInterval = 2
        URLSession.shared.dataTask(with: request) { data, response, _ in
            let healthy = (response as? HTTPURLResponse)?.statusCode == 200
                && data.flatMap { String(data: $0, encoding: .utf8) }?.contains("\"UP\"") == true
            DispatchQueue.main.async { completion(healthy) }
        }.resume()
    }

    func run(_ command: String, completion: @escaping (Bool) -> Void) {
        guard let script = script else {
            DispatchQueue.main.async { completion(false) }
            return
        }
        DispatchQueue.global(qos: .utility).async {
            let logDirectory = FileManager.default.homeDirectoryForCurrentUser
                .appendingPathComponent("ai-fashion-studio-data/logs", isDirectory: true)
            do {
                try FileManager.default.createDirectory(at: logDirectory, withIntermediateDirectories: true)
                let log = logDirectory.appendingPathComponent("menubar.log")
                if !FileManager.default.fileExists(atPath: log.path) {
                    FileManager.default.createFile(atPath: log.path, contents: nil)
                }
                let handle = try FileHandle(forWritingTo: log)
                handle.seekToEndOfFile()
                let process = Process()
                process.executableURL = URL(fileURLWithPath: "/bin/bash")
                process.arguments = [script.path, command]
                var environment = ProcessInfo.processInfo.environment
                environment["PATH"] = "/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin:/usr/sbin:/sbin"
                process.environment = environment
                process.standardOutput = handle
                process.standardError = handle
                process.terminationHandler = { finished in
                    try? handle.close()
                    DispatchQueue.main.async { completion(finished.terminationStatus == 0) }
                }
                try process.run()
            } catch {
                DispatchQueue.main.async { completion(false) }
            }
        }
    }
}

// Reads the local Codex usage record without contacting the authenticated server API.
final class UsageReader {
    func read(_ completion: @escaping (String?) -> Void) {
        DispatchQueue.global(qos: .utility).async {
            let root = FileManager.default.homeDirectoryForCurrentUser
                .appendingPathComponent(".codex/sessions", isDirectory: true)
            let keys: Set<URLResourceKey> = [.contentModificationDateKey, .isRegularFileKey]
            var files: [(URL, Date)] = []
            if let enumerator = FileManager.default.enumerator(at: root, includingPropertiesForKeys: Array(keys)) {
                for case let file as URL in enumerator where file.pathExtension == "jsonl" {
                    guard let values = try? file.resourceValues(forKeys: keys),
                          values.isRegularFile == true else { continue }
                    files.append((file, values.contentModificationDate ?? .distantPast))
                }
            }
            files.sort { $0.1 > $1.1 }
            var result: String?
            for (file, _) in files.prefix(30) {
                guard let contents = try? String(contentsOf: file, encoding: .utf8) else { continue }
                for line in contents.split(separator: "\n").reversed() where line.contains("\"rate_limits\"") {
                    guard let data = line.data(using: .utf8),
                          let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
                          let payload = json["payload"] as? [String: Any],
                          let limits = payload["rate_limits"] as? [String: Any],
                          let primary = limits["primary"] as? [String: Any],
                          let secondary = limits["secondary"] as? [String: Any],
                          let fiveHour = primary["used_percent"] as? NSNumber,
                          let weekly = secondary["used_percent"] as? NSNumber else { continue }
                    let reset = primary["resets_at"] as? NSNumber
                    let first = reset.map { $0.doubleValue < Date().timeIntervalSince1970 } == true
                        ? "5시간 초기화됨" : "5시간 \(fiveHour)%"
                    result = "ChatGPT 한도  \(first) · 주간 \(weekly)%"
                    break
                }
                if result != nil { break }
            }
            DispatchQueue.main.async { completion(result) }
        }
    }
}

// Owns the web window so closing it leaves the menu app running.
final class AppWindow: NSObject, WKUIDelegate, WKNavigationDelegate, WKDownloadDelegate {
    private var window: NSWindow?
    private var webView: WKWebView?
    private var downloads: [ObjectIdentifier: URL] = [:]

    func open() {
        if window == nil {
            let configuration = WKWebViewConfiguration()
            configuration.websiteDataStore = .default()
            let view = WKWebView(frame: .zero, configuration: configuration)
            view.uiDelegate = self
            view.navigationDelegate = self
            let created = NSWindow(contentRect: NSRect(x: 0, y: 0, width: 1200, height: 900),
                                   styleMask: [.titled, .closable, .miniaturizable, .resizable],
                                   backing: .buffered, defer: false)
            created.title = "AI Fashion Studio"
            created.isReleasedWhenClosed = false
            created.contentView = view
            created.center()
            created.setFrameAutosaveName("AI Fashion Studio Window v2")
            window = created
            webView = view
            if let url = serverURL { view.load(URLRequest(url: url)) }
        } else if let view = webView,
                  view.url?.host != serverURL?.host || view.url?.port != serverURL?.port {
            if let url = serverURL { view.load(URLRequest(url: url)) }
        }
        window?.makeKeyAndOrderFront(nil)
        NSApp.activate(ignoringOtherApps: true)
    }

    private func showOffline() {
        webView?.loadHTMLString("<html><meta charset='utf-8'><body style='font:18px -apple-system;padding:40px'>서버가 꺼져 있어요. 메뉴 막대에서 켜기를 눌러 주세요.</body></html>", baseURL: nil)
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        showOffline()
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        showOffline()
    }

    func webView(_ webView: WKWebView, decidePolicyFor action: WKNavigationAction,
                 decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        if action.shouldPerformDownload {
            decisionHandler(.download)
            return
        }
        if let url = action.request.url,
           (url.scheme == "http" || url.scheme == "https"),
           (url.host != "127.0.0.1" || url.port != 8080 || action.targetFrame == nil) {
            NSWorkspace.shared.open(url)
            decisionHandler(.cancel)
            return
        }
        decisionHandler(.allow)
    }

    func webView(_ webView: WKWebView, decidePolicyFor response: WKNavigationResponse,
                 decisionHandler: @escaping (WKNavigationResponsePolicy) -> Void) {
        decisionHandler(response.canShowMIMEType ? .allow : .download)
    }

    func webView(_ webView: WKWebView, navigationAction: WKNavigationAction, didBecome download: WKDownload) {
        download.delegate = self
    }

    func webView(_ webView: WKWebView, navigationResponse: WKNavigationResponse, didBecome download: WKDownload) {
        download.delegate = self
    }

    func webView(_ webView: WKWebView, createWebViewWith configuration: WKWebViewConfiguration,
                 for navigationAction: WKNavigationAction, windowFeatures: WKWindowFeatures) -> WKWebView? {
        if let url = navigationAction.request.url { NSWorkspace.shared.open(url) }
        return nil
    }

    func webView(_ webView: WKWebView, runOpenPanelWith parameters: WKOpenPanelParameters,
                 initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping ([URL]?) -> Void) {
        let panel = NSOpenPanel()
        panel.allowedContentTypes = [.image]
        panel.allowsMultipleSelection = parameters.allowsMultipleSelection
        panel.canChooseDirectories = parameters.allowsDirectories
        panel.begin { result in completionHandler(result == .OK ? panel.urls : nil) }
    }

    func webView(_ webView: WKWebView, runJavaScriptAlertPanelWithMessage message: String,
                 initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping () -> Void) {
        let alert = NSAlert()
        alert.messageText = message
        alert.addButton(withTitle: "확인")
        alert.runModal()
        completionHandler()
    }

    func webView(_ webView: WKWebView, runJavaScriptConfirmPanelWithMessage message: String,
                 initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping (Bool) -> Void) {
        let alert = NSAlert()
        alert.messageText = message
        alert.addButton(withTitle: "확인")
        alert.addButton(withTitle: "취소")
        completionHandler(alert.runModal() == .alertFirstButtonReturn)
    }

    func download(_ download: WKDownload, decideDestinationUsing response: URLResponse,
                  suggestedFilename: String, completionHandler: @escaping (URL?) -> Void) {
        let directory = FileManager.default.homeDirectoryForCurrentUser.appendingPathComponent("Downloads")
        let safeName = URL(fileURLWithPath: suggestedFilename).lastPathComponent
        let source = URL(fileURLWithPath: safeName)
        let stem = source.deletingPathExtension().lastPathComponent
        let ext = source.pathExtension
        var destination = directory.appendingPathComponent(safeName)
        var index = 1
        while FileManager.default.fileExists(atPath: destination.path) {
            let name = "\(stem) (\(index))" + (ext.isEmpty ? "" : ".\(ext)")
            destination = directory.appendingPathComponent(name)
            index += 1
        }
        downloads[ObjectIdentifier(download)] = destination
        completionHandler(destination)
    }

    func downloadDidFinish(_ download: WKDownload) {
        if let file = downloads.removeValue(forKey: ObjectIdentifier(download)) {
            NSWorkspace.shared.activateFileViewerSelecting([file])
        }
    }

    func download(_ download: WKDownload, didFailWithError error: Error, resumeData: Data?) {
        downloads.removeValue(forKey: ObjectIdentifier(download))
    }
}

// Stores the next-login launch choice in the user's LaunchAgents directory.
final class LoginItem {
    private let file = FileManager.default.homeDirectoryForCurrentUser
        .appendingPathComponent("Library/LaunchAgents/com.aifashion.studio.menubar.plist")

    var enabled: Bool { FileManager.default.fileExists(atPath: file.path) }

    func setEnabled(_ enabled: Bool) {
        if enabled {
            let values: [String: Any] = [
                "Label": "com.aifashion.studio.menubar",
                "ProgramArguments": ["/usr/bin/open", "-a", Bundle.main.bundlePath],
                "RunAtLoad": true
            ]
            do {
                try FileManager.default.createDirectory(at: file.deletingLastPathComponent(),
                                                        withIntermediateDirectories: true)
                let data = try PropertyListSerialization.data(fromPropertyList: values,
                                                              format: .xml, options: 0)
                try data.write(to: file, options: .atomic)
                UserDefaults.standard.set(true, forKey: "autoStartServer")
            } catch { return }
        } else {
            do {
                if self.enabled { try FileManager.default.removeItem(at: file) }
                UserDefaults.standard.set(false, forKey: "autoStartServer")
            } catch { return }
        }
    }
}

// Coordinates menu state with asynchronous health, usage, and process results.
final class StatusMenu: NSObject, NSMenuDelegate {
    private enum State { case on, off, starting, stopping, failed }
    private let server = ServerControl()
    private let usage = UsageReader()
    private let login = LoginItem()
    private let appWindow = AppWindow()
    private let statusItem = NSStatusBar.system.statusItem(withLength: NSStatusItem.squareLength)
    private let menu = NSMenu()
    private let statusLine = NSMenuItem(title: "○ 꺼짐", action: nil, keyEquivalent: "")
    private let usageLine = NSMenuItem(title: "", action: nil, keyEquivalent: "")
    private let openItem = NSMenuItem(title: "앱 열기", action: #selector(openApp), keyEquivalent: "o")
    private let browserItem = NSMenuItem(title: "브라우저로 열기", action: #selector(openBrowser), keyEquivalent: "")
    private let powerItem = NSMenuItem(title: "켜기", action: #selector(togglePower), keyEquivalent: "")
    private let loginItem = NSMenuItem(title: "맥 켜면 자동 시작", action: #selector(toggleLogin), keyEquivalent: "")
    private var state: State = .off
    private var healthTimer: Timer?
    private var usageTimer: Timer?
    private var openWhenReady = false

    override init() {
        super.init()
        menu.delegate = self
        statusLine.isEnabled = false
        usageLine.isEnabled = false
        usageLine.isHidden = true
        for item in [statusLine, usageLine] { menu.addItem(item) }
        menu.addItem(.separator())
        for item in [openItem, browserItem, powerItem] {
            item.target = self
            menu.addItem(item)
        }
        menu.addItem(.separator())
        loginItem.target = self
        menu.addItem(loginItem)
        let logs = NSMenuItem(title: "로그 보기", action: #selector(openLogs), keyEquivalent: "")
        logs.target = self
        menu.addItem(logs)
        menu.addItem(.separator())
        let quit = NSMenuItem(title: "메뉴 앱 끝내기", action: #selector(quitApp), keyEquivalent: "q")
        quit.target = self
        menu.addItem(quit)
        statusItem.menu = menu
        refreshMenu()
        refreshHealth(autoStart: true)
        refreshUsage()
        healthTimer = Timer.scheduledTimer(withTimeInterval: 5, repeats: true) { [weak self] _ in
            self?.refreshHealth()
        }
        usageTimer = Timer.scheduledTimer(withTimeInterval: 60, repeats: true) { [weak self] _ in
            self?.refreshUsage()
        }
    }

    func menuWillOpen(_ menu: NSMenu) {
        refreshUsage()
        loginItem.state = login.enabled ? .on : .off
    }

    private func refreshMenu() {
        switch state {
        case .on: statusLine.title = "● 켜짐"
        case .off: statusLine.title = "○ 꺼짐"
        case .starting: statusLine.title = "켜는 중… (처음엔 몇 분)"
        case .stopping: statusLine.title = "끄는 중…"
        case .failed: statusLine.title = "켜기 실패 — 로그를 확인하세요"
        }
        if server.script == nil { statusLine.title = "프로젝트 폴더를 찾을 수 없어요 (build.sh 다시 실행)" }
        let busy = state == .starting || state == .stopping
        statusItem.button?.image = NSImage(systemSymbolName: busy ? "hourglass" : "tshirt",
                                           accessibilityDescription: "AI Fashion Studio")
        statusItem.button?.image?.isTemplate = true
        statusItem.button?.appearsDisabled = state == .off || state == .failed
        powerItem.title = state == .on ? "끄기" : "켜기"
        powerItem.isEnabled = !busy && server.script != nil
        loginItem.state = login.enabled ? .on : .off
    }

    private func refreshHealth(autoStart: Bool = false) {
        server.checkHealth { [weak self] healthy in
            guard let self = self else { return }
            if self.state == .starting || self.state == .stopping { return }
            self.state = healthy ? .on : .off
            self.refreshMenu()
            if autoStart && !healthy && UserDefaults.standard.bool(forKey: "autoStartServer") {
                self.start()
            }
        }
    }

    private func refreshUsage() {
        usage.read { [weak self] value in
            self?.usageLine.title = value ?? ""
            self?.usageLine.isHidden = value == nil
        }
    }

    private func start() {
        guard server.script != nil, state != .starting, state != .stopping else { return }
        state = .starting
        refreshMenu()
        server.run("start") { [weak self] success in
            guard let self = self else { return }
            self.state = success ? .on : .failed
            self.refreshMenu()
            if success && self.openWhenReady {
                self.openWhenReady = false
                self.appWindow.open()
            }
        }
    }

    @objc private func openApp() {
        if state == .on {
            appWindow.open()
        } else {
            openWhenReady = true
            start()
        }
    }

    @objc private func openBrowser() {
        if let url = serverURL { NSWorkspace.shared.open(url) }
    }

    @objc private func togglePower() {
        if state == .on {
            state = .stopping
            refreshMenu()
            server.run("stop") { [weak self] success in
                self?.state = success ? .off : .on
                self?.refreshMenu()
            }
        } else {
            start()
        }
    }

    @objc private func toggleLogin() {
        login.setEnabled(!login.enabled)
        refreshMenu()
    }

    @objc private func openLogs() {
        let folder = FileManager.default.homeDirectoryForCurrentUser
            .appendingPathComponent("ai-fashion-studio-data/logs")
        let log = folder.appendingPathComponent("app.log")
        if FileManager.default.fileExists(atPath: log.path) {
            NSWorkspace.shared.open([log], withApplicationAt: URL(fileURLWithPath: "/System/Applications/Utilities/Console.app"),
                                    configuration: NSWorkspace.OpenConfiguration())
        } else {
            NSWorkspace.shared.open(folder)
        }
    }

    @objc private func quitApp() { NSApp.terminate(nil) }
}

// Rejects duplicate instances before they can create a second status item.
final class AppDelegate: NSObject, NSApplicationDelegate {
    private var statusMenu: StatusMenu?

    func applicationDidFinishLaunching(_ notification: Notification) {
        if let identifier = Bundle.main.bundleIdentifier,
           NSRunningApplication.runningApplications(withBundleIdentifier: identifier)
            .contains(where: { $0.processIdentifier != ProcessInfo.processInfo.processIdentifier }) {
            NSApp.terminate(nil)
            return
        }
        installMainMenu()
        statusMenu = StatusMenu()
    }

    private func installMainMenu() {
        // WebKit text fields need a responder-chain menu even in an agent app.
        let mainMenu = NSMenu()
        let appItem = NSMenuItem()
        let appMenu = NSMenu()
        appMenu.addItem(NSMenuItem(title: "창 닫기", action: #selector(NSWindow.performClose(_:)), keyEquivalent: "w"))
        appItem.submenu = appMenu
        mainMenu.addItem(appItem)

        let editItem = NSMenuItem()
        let editMenu = NSMenu(title: "편집")
        editMenu.addItem(NSMenuItem(title: "실행 취소", action: Selector(("undo:")), keyEquivalent: "z"))
        let redo = NSMenuItem(title: "다시 실행", action: Selector(("redo:")), keyEquivalent: "z")
        redo.keyEquivalentModifierMask = [.command, .shift]
        editMenu.addItem(redo)
        editMenu.addItem(.separator())
        editMenu.addItem(NSMenuItem(title: "오려두기", action: #selector(NSText.cut(_:)), keyEquivalent: "x"))
        editMenu.addItem(NSMenuItem(title: "복사", action: #selector(NSText.copy(_:)), keyEquivalent: "c"))
        editMenu.addItem(NSMenuItem(title: "붙여넣기", action: #selector(NSText.paste(_:)), keyEquivalent: "v"))
        editMenu.addItem(NSMenuItem(title: "모두 선택", action: #selector(NSText.selectAll(_:)), keyEquivalent: "a"))
        editItem.submenu = editMenu
        mainMenu.addItem(editItem)
        NSApp.mainMenu = mainMenu
    }
}

let app = NSApplication.shared
let delegate = AppDelegate()
app.delegate = delegate
app.run()
