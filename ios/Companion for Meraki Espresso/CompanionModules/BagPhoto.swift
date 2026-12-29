import SwiftUI
import PhotosUI
import ImageIO
import UniformTypeIdentifiers

struct BagThumbnail: View {
    let data: Data?
    var size: CGFloat = 54
    var body: some View {
        ZStack {
            Color.secondary.opacity(0.09)
            if let data = data, let image = UIImage(data: data) {
                Image(uiImage: image).resizable().scaledToFit()
            } else {
                Image(systemName: "bag").font(.title2).foregroundStyle(.secondary)
            }
        }.frame(width: size, height: size * 1.18)
            .clipShape(RoundedRectangle(cornerRadius: 10)).accessibilityHidden(true)
    }
}

struct BagPhotoField: View {
    @Binding var photo: Data?
    var inherited: Data? = nil
    @State private var show = false
    @State private var failed = false
    var body: some View {
        HStack(spacing: 14) {
            BagThumbnail(data: photo ?? inherited, size: 82)
            VStack(alignment: .leading, spacing: 12) {
                if photo == nil && inherited != nil {
                    Text("Using bean photo").font(.caption).foregroundStyle(.secondary)
                }
                Button(photo == nil && inherited == nil ? "Add bag photo" : "Change photo") { show = true }
                if photo != nil {
                    Button(inherited == nil ? "Remove photo" : "Use bean photo", role: .destructive) { photo = nil }
                }
            }.buttonStyle(.borderless)
        }
        .sheet(isPresented: $show) {
            BagPicker { result in
                show = false
                switch result {
                case .success(let data): if let data = data { photo = data }
                case .failure: failed = true
                }
            }.interactiveDismissDisabled()
        }
        .alert("Couldn’t read photo", isPresented: $failed) { Button("OK") {} }
            message: { Text("Choose another photo or download it to this device first.") }
    }
}

// Use the system selection grant only. Decode at thumbnail size and re-encode
// just the rotated pixels, without the original location or camera metadata.
private struct BagPicker: UIViewControllerRepresentable {
    let finish: (Result<Data?, Error>) -> Void
    func makeCoordinator() -> Coordinator { Coordinator(finish) }
    func makeUIViewController(context: Context) -> PHPickerViewController {
        var config = PHPickerConfiguration()
        config.filter = .images
        config.selectionLimit = 1
        let picker = PHPickerViewController(configuration: config)
        picker.delegate = context.coordinator
        return picker
    }
    func updateUIViewController(_ controller: PHPickerViewController, context: Context) {}
    final class Coordinator: NSObject, PHPickerViewControllerDelegate {
        let finish: (Result<Data?, Error>) -> Void
        init(_ finish: @escaping (Result<Data?, Error>) -> Void) { self.finish = finish }
        func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
            guard let provider = results.first?.itemProvider else { finish(.success(nil)); return }
            let spinner = UIActivityIndicatorView(style: .large)
            spinner.center = picker.view.center
            picker.view.addSubview(spinner)
            spinner.startAnimating()
            provider.loadFileRepresentation(forTypeIdentifier: UTType.image.identifier) { url, _ in
                let data = url.flatMap { BagImage.jpeg($0) }
                DispatchQueue.main.async {
                    if let data = data { self.finish(.success(data)) }
                    else { self.finish(.failure(CocoaError(.fileReadCorruptFile))) }
                }
            }
        }
    }
}

enum BagImage {
    nonisolated static func jpeg(_ url: URL) -> Data? {
        let options: [CFString: Any] = [kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true, kCGImageSourceThumbnailMaxPixelSize: 512]
        guard let source = CGImageSourceCreateWithURL(url as CFURL, nil),
              let image = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary)
        else { return nil }
        let data = NSMutableData()
        guard let writer = CGImageDestinationCreateWithData(data, "public.jpeg" as CFString, 1, nil)
        else { return nil }
        CGImageDestinationAddImage(writer, image, [kCGImageDestinationLossyCompressionQuality: 0.78] as CFDictionary)
        guard CGImageDestinationFinalize(writer), data.length <= 250_000 else { return nil }
        return data as Data
    }
}
