import AVFoundation
import MediaPlayer
import NaturalLanguage

/// One sentence at a time, like Sift. A page is fetched only when speech reaches it.
@MainActor
final class BookSpeaker: NSObject, AVSpeechSynthesizerDelegate {
    private let synthesizer = AVSpeechSynthesizer()
    private var utterance: AVSpeechUtterance?
    private var pending: Task<Void, Never>?
    private var timer: Task<Void, Never>?
    private var source: (any BookTextReading)?
    private var page = 0
    private var pages = 0
    private var title = ""
    private var words = PageWords(embedded: "")
    private var sentences: [NSRange] = []
    private var index = 0
    private var voice: AVSpeechSynthesisVoice?
    private var commands: [(MPRemoteCommand, Any)] = []
    private var sessionActive = false
    private(set) var paused = false
    private(set) var sleepMinutes = 0
    private(set) var speed = 1.0
    private(set) var voiceID = UserDefaults.standard.string(forKey: "speech.voice") ?? "device"
    var active: Bool { source != nil }
    var waiting: Bool { pending != nil }
    var changed: () -> Void = {}
    var focus: (Int, PageWords, NSRange?) -> Void = { _, _, _ in }
    var failed: (String) -> Void = { _ in }

    override init() {
        super.init()
        synthesizer.delegate = self
        let saved = UserDefaults.standard.double(forKey: "speech.speed")
        if (0.5...3).contains(saved) { speed = saved }
        NotificationCenter.default.addObserver(self, selector: #selector(interrupted),
            name: AVAudioSession.interruptionNotification, object: nil)
    }

    struct StartPosition: Sendable {
        let quote: String
        let offset: Int?

        // PDFKit uses the untrimmed page, WebKit counts DOM text, and Vision uses its cached lines.
        // Resolve the closest occurrence in the text the synthesizer actually receives.
        func location(in text: String) -> Int? {
            let raw = text as NSString
            let phrase = quote.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !phrase.isEmpty else { return nil }
            let hint = min(raw.length, max(0, offset ?? 0))
            var start = 0
            var nearest: Int?
            while start < raw.length {
                let result = raw.range(of: phrase, options: [], range: NSRange(location: start, length: raw.length - start))
                if result.location == NSNotFound { break }
                if let nearest, abs(nearest - hint) <= abs(result.location - hint) { break }
                nearest = result.location
                if result.location >= hint { break }
                start = NSMaxRange(result)
            }
            return nearest
        }
    }

    func start(source: any BookTextReading, page: Int, pages: Int, title: String, from selection: StartPosition? = nil) {
        stop()
        self.source = source
        self.pages = pages
        self.title = title
        load(page, from: selection)
    }

    func stop() {
        guard active else { return }
        source = nil
        cancelSentence()
        timer?.cancel()
        sleepMinutes = 0
        paused = false
        focus(page, words, nil)
        words = PageWords(embedded: "")
        sentences = []
        for (command, target) in commands { command.removeTarget(target) }
        commands.removeAll()
        if sessionActive {
            MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
            try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
            sessionActive = false
        }
        changed()
    }

    private func cancelSentence() {
        pending?.cancel()
        pending = nil
        utterance = nil
        synthesizer.stopSpeaking(at: .immediate)
    }

    private func load(_ number: Int, backwards: Bool = false, from selection: StartPosition? = nil) {
        guard let source else { return }
        cancelSentence()
        sentences = []
        page = number
        pending = Task {
            var target = number
            do {
                while (1...pages).contains(target) {
                    let result = try await source.read(target)
                    try Task.checkCancellation()
                    let parts = Self.sentences(in: result.text)
                    if !parts.isEmpty {
                        page = target
                        words = result
                        sentences = parts
                        index = backwards ? parts.count - 1 : 0
                        if target == number, let selection, let start = selection.location(in: result.text),
                           let i = parts.firstIndex(where: { NSMaxRange($0) > start }) {
                            index = i
                            let origin = max(start, parts[i].location)
                            sentences[i] = NSRange(location: origin, length: NSMaxRange(parts[i]) - origin)
                        }
                        voice = selectedVoice(for: result.text)
                        pending = nil
                        play()
                        return
                    }
                    target += backwards ? -1 : 1
                }
                if !sessionActive { failed(String(localized: "No readable text was found.")) }
                stop()
            } catch {
                guard !Task.isCancelled else { return }
                stop()
                failed(error.localizedDescription)
            }
        }
        changed()
    }

    func move(to number: Int) {
        if active && number != page { load(number) }
    }

    func skip(_ delta: Int) {
        guard active, !sentences.isEmpty else { return }
        let target = index + delta
        if target < 0 && page > 1 { load(page - 1, backwards: true) }
        else if target >= sentences.count { load(page + 1) }
        else {
            cancelSentence()
            index = max(0, target)
            play()
        }
    }

    func togglePause() {
        guard active else { return }
        paused.toggle()
        if paused {
            if !synthesizer.pauseSpeaking(at: .word) { cancelCurrentUtterance() }
        } else if utterance == nil || !synthesizer.continueSpeaking() {
            cancelCurrentUtterance()
            play()
        }
        publish()
    }

    private func cancelCurrentUtterance() {
        utterance = nil
        synthesizer.stopSpeaking(at: .immediate)
    }

