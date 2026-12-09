@testable import TandemForActual
import XCTest

final class CryptoKitMlKemTests: XCTestCase {
    func testBothSidesAgreeOnTheSecret() throws {
        guard #available(iOS 26.0, *) else { throw XCTSkip("ML-KEM-768 needs iOS 26.") }
        let kem = CryptoKitMlKem()
        let privateKey = try XCTUnwrap(kem.generatePrivateKey())
        let publicKey = try XCTUnwrap(kem.publicKey(privateKey: privateKey))
        XCTAssertEqual(publicKey.count, 1184)

        let sealed = try XCTUnwrap(kem.encapsulate(publicKey: publicKey))
        XCTAssertEqual(sealed.count, 1088 + 32)
        let ciphertext = Data(sealed.prefix(1088))
        XCTAssertEqual(kem.decapsulate(privateKey: privateKey, ciphertext: ciphertext), Data(sealed.suffix(32)))
    }

    func testMalformedKeysAnswerNil() throws {
        guard #available(iOS 26.0, *) else { throw XCTSkip("ML-KEM-768 needs iOS 26.") }
        let kem = CryptoKitMlKem()
        XCTAssertNil(kem.publicKey(privateKey: Data([1, 2, 3])))
        XCTAssertNil(kem.encapsulate(publicKey: Data([1, 2, 3])))
        XCTAssertNil(kem.decapsulate(privateKey: Data([1, 2, 3]), ciphertext: Data(count: 1088)))
    }
}
