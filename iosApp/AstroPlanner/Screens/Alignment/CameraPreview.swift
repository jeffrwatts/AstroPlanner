import AVFoundation
import SwiftUI
import UIKit

/// The back camera's live picture, running while the view is shown. Without a camera (the
/// simulator) or permission it stays black and the guide works without it.
struct CameraPreview: UIViewRepresentable {
    func makeUIView(context: Context) -> PreviewView {
        let view = PreviewView()
        view.start()
        return view
    }

    func updateUIView(_ uiView: PreviewView, context: Context) {}

    static func dismantleUIView(_ uiView: PreviewView, coordinator: ()) {
        uiView.stop()
    }

    final class PreviewView: UIView {
        override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }
        private let session = AVCaptureSession()

        func start() {
            guard let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back),
                  let input = try? AVCaptureDeviceInput(device: device), session.canAddInput(input) else { return }
            session.addInput(input)
            let preview = layer as! AVCaptureVideoPreviewLayer
            preview.session = session
            preview.videoGravity = .resizeAspectFill
            let session = session
            // startRunning blocks while the camera starts, so off the main thread.
            DispatchQueue.global(qos: .userInitiated).async { session.startRunning() }
        }

        func stop() {
            let session = session
            DispatchQueue.global(qos: .userInitiated).async { session.stopRunning() }
        }
    }

    /// The angle the picture spans across a square, portrait preview: the 4:3 stream's short side,
    /// from the format's field of view along its long side. Nil without a back camera.
    static func widthDegrees() -> Double? {
        guard let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back) else { return nil }
        let long = Double(device.activeFormat.videoFieldOfView) * .pi / 180
        guard long > 0 else { return nil }
        return 2 * atan(tan(long / 2) * 3 / 4) * 180 / .pi
    }

    static var authorized: Bool { AVCaptureDevice.authorizationStatus(for: .video) == .authorized }

    /// Asks once; the answer comes back on the main actor.
    static func requestAccess() async -> Bool {
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized: return true
        case .notDetermined: return await AVCaptureDevice.requestAccess(for: .video)
        default: return false
        }
    }
}