    func setSpeed(_ value: Double) {
        guard value.isFinite else { return }
        speed = (min(3, max(0.5, value)) * 10).rounded() / 10
        UserDefaults.standard.set(speed, forKey: "speech.speed")
        restartSentence()
    }

    func setVoice(_ id: String) {
        voiceID = id
        UserDefaults.standard.set(id, forKey: "speech.voice")
        voice = selectedVoice(for: words.text)
        restartSentence()
    }

    private func restartSentence() {
        cancelCurrentUtterance()
        if !waiting { play() }
        changed()
    }

    func setSleep(_ minutes: Int) {
        timer?.cancel()
        sleepMinutes = max(0, min(60, minutes))
        if sleepMinutes > 0 {
            timer = Task { [weak self, sleepMinutes] in
                try? await Task.sleep(for: .seconds(sleepMinutes * 60))
                if !Task.isCancelled { self?.stop() }
            }
        }
        changed()
    }

    private func play() {
        guard active, sentences.indices.contains(index) else { return }
        let range = sentences[index]
        focus(page, words, range)
        guard !paused else { changed(); return }
        if !sessionActive {
            do {
                let audio = AVAudioSession.sharedInstance()
                try audio.setCategory(.playback, mode: .spokenAudio)
                try audio.setActive(true)
                sessionActive = true
                installCommands()
            } catch {
                stop()
                failed(error.localizedDescription)
                return
            }
        }
        let sentence = AVSpeechUtterance(string: (words.text as NSString).substring(with: range))
        sentence.voice = voice
        sentence.prefersAssistiveTechnologySettings = voiceID == "device" && speed == 1 && voice == nil
        sentence.rate = min(AVSpeechUtteranceMaximumSpeechRate, AVSpeechUtteranceDefaultSpeechRate * Float(speed))
        sentence.postUtteranceDelay = 0.12
        utterance = sentence
        synthesizer.speak(sentence)
        publish()
    }

    nonisolated func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didFinish utterance: AVSpeechUtterance) {
        let id = ObjectIdentifier(utterance)
        Task { @MainActor in
            guard let current = self.utterance, ObjectIdentifier(current) == id else { return }
            self.utterance = nil
            self.index += 1
            if self.index < self.sentences.count { self.play() }
            else { self.load(self.page + 1) }
        }
    }

    nonisolated func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didCancel utterance: AVSpeechUtterance) {
        let id = ObjectIdentifier(utterance)
        Task { @MainActor in
            guard let current = self.utterance, ObjectIdentifier(current) == id else { return }
            self.stop()
        }
    }

    @objc private func interrupted(_ note: Notification) {
        if let kind = note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt,
           kind == AVAudioSession.InterruptionType.began.rawValue, active, !paused { togglePause() }
    }

    private func installCommands() {
        let center = MPRemoteCommandCenter.shared()
        func bind(_ command: MPRemoteCommand, _ run: @escaping @MainActor (BookSpeaker) -> Void) {
            let token = command.addTarget { [weak self] _ in
                Task { @MainActor in if let self, self.active { run(self) } }
                return .success
            }
            commands.append((command, token))
        }
        bind(center.playCommand) { if $0.paused { $0.togglePause() } }
        bind(center.pauseCommand) { if !$0.paused { $0.togglePause() } }
        bind(center.togglePlayPauseCommand) { $0.togglePause() }
        bind(center.nextTrackCommand) { $0.skip(1) }
        bind(center.previousTrackCommand) { $0.skip(-1) }
        bind(center.stopCommand) { $0.stop() }
    }

    private func publish() {
        if sessionActive {
            MPNowPlayingInfoCenter.default().nowPlayingInfo = [
                MPMediaItemPropertyTitle: title,
                MPMediaItemPropertyAlbumTitle: "\(page) / \(pages)",
                MPNowPlayingInfoPropertyPlaybackRate: paused ? 0 : speed,
            ]
        }
        changed()
    }

    /// UTF-16 offsets line up with PDFKit selections, including Japanese and supplementary characters.
    nonisolated static func sentences(in text: String) -> [NSRange] {
        var parts: [NSRange] = []
        text.enumerateSubstrings(in: text.startIndex..., options: [.bySentences, .substringNotRequired]) { _, range, _, _ in
            guard let start = text[range].firstIndex(where: { !$0.isWhitespace }),
                  let end = text[range].lastIndex(where: { !$0.isWhitespace }) else { return }
            parts.append(NSRange(start...end, in: text))
        }
        if parts.isEmpty && !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            parts.append(NSRange(text.startIndex..., in: text))
        }
        return parts
    }

    private func selectedVoice(for text: String) -> AVSpeechSynthesisVoice? {
        if voiceID != "device", let chosen = AVSpeechSynthesisVoice(identifier: voiceID) { return chosen }
        guard let language = NLLanguageRecognizer.dominantLanguage(for: String(text.prefix(2000)))?.rawValue,
              Locale.current.language.languageCode?.identifier != language else { return nil }
        let matching = AVSpeechSynthesisVoice.speechVoices().filter {
            Locale.Language(identifier: $0.language).languageCode?.identifier == language
        }
        return matching.first { $0.quality == .premium } ?? matching.first { $0.quality == .enhanced }
            ?? AVSpeechSynthesisVoice(language: language)
    }
}
