import CryptoKit
import Foundation
import FumihaKit
import UIKit

/// The profile photo and the draft a pick writes first, in the app's own Application Support.
/// The folder's URL changes between installs, so the profile stores only the file name.
enum ProfilePhotoStore {
    static let fileName = "photo.jpg"
    static let draftName = "photo.draft.jpg"

    static var directory: URL {
        URL.applicationSupportDirectory.appending(path: "profile", directoryHint: .isDirectory)
    }

    static var photoURL: URL { directory.appending(path: fileName) }
    static var draftURL: URL { directory.appending(path: draftName) }
}

/// Squares a picked image in the middle, shrinks it and writes it as a JPEG. Drawing the image
/// honours its own orientation, so a sideways camera photo comes out upright.
enum ProfilePhotoProcessor {
    static let outputSide: CGFloat = 512
    static let quality: CGFloat = 0.85

    static func square(_ image: UIImage, side: CGFloat = ProfilePhotoProcessor.outputSide) -> UIImage {
        let format = UIGraphicsImageRendererFormat.default()
        format.scale = 1
        format.opaque = true
        let renderer = UIGraphicsImageRenderer(size: CGSize(width: side, height: side), format: format)
        return renderer.image { context in
            UIColor.white.setFill()
            context.fill(CGRect(x: 0, y: 0, width: side, height: side))
            // Drawing larger than the square and letting it clip keeps the middle of the image.
            let width = max(image.size.width, 1)
            let height = max(image.size.height, 1)
            let scale = max(side / width, side / height)
            let drawn = CGSize(width: width * scale, height: height * scale)
            image.draw(in: CGRect(
                x: (side - drawn.width) / 2,
                y: (side - drawn.height) / 2,
                width: drawn.width,
                height: drawn.height
            ))
        }
    }

    static func write(_ image: UIImage, to url: URL, side: CGFloat = ProfilePhotoProcessor.outputSide) -> Bool {
        let squared = square(image, side: side)
        guard let data = squared.jpegData(compressionQuality: quality) else { return false }
        do {
            try FileManager.default.createDirectory(
                at: url.deletingLastPathComponent(),
                withIntermediateDirectories: true
            )
            // An atomic write replaces the old draft only once the new file is complete.
            try data.write(to: url, options: .atomic)
            return true
        } catch {
            return false
        }
    }
}

/// A profile as a sync brought it, in plain Swift values so it can cross between threads. The
/// photo is base64, one copy of the 512x512 JPEG; `photoHash` is what says it is the same photo.
struct SyncedProfile: Sendable, Equatable {
    let name: String
    let bio: String
    let genres: [String]
    let current: String
    let accent: String
    let photoHash: String
    let photo: String
    let updatedAt: Int64
    /// Nil only for a file written before removal was stated; false means no photo was ever saved.
    let photoRemoved: Bool?

    init(_ profile: SyncProfile) {
        name = profile.name
        bio = profile.bio
        genres = profile.genres
        current = profile.current
        accent = profile.accent
        photoHash = profile.photoHash
        photo = profile.photo
        updatedAt = profile.updatedAt
        photoRemoved = profile.photoRemoved?.boolValue
    }

    init(
        name: String, bio: String, genres: [String], current: String, accent: String,
        photoHash: String, photo: String, updatedAt: Int64, photoRemoved: Bool? = false
    ) {
        self.name = name
        self.bio = bio
        self.genres = genres
        self.current = current
        self.accent = accent
        self.photoHash = photoHash
        self.photo = photo
        self.updatedAt = updatedAt
        self.photoRemoved = photoRemoved
    }

    /// The same profile for the shared sync model.
    var kotlin: SyncProfile {
        SyncProfile(
            name: name, bio: bio, genres: genres, current: current, accent: accent,
            photoHash: photoHash, photo: photo, updatedAt: updatedAt,
            photoRemoved: photoRemoved.map { KotlinBoolean(bool: $0) }
        )
    }
}

/// The photo's SHA-256 in lower-case hex; Android writes the same, so the two can compare.
func profilePhotoHash(_ data: Data) -> String {
    SHA256.hash(data: data).map { String(format: "%02x", $0) }.joined()
}

/// Puts the photo a sync brought in the profile folder as photo.jpg in one step, unless the file
/// already holds those bytes. Returns the name and revision the profile should now hold: the
/// same revision when the saved photo was already this one, one higher when it was written, and
/// an empty name with revision 0 when the other device removed it. Nil when the photo could not
/// be read or written, so the profile is left as it was.
func applySyncedProfilePhoto(
    _ profile: SyncedProfile,
    currentName: String,
    currentRev: Int32,
    directory: URL = ProfilePhotoStore.directory
) -> (photo: String, rev: Int32)? {
    let manager = FileManager.default
    let target = directory.appending(path: ProfilePhotoStore.fileName)
    if profile.photo.isEmpty {
        try? manager.removeItem(at: target)
        try? manager.removeItem(at: directory.appending(path: ProfilePhotoStore.draftName))
        return ("", 0)
    }
    guard let data = Data(base64Encoded: profile.photo), !data.isEmpty else { return nil }
    let wanted = profile.photoHash.isEmpty ? profilePhotoHash(data) : profile.photoHash
    let present = (try? Data(contentsOf: target)).map(profilePhotoHash)
    if present == wanted {
        return (currentName.isEmpty ? ProfilePhotoStore.fileName : currentName, currentRev)
    }
    do {
        try manager.createDirectory(at: directory, withIntermediateDirectories: true)
        // An atomic write leaves the old photo in place if the new one cannot be written whole.
        try data.write(to: target, options: .atomic)
    } catch {
        return nil
    }
    return (ProfilePhotoStore.fileName, currentRev + 1)
}
