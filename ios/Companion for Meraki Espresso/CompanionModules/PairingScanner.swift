import SwiftUI
@preconcurrency import AVFoundation

struct PairingScanner: UIViewControllerRepresentable {
    let finish: (String?) -> Void
    func makeUIViewController(context: Context) -> ScannerController {
        let controller = ScannerController()
        controller.finish = finish
        return controller
    }
    func updateUIViewController(_ controller: ScannerController, context: Context) {}
    static func dismantleUIViewController(_ controller: ScannerController, coordinator: ()) {
        controller.stop()
    }
}

private final class CaptureWorker: @unchecked Sendable {
    let session = AVCaptureSession()
    private let queue = DispatchQueue(label: "Companion.Camera")
    func start() { queue.async { self.session.startRunning() } }
    func stop() { queue.async { if self.session.isRunning { self.session.stopRunning() } } }
}

final class ScannerController: UIViewController, AVCaptureMetadataOutputObjectsDelegate {
    var finish: ((String?) -> Void)?
    private let worker = CaptureWorker()
    private var preview: AVCaptureVideoPreviewLayer?
    private let hint = UILabel()
    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black
        let cancel = UIButton(type: .system)
        cancel.setTitle("Cancel", for: .normal)
        cancel.tintColor = .white
        cancel.titleLabel?.font = .preferredFont(forTextStyle: .headline)
        cancel.backgroundColor = .black.withAlphaComponent(0.75)
        cancel.layer.cornerRadius = 12
        cancel.addTarget(self, action: #selector(close), for: .touchUpInside)
        hint.text = "Point the camera at a Companion pairing QR code."
        hint.textAlignment = .center
        hint.font = .preferredFont(forTextStyle: .body)
        hint.textColor = .white
        hint.backgroundColor = .black.withAlphaComponent(0.75)
        hint.numberOfLines = 0
        for item in [hint,cancel] { item.translatesAutoresizingMaskIntoConstraints = false; view.addSubview(item) }
        let guide = view.safeAreaLayoutGuide
        NSLayoutConstraint.activate([
            cancel.topAnchor.constraint(equalTo: guide.topAnchor, constant: 12),
            cancel.trailingAnchor.constraint(equalTo: guide.trailingAnchor, constant: -16),
            cancel.heightAnchor.constraint(greaterThanOrEqualToConstant: 44),
            cancel.widthAnchor.constraint(greaterThanOrEqualToConstant: 92),
            hint.leadingAnchor.constraint(equalTo: guide.leadingAnchor, constant: 18),
            hint.trailingAnchor.constraint(equalTo: guide.trailingAnchor, constant: -18),
            hint.bottomAnchor.constraint(equalTo: guide.bottomAnchor, constant: -28)
        ])
        AVCaptureDevice.requestAccess(for: .video) { [weak self] granted in
            Task { @MainActor in self?.configure(granted) }
        }
    }
    private func configure(_ granted: Bool) {
        guard finish != nil else { return }
        guard granted else {
            hint.text = "Allow camera access in Settings or cancel and choose a pairing file."
            return
        }
        let session = worker.session
        let output = AVCaptureMetadataOutput()
        guard let camera = AVCaptureDevice.default(for: .video),
              let input = try? AVCaptureDeviceInput(device: camera), session.canAddInput(input) else {
            hint.text = "Camera unavailable. Cancel and choose a pairing file."
            return
        }
        session.addInput(input)
        guard session.canAddOutput(output) else { hint.text = "Cannot scan. Use a pairing file."; return }
        session.addOutput(output)
        guard output.availableMetadataObjectTypes.contains(.qr) else { hint.text = "Cannot scan. Use a pairing file."; return }
        output.setMetadataObjectsDelegate(self, queue: .main)
        output.metadataObjectTypes = [.qr]
        let layer = AVCaptureVideoPreviewLayer(session: session)
        layer.videoGravity = .resizeAspectFill
        view.layer.insertSublayer(layer, at: 0)
        preview = layer
        view.setNeedsLayout()
        worker.start()
    }
    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        preview?.frame = view.bounds
        if let orientation = view.window?.windowScene?.interfaceOrientation,
           let value = AVCaptureVideoOrientation(rawValue: orientation.rawValue),
           preview?.connection?.isVideoOrientationSupported == true {
            preview?.connection?.videoOrientation = value
        }
    }
    func metadataOutput(_ output: AVCaptureMetadataOutput, didOutput objects: [AVMetadataObject],
                        from connection: AVCaptureConnection) {
        guard let value = (objects.first as? AVMetadataMachineReadableCodeObject)?.stringValue else { return }
        let callback = finish
        stop()
        callback?(value)
    }
    @objc private func close() {
        let callback = finish
        stop()
        callback?(nil)
    }
    func stop() { finish = nil; worker.stop() }
}
