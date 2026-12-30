import AVFoundation
import FumihaKit
import ImageIO
import MediaPlayer
import NaturalLanguage
import os
import UIKit
#if canImport(FoundationModels)
import FoundationModels
#endif

/// One sentence at a time. A page is fetched only when speech reaches it.
/// Uses Apple Intelligence (`FoundationModels`) to prepare natural spoken sentences when available,
/// and falls back to the system's assistive and neural `AVSpeechSynthesizer` voices, sentence by sentence.
@MainActor
final class BookSpeaker: NSObject, AVSpeechSynthesizerDelegate {
    private static let log = Logger(
        subsystem: Bundle.main.bundleIdentifier ?? "io.github.zaryob.fumiha",
        category: "Speech"
    )
    /// Milliseconds since boot, so the gaps between log lines are plain numbers to subtract.
    private static func logTime() -> String {
        String(format: "%.3f", Double(DispatchTime.now().uptimeNanoseconds) / 1_000_000)
    }

    /// The pauses the voice takes around a sentence, short enough that reading stays continuous.
    private static let pauseBeforeSentence: TimeInterval = 0
    private static let pauseAfterSentence: TimeInterval = 0.06
    private static let pauseAfterParagraph: TimeInterval = 0.2

    private let synthesizer = AVSpeechSynthesizer()
    private var utterance: AVSpeechUtterance?
    private var pending: Task<Void, Never>?
    private var prepareTask: Task<Void, Never>?
    private var prefetchTasks: [Int: Task<Void, Never>] = [:]
    private var timer: Task<Void, Never>?
    private var source: (any BookTextReading)?
    private var page = 0
    private var pages = 0
    private var title = ""
    private var words = PageWords(embedded: "")
    private var sentences: [NSRange] = []
    private var index = 0
    private var detectedLanguage = Locale.preferredLanguages.first ?? "en-US"
    private var preparedSentences: [Int: String] = [:]
    private var preparedPage: (number: Int, result: PageWords)?
    private var preparedPageTask: Task<Void, Never>?
    private var preparedPageToken = 0
    private var readingBackwards = false
    private var playbackToken = 0
    private var voice: AVSpeechSynthesisVoice?
    private var fallback: AVSpeechSynthesisVoice?
    private var canRetry = false
    private let defaults: UserDefaults
    private let customIntelligencePreparer: (@Sendable (String, String) async -> String?)?
    /// Whether the on-device model can read the book aloud in a language. It is asked once: the answer
    /// does not change while the voice speaks, and asking it for every sentence cost the page its smoothness.
    private var readiness: [String: Bool] = [:]
    /// One session for the whole reading, made once per language: a session made for every sentence
    /// was slow enough to be felt, and the voice went on over a page that could not keep up with it.
    /// It is held as a plain object so that the voice still builds where the model is not there.
    private var languageSession: AnyObject?
    private var sessionLanguage = ""
    private let samplePlayer = SampleVoicePlayer()
    var spokenNames: [String: String] = [:]
    var currentLanguage: String { detectedLanguage }
    var voiceName: String { voice?.name ?? "" }
    private var commands: [(MPRemoteCommand, Any)] = []
    private var sessionActive = false
    /// The cover the lock screen and Control Center show, and where the bytes for it come from.
    struct ArtworkSource: Sendable {
        let key: String
        let load: @Sendable () async -> Data?
    }
    private var artworkSource: ArtworkSource?
    private var artwork: MPMediaItemArtwork?
    private var artworkTask: Task<Void, Never>?
    private(set) var paused = false
    /// Whether the system, not the person, paused the reading; only such a pause may resume itself.
    private var interruptedBySystem = false
    private(set) var sleepMinutes = 0
    /// How loud the next sentence is, for the sleep timer's fade.
    var volume: Float = 1
    private(set) var speed = 1.0
    private(set) var voiceID: String
    var active: Bool { source != nil }
    var waiting: Bool { pending != nil }
    var changed: () -> Void = {}
    var focus: (Int, PageWords, NSRange?) -> Void = { _, _, _ in }
    var failed: (String) -> Void = { _ in }
    /// The voice has gone on past the last words of the book.
    var readToEnd: () -> Void = {}

