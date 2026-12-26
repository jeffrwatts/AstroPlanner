import SwiftUI
import UIKit
import Shared

/// Loads images for the app, as Coil does on Android: every request names the app (so image
/// services can see who is asking), and responses are kept in a disk cache sized like Coil's
/// default (250 MB), plus decoded images in memory. A failed URL is not remembered, so the next
/// view tries again (a survey picture may have been made since). URLCache stores error answers too,
/// and this policy would replay them however old, so any stored answer but a 200 is removed.
final class ImageLoader: @unchecked Sendable {
    static let shared = ImageLoader()

    private let session: URLSession
    private let cache = URLCache(memoryCapacity: 32 * 1024 * 1024, diskCapacity: 250 * 1024 * 1024)
    private let memory = NSCache<NSURL, UIImage>()

    private init() {
        let configuration = URLSessionConfiguration.default
        configuration.urlCache = cache
        configuration.requestCachePolicy = .returnCacheDataElseLoad
        // A 3000-pixel survey image is a few megabytes: room for a slow connection.
        configuration.timeoutIntervalForRequest = 60
        configuration.httpAdditionalHeaders = ["User-Agent": SkyImageSourceKt.SKY_IMAGE_USER_AGENT]
        session = URLSession(configuration: configuration)
        memory.totalCostLimit = 128 * 1024 * 1024
    }

    func cached(_ url: URL) -> UIImage? { memory.object(forKey: url as NSURL) }

    /// The image at [url]; nil if it doesn't load.
    func image(_ url: URL) async -> UIImage? {
        if let image = cached(url) { return image }
        return await load(url)
    }

    /// The image at [url], tried again on the shared backoff schedule (ADR 0033) until it loads or
    /// the calling task is cancelled, which SwiftUI does when the view goes away.
    func imageWhenReady(_ url: URL) async -> UIImage? {
        var retry: Int32 = 0
        while !Task.isCancelled {
            if let image = await image(url) { return image }
            try? await Task.sleep(for: .milliseconds(RetryWithBackoffKt.pendingRetryDelayMillis(retry: retry)))
            retry += 1
        }
        return nil
    }

    private func load(_ url: URL) async -> UIImage? {
        let request = URLRequest(url: url)
        // An error answer stored earlier (by this version or one before it) would be replayed.
        if let stored = cache.cachedResponse(for: request), (stored.response as? HTTPURLResponse)?.statusCode != 200 {
            cache.removeCachedResponse(for: request)
        }
        guard let (data, response) = try? await session.data(for: request) else { return nil }
        guard (response as? HTTPURLResponse)?.statusCode == 200, let image = UIImage(data: data) else {
            cache.removeCachedResponse(for: request)
            return nil
        }
        let decoded = image.preparingForDisplay() ?? image
        memory.setObject(decoded, forKey: url as NSURL, cost: Int(decoded.size.width * decoded.size.height * decoded.scale * decoded.scale * 4))
        return decoded
    }
}

/// An image from [url], showing [placeholder] while it loads and if it fails. With [retry], a
/// failed image is tried again while the view shows (a survey picture may not be made yet).
struct RemoteImage<Placeholder: View>: View {
    let url: String?
    var retry = false
    var contentMode: ContentMode = .fill
    var onLoaded: (UIImage) -> Void = { _ in }
    @ViewBuilder let placeholder: () -> Placeholder

    @State private var image: UIImage?

    var body: some View {
        Group {
            if let image {
                Image(uiImage: image).resizable().aspectRatio(contentMode: contentMode)
            } else {
                placeholder()
            }
        }
        .task(id: "\(url ?? "")#\(retry)") {
            guard let url, let address = URL(string: url) else { image = nil; return }
            image = ImageLoader.shared.cached(address)
            if image == nil {
                image = retry ? await ImageLoader.shared.imageWhenReady(address) : await ImageLoader.shared.image(address)
            }
            if let image { onLoaded(image) }
        }
    }
}
