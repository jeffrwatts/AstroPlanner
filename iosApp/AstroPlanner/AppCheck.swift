import FirebaseAppCheck
import FirebaseCore
import Shared

/// Firebase App Check for calls to AstroPlanner's backend (ADR 0025), given to :shared as
/// `IosAppCheckTokens`. Release builds attest with Apple's App Attest; debug builds (simulators
/// can't attest) use App Check's debug provider, whose token is printed to the console on first
/// use and must be registered in the Firebase console to be accepted.
final class FirebaseAppCheckTokens: IosAppCheckTokens {
    /// Configures Firebase when the app carries `GoogleService-Info.plist` (the TestFlight release
    /// adds it from CI's secrets), and returns nil otherwise, as in local and CI builds.
    static func configure() -> FirebaseAppCheckTokens? {
        guard Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") != nil else { return nil }
        // The provider must be chosen before Firebase is configured.
        #if DEBUG
        AppCheck.setAppCheckProviderFactory(AppCheckDebugProviderFactory())
        #else
        AppCheck.setAppCheckProviderFactory(AppAttestProviderFactory())
        #endif
        FirebaseApp.configure()
        // As on Android: a token is fetched when a lookup needs one, not refreshed in the background.
        AppCheck.appCheck().isTokenAutoRefreshEnabled = false
        return FirebaseAppCheckTokens()
    }

    func fetchToken(onResult: @escaping (String?, String?, String?) -> Void) {
        // Firebase caches the token until shortly before it expires, so most calls return at once.
        AppCheck.appCheck().token(forcingRefresh: false) { token, error in
            if let token {
                onResult(token.token, nil, nil)
            } else {
                // The domain and code say which step failed (App Attest, or Firebase's exchange).
                let nsError = error.map { $0 as NSError }
                onResult(nil, nsError.map { "\($0.domain) \($0.code)" }, nsError?.localizedDescription)
            }
        }
    }
}

/// App Attest, Apple's attestation of a genuine app on a genuine device (iOS 14 and later).
private final class AppAttestProviderFactory: NSObject, AppCheckProviderFactory {
    func createProvider(with app: FirebaseApp) -> AppCheckProvider? {
        AppAttestProvider(app: app)
    }
}