    init(
        defaults: UserDefaults = .standard,
        intelligencePreparer: (@Sendable (String, String) async -> String?)? = nil
    ) {
        self.defaults = defaults
        self.customIntelligencePreparer = intelligencePreparer
        voiceID = defaults.string(forKey: "speech.voice") ?? "device"
        super.init()
        synthesizer.delegate = self
        let saved = defaults.double(forKey: "speech.speed")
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

    func start(source: any BookTextReading, page: Int, pages: Int, title: String,
               from selection: StartPosition? = nil, artwork: ArtworkSource? = nil) {
        stop()
        self.source = source
        self.pages = pages
        self.title = title
        useArtwork(artwork)
        load(page, from: selection)
    }

    func stop() {
        guard active else { return }
        source = nil
        cancelSentence()
        preparedPage = nil
        preparedPageTask?.cancel()
        preparedPageTask = nil
        timer?.cancel()
        sleepMinutes = 0
        paused = false
        // The model is let go with the reading; it is loaded again when the voice next starts.
        languageSession = nil
        sessionLanguage = ""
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
        playbackToken &+= 1
        pending?.cancel()
        pending = nil
        prepareTask?.cancel()
        prepareTask = nil
        for task in prefetchTasks.values { task.cancel() }
        prefetchTasks.removeAll()
        preparedPage = nil
        preparedPageTask?.cancel()
        preparedPageTask = nil
        preparedPageToken &+= 1
        utterance = nil
        synthesizer.stopSpeaking(at: .immediate)
    }

    private func load(_ number: Int, backwards: Bool = false, from selection: StartPosition? = nil) {
        guard let source else { return }
        Self.log.debug("load page \(number) t=\(Self.logTime(), privacy: .public)")
        // The page prefetched while the last sentences were spoken survives the cancel below.
        let cachedPage = preparedPage
        cancelSentence()
        readingBackwards = backwards
        preparedSentences.removeAll(keepingCapacity: false)
        sentences = []
        page = number
        pending = Task {
            var target = number
            do {
                while (1...pages).contains(target) {
                    let result: PageWords
                    if let cachedPage, cachedPage.number == target {
                        result = cachedPage.result
                    } else {
                        result = try await source.read(target)
                    }
                    try Task.checkCancellation()
                    let parts = Self.sentences(in: result.text, joinWrappedLines: source is PDFTextSource)
                    if !parts.isEmpty {
                        page = target
                        words = result
                        sentences = parts
                        Self.log.debug("page \(target) ready t=\(Self.logTime(), privacy: .public)")
                        index = backwards ? parts.count - 1 : 0
                        if target == number, let selection, let start = selection.location(in: result.text),
                           let i = parts.firstIndex(where: { NSMaxRange($0) > start }) {
                            index = i
                            let origin = max(start, parts[i].location)
                            sentences[i] = NSRange(location: origin, length: NSMaxRange(parts[i]) - origin)
                        }
                        chooseVoice(for: result.text)
                        pending = nil
                        play()
                        return
                    }
                    target += backwards ? -1 : 1
                }
                let atEnd = sessionActive && !backwards
                if !sessionActive { failed(String(localized: "No readable text was found.")) }
                stop()
                if atEnd { readToEnd() }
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
        playbackToken &+= 1
        prepareTask?.cancel()
        prepareTask = nil
        utterance = nil
        synthesizer.stopSpeaking(at: .immediate)
    }

    func setSpeed(_ value: Double) {
        guard value.isFinite else { return }
        speed = (min(3, max(0.5, value)) * 10).rounded() / 10
        defaults.set(speed, forKey: "speech.speed")
        restartSentence()
    }

    func setVoice(_ id: String) {
        voiceID = id
        defaults.set(id, forKey: "speech.voice")
        chooseVoice(for: words.text)
        restartSentence()
    }

    func restartCurrentSentence() {
        restartSentence()
    }

    func samplePronunciation(text: String, onFinished: @escaping @MainActor () -> Void) {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else {
            onFinished()
            return
        }
        if active && !paused {
            togglePause()
        }
        let chosenVoice: AVSpeechSynthesisVoice? = {
            if voiceID != "device", let selected = AVSpeechSynthesisVoice(identifier: voiceID) {
                return selected
            }
            if let voice { return voice }
            let lang = detectedLanguage
            return AVSpeechSynthesisVoice(language: lang)
        }()
        let useAssistive = chosenVoice == nil && voiceID == "device"
        let utterance = AVSpeechUtterance(string: trimmed)
        utterance.voice = chosenVoice
        utterance.prefersAssistiveTechnologySettings = useAssistive
        if !useAssistive || abs(speed - 1.0) >= 0.01 {
            utterance.rate = min(AVSpeechUtteranceMaximumSpeechRate, AVSpeechUtteranceDefaultSpeechRate * Float(speed))
        }
        samplePlayer.speak(utterance, onFinished: onFinished)
    }

    private func restartSentence() {
        cancelCurrentUtterance()
        if !waiting { play() }
        changed()
    }

    /// Stops after `minutes`, or with -1 where the chapter ends (the bridge sees the chapter change
    /// and calls `fadeAndStop`). The voice grows quieter before it stops.
    func setSleep(_ minutes: Int) {
        timer?.cancel()
        volume = 1
        sleepMinutes = minutes == -1 ? -1 : max(0, min(60, minutes))
        if sleepMinutes > 0 {
            timer = Task { [weak self, sleepMinutes] in
                try? await Task.sleep(for: .seconds(max(0, sleepMinutes * 60 - 20)))
                if !Task.isCancelled { await self?.fadeAndStop(over: 20) }
            }
        }
        changed()
    }

    /// Lowers the voice step by step over `seconds`, a sentence at a time, then stops.
    func fadeAndStop(over seconds: Double) async {
        let start = volume
        for step in 1...10 {
            volume = start * (1 - Float(step) / 10)
            try? await Task.sleep(for: .seconds(seconds / 10))
            if Task.isCancelled { return }
        }
        stop()
        volume = 1
    }

    private func play() {
        guard active, sentences.indices.contains(index) else { return }
        let range = sentences[index]
        if paused {
            focus(page, words, range)
            changed()
            return
        }
        prefetchNextPageIfNeeded()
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
        let rawText = (words.text as NSString).substring(with: range)
        let cleaned = Self.cleanSpokenSentence(rawText)
        let useIntelligence = customIntelligencePreparer != nil || appleIntelligenceReady(for: detectedLanguage)
        if useIntelligence {
            if let cached = preparedSentences[index] {
                speakPrepared(cached, range: range)
                prefetchNextSentence(after: index)
                return
            }
            // Waiting for the reworded sentence would leave a silence, so the plain one is spoken now
            // and the rewrite is kept for a sentence further on.
            focus(page, words, range)
            speakPrepared(cleaned, range: range)
            prefetchNextSentence(after: index)
            return
        }
        speakPrepared(cleaned, range: range)
    }

    private func speakPrepared(_ spokenText: String, range: NSRange) {
        guard active, !paused, sentences.indices.contains(index) else { return }
        let named = FumihaIosRootKt.applySpokenNames(text: spokenText, languageTag: detectedLanguage, own: spokenNames)
        let sentence = AVSpeechUtterance(string: named)
        let useAssistive = voice == nil && voiceID == "device"
        sentence.voice = voice
        sentence.prefersAssistiveTechnologySettings = useAssistive
        // Leave rate untouched at 1.0x when using system assistive/Siri/Personal voice.
        if !useAssistive || abs(speed - 1.0) >= 0.01 {
            sentence.rate = min(AVSpeechUtteranceMaximumSpeechRate, AVSpeechUtteranceDefaultSpeechRate * Float(speed))
        }
        sentence.volume = volume
        sentence.preUtteranceDelay = index == 0 ? 0 : Self.pauseBeforeSentence
        let next = sentences.indices.contains(index + 1) ? sentences[index + 1].location : words.text.utf16.count
        let gap = NSRange(location: NSMaxRange(range), length: max(0, next - NSMaxRange(range)))
        let paragraphEnd = (words.text as NSString).rangeOfCharacter(from: .newlines, options: [], range: gap).location != NSNotFound
        sentence.postUtteranceDelay = paragraphEnd ? Self.pauseAfterParagraph : Self.pauseAfterSentence
        utterance = sentence
        synthesizer.speak(sentence)
        publish()
    }

    private func prefetchNextSentence(after currentIdx: Int) {
        let language = detectedLanguage
        let pageNum = page
        for ahead in 1...2 {
            let nextIdx = currentIdx + ahead
            guard sentences.indices.contains(nextIdx),
                  preparedSentences[nextIdx] == nil,
                  prefetchTasks[nextIdx] == nil else { continue }
            let nextRange = sentences[nextIdx]
            let raw = (words.text as NSString).substring(with: nextRange)
            let cleaned = Self.cleanSpokenSentence(raw)
            prefetchTasks[nextIdx] = Task { @MainActor [weak self] in
                guard let self else { return }
                let prepared = await self.prepareSpokenSentence(raw, cleaned: cleaned, language: language)
                self.prefetchTasks[nextIdx] = nil
                guard !Task.isCancelled, self.active, self.page == pageNum else { return }
                self.preparedSentences[nextIdx] = prepared
            }
        }
    }

    /// Reads the next page's text while the last sentences of this one are still being spoken,
    /// so the voice does not stop at a page end to wait for it.
    private func prefetchNextPageIfNeeded() {
        guard !readingBackwards, page + 1 <= pages,
              index >= sentences.count - 2,
              preparedPage?.number != page + 1,
              preparedPageTask == nil,
              let source else { return }
        let next = page + 1
        preparedPageToken &+= 1
        let token = preparedPageToken
        preparedPageTask = Task { @MainActor [weak self] in
            let result = try? await source.read(next)
            guard let self, self.preparedPageToken == token else { return }
            self.preparedPageTask = nil
            guard let result, self.active, self.page == next - 1 else { return }
            self.preparedPage = (next, result)
            Self.log.debug("page \(next) ready t=\(Self.logTime(), privacy: .public)")
        }
    }

    nonisolated func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didStart utterance: AVSpeechUtterance) {
        let id = ObjectIdentifier(utterance)
        Task { @MainActor in
            guard let current = self.utterance, ObjectIdentifier(current) == id,
                  self.sentences.indices.contains(self.index) else { return }
            Self.log.debug("start sentence \(self.index) t=\(Self.logTime(), privacy: .public)")
            self.focus(self.page, self.words, self.sentences[self.index])
        }
    }

    nonisolated func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didFinish utterance: AVSpeechUtterance) {
        let id = ObjectIdentifier(utterance)
        Task { @MainActor in
            guard let current = self.utterance, ObjectIdentifier(current) == id else { return }
            Self.log.debug("finish sentence \(self.index) t=\(Self.logTime(), privacy: .public)")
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
            // Intentional pauses, skips, speed changes and stops already retired their utterance.
            if self.canRetry || self.voice != nil {
                self.canRetry = false
                self.voice = self.fallback
                self.fallback = nil
                self.utterance = nil
                self.play()
                return
            }
            self.stop()
        }
    }

    @objc private func interrupted(_ note: Notification) {
        guard let raw = note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt,
              let kind = AVAudioSession.InterruptionType(rawValue: raw) else { return }
        let options = (note.userInfo?[AVAudioSessionInterruptionOptionKey] as? UInt)
            .map { AVAudioSession.InterruptionOptions(rawValue: $0) } ?? []
        switch Self.interruptionOutcome(
            kind: kind, options: options, active: active, paused: paused,
            interruptedBySystem: interruptedBySystem
        ) {
        case .pause:
            // A call or another app takes the sound away. The reading waits, but this is not the
            // person's pause, so only this interruption may start it again.
            interruptedBySystem = true
            togglePause()
        case .resume:
            // The system says the call is over and the reading may go on: it does.
            togglePause()
        case .none:
            break
        }
        // An interruption that ended is answered once; a later pause is the person's own.
        if kind == .ended { interruptedBySystem = false }
    }

    /// What a system interruption means for the reading: wait, go on by itself, or nothing. Going
    /// on needs all three: the interruption paused the reading, the system says it may resume, and
    /// it is still paused. A pause the person made is never undone by the system.
    enum InterruptionOutcome: Equatable {
        case none, pause, resume
    }

    nonisolated static func interruptionOutcome(
        kind: AVAudioSession.InterruptionType,
        options: AVAudioSession.InterruptionOptions,
        active: Bool,
        paused: Bool,
        interruptedBySystem: Bool
    ) -> InterruptionOutcome {
        switch kind {
        case .began:
            return active && !paused ? .pause : .none
        case .ended:
            return interruptedBySystem && options.contains(.shouldResume) && active && paused ? .resume : .none
        @unknown default:
            return .none
        }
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

    /// Loads the new book's cover away from the main thread; the same book keeps the one it has.
    private func useArtwork(_ source: ArtworkSource?) {
        guard source?.key != artworkSource?.key else { return }
        artworkTask?.cancel()
        artworkTask = nil
        artworkSource = source
        artwork = nil
        guard let source else {
            publish()
            return
        }
        artworkTask = Task { @MainActor [weak self] in
            let data = await source.load()
            let title = self?.title ?? ""
            let picture = await Task.detached(priority: .utility) {
                Self.artworkImage(data: data, title: title)
            }.value
            guard let self, !Task.isCancelled, self.artworkSource?.key == source.key,
                  let picture else { return }
            self.artwork = Self.mediaArtwork(picture)
            self.publish()
        }
    }

    /// A UIImage is immutable once it is built here, so it can be handed to the player.
    private struct ArtworkImage: @unchecked Sendable {
        let image: UIImage
    }

    /// The system asks for the picture on a queue of its own. A closure written in a main-actor
    /// method belongs to the main actor and stops the app when it is called there, so it is made here.
    private nonisolated static func mediaArtwork(_ picture: ArtworkImage) -> MPMediaItemArtwork {
        MPMediaItemArtwork(boundsSize: picture.image.size) { _ in picture.image }
    }

    /// Decodes the cover at no more than 600 pixels, or draws the same kind of plain cover
    /// the library shows when the book has none.
    private nonisolated static func artworkImage(data: Data?, title: String) -> ArtworkImage? {
        if let data, let source = CGImageSourceCreateWithData(data as CFData, nil) {
            let options: [CFString: Any] = [
                kCGImageSourceCreateThumbnailFromImageAlways: true,
                kCGImageSourceCreateThumbnailWithTransform: true,
                kCGImageSourceThumbnailMaxPixelSize: 600,
            ]
            if let cover = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary) {
                return ArtworkImage(image: UIImage(cgImage: cover))
            }
        }
        return ArtworkImage(image: generatedArtwork(title: title))
    }

    /// The library's plain cover: paper, an ink frame and spine, and the title set in serif.
    private nonisolated static func generatedArtwork(title: String) -> UIImage {
        let size = CGSize(width: 432, height: 600)
        let paper = UIColor(red: 0.965, green: 0.957, blue: 0.937, alpha: 1)
        let ink = UIColor(red: 0.118, green: 0.114, blue: 0.106, alpha: 1)
        let format = UIGraphicsImageRendererFormat.default()
        format.scale = 1
        format.opaque = true
        return UIGraphicsImageRenderer(size: size, format: format).image { context in
            paper.setFill()
            context.fill(CGRect(origin: .zero, size: size))
            ink.setStroke()
            let frame = UIBezierPath(rect: CGRect(x: 10, y: 10, width: size.width - 20, height: size.height - 20))
            frame.lineWidth = 3
            frame.stroke()
            let spine = UIBezierPath()
            spine.move(to: CGPoint(x: 40, y: 10))
            spine.addLine(to: CGPoint(x: 40, y: size.height - 10))
            spine.lineWidth = 1.5
            ink.withAlphaComponent(0.18).setStroke()
            spine.stroke()
            let paragraph = NSMutableParagraphStyle()
            paragraph.alignment = .center
            let attributes: [NSAttributedString.Key: Any] = [
                .font: UIFont(name: "TimesNewRomanPSMT", size: 38) ?? UIFont.systemFont(ofSize: 38),
                .foregroundColor: ink,
                .paragraphStyle: paragraph,
            ]
            let text = (title.isEmpty ? "Fumiha" : title) as NSString
            let area = text.boundingRect(
                with: CGSize(width: size.width - 130, height: size.height * 0.6),
                options: [.usesLineFragmentOrigin, .usesFontLeading],
                attributes: attributes,
                context: nil
            )
            text.draw(in: CGRect(x: 80, y: (size.height - area.height) / 2,
                                 width: size.width - 130, height: area.height),
                      withAttributes: attributes)
        }
    }

    private func publish() {
        if sessionActive {
            MPNowPlayingInfoCenter.default().nowPlayingInfo = Self.nowPlayingInfo(
                title: title, page: page, pages: pages,
                rate: paused ? 0 : Float(speed), artwork: artwork
            )
        }
        changed()
    }

    /// The lock screen's card: what is read, how far, and the book's cover when there is one.
    nonisolated static func nowPlayingInfo(
        title: String, page: Int, pages: Int, rate: Float, artwork: MPMediaItemArtwork?
    ) -> [String: Any] {
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: title,
            MPMediaItemPropertyAlbumTitle: "\(page) / \(pages)",
            MPNowPlayingInfoPropertyPlaybackRate: rate,
        ]
        if let artwork { info[MPMediaItemPropertyArtwork] = artwork }
        return info
    }

