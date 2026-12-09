import ComposeApp
import CryptoKit
import Foundation

/// CryptoKit's ML-KEM-768 for the automation inbox on iOS 26 and later. Before that the inbox seals with P-384 alone.
@available(iOS 26.0, *)
final class CryptoKitMlKem: NSObject, MlKemBridge {
    func generatePrivateKey() -> Data? {
        (try? MLKEM768.PrivateKey())?.seedRepresentation
    }

    func publicKey(privateKey: Data) -> Data? {
        Self.privateKey(privateKey)?.publicKey.rawRepresentation
    }

    func encapsulate(publicKey: Data) -> Data? {
        guard let key = try? MLKEM768.PublicKey(rawRepresentation: publicKey),
              let result = try? key.encapsulate()
        else { return nil }
        return result.encapsulated + result.sharedSecret.withUnsafeBytes { Data($0) }
    }

    func decapsulate(privateKey: Data, ciphertext: Data) -> Data? {
        guard let secret = try? Self.privateKey(privateKey)?.decapsulate(ciphertext) else { return nil }
        return secret.withUnsafeBytes { Data($0) }
    }

    private static func privateKey(_ seed: Data) -> MLKEM768.PrivateKey? {
        try? MLKEM768.PrivateKey(seedRepresentation: seed, publicKey: nil)
    }
}
