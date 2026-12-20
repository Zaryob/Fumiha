import Foundation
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