    /// UTF-16 offsets line up with PDFKit selections, including Japanese and supplementary characters.
    nonisolated static func sentences(in original: String, joinWrappedLines: Bool = false) -> [NSRange] {
        // PDFKit and Vision insert line breaks inside sentences. Replace only soft breaks,
        // preserving the original UTF-16 offsets used to paint the matching glyphs.
        var text = original
        if joinWrappedLines {
            let breaks = try! NSRegularExpression(pattern: #"(?<=[\p{L}\p{M}\p{N},;])\h*(\r\n|\r|\n)\h*(?=[\p{Ll}\p{N}])"#)
            let buffer = NSMutableString(string: original)
            for match in breaks.matches(in: original, range: NSRange(location: 0, length: buffer.length)) {
                let newline = match.range(at: 1)
                buffer.replaceCharacters(in: newline, with: String(repeating: " ", count: newline.length))
            }
            text = buffer as String
        }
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

    struct VoiceOption {
        let id: String
        let language: String
        let quality: AVSpeechSynthesisVoiceQuality
    }

    static func isNeuralSiriIdentifier(_ id: String) -> Bool {
        let lower = id.lowercased()
        return lower.contains("gryphon-neural") || lower.contains(".siri.") || lower.contains("_siri_")
    }

    static func qualityRank(id: String, quality: AVSpeechSynthesisVoiceQuality) -> Int {
        if quality == .premium { return 3 }
        if isNeuralSiriIdentifier(id) && quality.rawValue >= AVSpeechSynthesisVoiceQuality.enhanced.rawValue { return 2 }
        if quality == .enhanced { return 1 }
        return 0
    }

    static func voiceDisplayLabel(for voice: AVSpeechSynthesisVoice) -> String {
        let locale = Locale.current.localizedString(forIdentifier: voice.language) ?? voice.language
        let id = voice.identifier.lowercased()
        let displayName: String = {
            if isNeuralSiriIdentifier(id) && (voice.name == "Voice 1" || voice.name == "Voice 2") {
                return "Siri \(voice.name)"
            }
            return voice.name
        }()
        let tag: String? = {
            if isNeuralSiriIdentifier(id) { return "Neural" }
            if voice.quality == .premium { return "Premium" }
            if voice.quality == .enhanced { return "Enhanced" }
            return nil
        }()
        if let tag {
            return "\(locale) · \(displayName) (\(tag))"
        }
        return "\(locale) · \(displayName)"
    }

    /// Prefer the highest-quality installed voice for any language (Premium -> Siri Neural -> Enhanced).
    static func preferredVoice(for language: String, among options: [VoiceOption]) -> String? {
        let requested = Locale.Language(identifier: language)
        let matching = options.filter {
            let candidate = Locale.Language(identifier: $0.language)
            return candidate.languageCode == requested.languageCode && candidate.script == requested.script
        }
        for targetRank in [3, 2, 1] {
            let tier = matching.filter { qualityRank(id: $0.id, quality: $0.quality) == targetRank }
            if let choice = tier.first(where: { Locale.Language(identifier: $0.language).region == requested.region }) ?? tier.first {
                return choice.id
            }
        }
        return nil
    }

    private func chooseVoice(for text: String) {
        canRetry = false
        fallback = nil
        if voiceID != "device", let chosen = AVSpeechSynthesisVoice(identifier: voiceID) {
            voice = chosen
            canRetry = true
            detectedLanguage = chosen.language
            return
        }
        let system = Locale.preferredLanguages.first ?? AVSpeechSynthesisVoice.currentLanguageCode()
        let detected = NLLanguageRecognizer.dominantLanguage(for: String(text.prefix(2000)))?.rawValue ?? system
        let same = Locale.Language(identifier: system).isEquivalent(to: Locale.Language(identifier: detected))
        let language = same ? system : detected
        detectedLanguage = language
        let available = AVSpeechSynthesisVoice.speechVoices().filter {
            !$0.voiceTraits.contains(.isNoveltyVoice) && !$0.voiceTraits.contains(.isPersonalVoice)
        }
        let options = available.map { VoiceOption(id: $0.identifier, language: $0.language, quality: $0.quality) }
        let preferred = Self.preferredVoice(for: language, among: options)
        let standard = available.first {
            $0.quality == .default && Locale.Language(identifier: $0.language).isEquivalent(to: Locale.Language(identifier: language))
        }
        fallback = same ? nil : standard ?? AVSpeechSynthesisVoice(language: language)
        if let preferred, let installed = AVSpeechSynthesisVoice(identifier: preferred) {
            voice = installed
            canRetry = installed.identifier != fallback?.identifier
        } else {
            voice = fallback
        }
    }

    // MARK: - Apple Intelligence & Rule-Based Spoken Text Preparation

    nonisolated static func cleanSpokenSentence(_ raw: String) -> String {
        var text = raw.replacingOccurrences(
            of: #"(\p{L})-\s*(\r\n|\r|\n)\s*(\p{Ll})"#,
            with: "$1$3",
            options: .regularExpression
        )
        text = text.components(separatedBy: .newlines).joined(separator: " ")
        text = text.replacingOccurrences(
            of: #"(\p{Ll}{2,}[.!?…])(\p{Lu})"#,
            with: "$1 $2",
            options: .regularExpression
        )
        return text.split(whereSeparator: { $0.isWhitespace }).joined(separator: " ")
    }

    private func prepareSpokenSentence(_ raw: String, cleaned: String, language: String) async -> String {
        guard !cleaned.isEmpty else { return cleaned }
        let result: String?
        if let customIntelligencePreparer {
            result = await customIntelligencePreparer(cleaned, language)
        } else {
            result = await prepareWithAppleIntelligence(cleaned, language: language)
        }
        guard let candidate = result?.trimmingCharacters(in: .whitespacesAndNewlines),
              Self.isValidSpokenRewrite(candidate, original: cleaned)
        else {
            return cleaned
        }
        return candidate
    }

    nonisolated static func isValidSpokenRewrite(_ candidate: String, original: String) -> Bool {
        guard !candidate.isEmpty else { return false }
        let minLen = max(1, Int(Double(original.count) * 0.4))
        let maxLen = max(original.count + 48, Int(Double(original.count) * 2.2))
        return candidate.count >= minLen && candidate.count <= maxLen
    }

    nonisolated static func isAppleIntelligenceReady(for language: String) -> Bool {
        #if canImport(FoundationModels)
        if #available(iOS 26.0, *) {
            let model = SystemLanguageModel.default
            guard model.availability == .available else { return false }
            let locale = Locale(identifier: language)
            return model.supportsLocale(locale)
        }
        #endif
        return false
    }

    /// Whether the model can speak this language, asked once and remembered.
    private func appleIntelligenceReady(for language: String) -> Bool {
        if let known = readiness[language] { return known }
        let ready = Self.isAppleIntelligenceReady(for: language)
        readiness[language] = ready
        return ready
    }
    /// Rewrites one sentence for the voice on the model this reading has already loaded.
    private func prepareWithAppleIntelligence(_ sentence: String, language: String) async -> String? {
        #if canImport(FoundationModels)
        if #available(iOS 26.0, *) {
            if sessionLanguage != language || !(languageSession is LanguageModelSession) {
                let model = SystemLanguageModel.default
                guard model.availability == .available, model.supportsLocale(Locale(identifier: language)) else {
                    return nil
                }
                languageSession = LanguageModelSession(instructions: """
                    You prepare a single extracted book sentence for natural text-to-speech playback.
                    Keep the exact meaning, names, numbers, and original language (\(language)).
                    Fix split words, PDF line breaks, OCR spacing errors, or awkward punctuation for natural speech.
                    Never add new facts, explanations, quotes, or commentary. Return only the spoken sentence.
                    """)
                sessionLanguage = language
            }
            guard let session = languageSession as? LanguageModelSession else { return nil }
            do {
                let response = try await session.respond(to: sentence)
                return response.content
            } catch {
                // A session that has failed is not kept: the next sentence asks for a fresh one.
                languageSession = nil
                sessionLanguage = ""
                return nil
            }
        }
        #endif
        return nil
    }
}

@MainActor
private final class SampleVoicePlayer: NSObject, AVSpeechSynthesizerDelegate {
    private let synthesizer = AVSpeechSynthesizer()
    private var current: AVSpeechUtterance?
    private var completion: (@MainActor () -> Void)?

    override init() {
        super.init()
        synthesizer.delegate = self
    }

    func speak(_ utterance: AVSpeechUtterance, onFinished: @escaping @MainActor () -> Void) {
        stop()
        current = utterance
        completion = onFinished
        synthesizer.speak(utterance)
    }

    func stop() {
        current = nil
        let previous = completion
        completion = nil
        if synthesizer.isSpeaking {
            synthesizer.stopSpeaking(at: .immediate)
        }
        previous?()
    }

    nonisolated func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didFinish utterance: AVSpeechUtterance) {
        let id = ObjectIdentifier(utterance)
        Task { @MainActor in
            guard let current = self.current, ObjectIdentifier(current) == id else { return }
            self.current = nil
            let done = self.completion
            self.completion = nil
            done?()
        }
    }

    nonisolated func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didCancel utterance: AVSpeechUtterance) {
        let id = ObjectIdentifier(utterance)
        Task { @MainActor in
            guard let current = self.current, ObjectIdentifier(current) == id else { return }
            self.current = nil
            let done = self.completion
            self.completion = nil
            done?()
        }
    }
}
