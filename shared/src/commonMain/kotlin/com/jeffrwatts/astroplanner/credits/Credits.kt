package com.jeffrwatts.astroplanner.credits

/**
 * One source the app relies on: what it is, what it gives the app, its licence where it has one,
 * and where to read more.
 */
data class Credit(
    val name: String,
    val provides: String,
    val licence: String? = null,
    val url: String? = null,
)

data class CreditSection(val title: String, val credits: List<Credit>)

/**
 * Everything Tools › Credits shows (#156), in one place for both platforms. The catalog and
 * photometry entries follow the `credits` blocks of the files the app downloads (`catalog.json`,
 * `photometry/v1/index.json`, `campaigns.json`); keep them in step when a source is added there.
 */
val CREDITS: List<CreditSection> = listOf(
    CreditSection(
        "Deep-sky catalog",
        listOf(
            Credit(
                "OpenNGC, by Mattia Verga",
                "Positions, types, sizes and names of NGC, IC and Messier objects",
                "CC BY-SA 4.0",
                "https://github.com/mattiaverga/OpenNGC",
            ),
            Credit("VizieR catalogue service, CDS, Strasbourg", "Access to the catalogues below", url = "https://vizier.cds.unistra.fr"),
            Credit("Sharpless (1959), Catalogue of HII Regions (VII/20)", "Sharpless objects", url = "https://cdsarc.cds.unistra.fr/viz-bin/cat/VII/20"),
            Credit("Barnard (1927), Catalogue of Dark Objects (VII/220A)", "Barnard dark nebulae", url = "https://cdsarc.cds.unistra.fr/viz-bin/cat/VII/220A"),
            Credit("Lynds (1962), Catalogue of Dark Nebulae (VII/7A)", "LDN dark nebulae", url = "https://cdsarc.cds.unistra.fr/viz-bin/cat/VII/7A"),
            Credit("Lynds (1965), Catalogue of Bright Nebulae (VII/9)", "LBN bright nebulae", url = "https://cdsarc.cds.unistra.fr/viz-bin/cat/VII/9"),
            Credit("van den Bergh (1966), Catalogue of Reflection Nebulae (VII/21)", "vdB reflection nebulae", url = "https://cdsarc.cds.unistra.fr/viz-bin/cat/VII/21"),
            Credit("Abell, Corwin and Olowin (1989), Rich Clusters of Galaxies (VII/110A)", "Abell galaxy clusters", url = "https://cdsarc.cds.unistra.fr/viz-bin/cat/VII/110A"),
            Credit(
                "Acker et al. (1992), Strasbourg-ESO Catalogue of Galactic Planetary Nebulae (V/84)",
                "Planetary nebulae",
                url = "https://cdsarc.cds.unistra.fr/viz-bin/cat/V/84",
            ),
            Credit("Arp (1966), Atlas of Peculiar Galaxies (VII/192)", "Arp galaxies", url = "https://cdsarc.cds.unistra.fr/viz-bin/cat/VII/192"),
            Credit(
                "van der Hucht (2001), 7th Catalogue of Galactic Wolf-Rayet Stars (III/215)",
                "Wolf-Rayet stars",
                url = "https://cdsarc.cds.unistra.fr/viz-bin/cat/III/215",
            ),
        ),
    ),
    CreditSection(
        "Looking up objects",
        listOf(
            Credit(
                "SIMBAD database, operated at CDS, Strasbourg, France",
                "Objects found by name that are not in the catalog",
                url = "https://simbad.cds.unistra.fr",
            ),
            Credit(
                "NASA/IPAC Extragalactic Database (NED)",
                "Galaxies found by name. NED is funded by NASA and operated by the California Institute of Technology.",
                url = "https://ned.ipac.caltech.edu",
            ),
        ),
    ),
    CreditSection(
        "Photometry",
        listOf(
            Credit(
                "AAVSO International Variable Star Index (VSX), Watson et al. (2006), through VizieR (B/vsx)",
                "Variable stars, their types, ranges and periods",
                url = "https://www.aavso.org/vsx/",
            ),
            Credit("AAVSO Variable Star Plotter (VSP)", "Comparison stars and chart ids", url = "https://apps.aavso.org/vsp/"),
            Credit(
                "Landolt (1992, 2009), UBVRI photometric standard stars, as served by AAVSO VSP",
                "Standard fields",
                url = "https://www.aavso.org/aavso-standard-fields",
            ),
            Credit("AAVSO Observing Campaigns", "Current campaigns and the stars they ask for", url = "https://www.aavso.org/observing-campaigns"),
        ),
    ),
    CreditSection(
        "Pictures",
        listOf(
            Credit(
                "Digitized Sky Survey (DSS)",
                "Sky images: the field-of-view preview, and the pictures of objects without a photo. " +
                    "The Digitized Sky Surveys were produced at the Space Telescope Science Institute under U.S. Government " +
                    "grant NAG W-2166. The images of these surveys are based on photographic data obtained using the Oschin " +
                    "Schmidt Telescope on Palomar Mountain and the UK Schmidt Telescope. The plates were processed into the " +
                    "present compressed digital form with the permission of these institutions. Plate copyrights: POSS-I © AURA; " +
                    "POSS-II © California Institute of Technology; southern second-epoch survey © Anglo-Australian Observatory " +
                    "Board; UK Schmidt © STFC/ROE. The images shown here are offered under the same licence, for non-commercial use.",
                "CC BY-NC-SA 4.0",
                "https://archive.stsci.edu/cgi-bin/dss_form",
            ),
            Credit(
                "hips2fits, a service provided by CDS, Strasbourg",
                "Cut-outs of the survey images",
                url = "https://alasky.cds.unistra.fr/hips-image-services/hips2fits",
            ),
            Credit("Object photographs", "Taken by the app's author, unless noted"),
        ),
    ),
    CreditSection(
        "Places",
        listOf(
            Credit(
                "Open-Meteo.com",
                "Elevation and time zone of a new site",
                "CC BY 4.0",
                "https://open-meteo.com/",
            ),
            Credit(
                "Copernicus DEM GLO-90, European Space Agency (Copernicus programme)",
                "The terrain elevation Open-Meteo gives",
                url = "https://doi.org/10.5270/ESA-c5d3d65",
            ),
            Credit("Google Maps (Android), Apple Maps (iOS)", "The map and place search for adding a site"),
        ),
    ),
    CreditSection(
        "Astronomy",
        listOf(
            Credit(
                "Astronomy Engine, by Don Cross",
                "Positions of the Sun, Moon, planets and Jupiter's moons; rise, set and twilight times",
                "MIT",
                "https://github.com/cosinekitty/astronomy",
            ),
        ),
    ),
    CreditSection(
        "Open-source software",
        listOf(
            Credit("Kotlin, Kotlin Multiplatform and kotlinx libraries (coroutines, serialization, datetime), by JetBrains", "Language and shared code", "Apache 2.0", "https://kotlinlang.org"),
            Credit("Android Jetpack: Compose, Room, Lifecycle, Navigation 3, CameraX", "Android app and the database", "Apache 2.0", "https://developer.android.com/jetpack"),
            Credit("Ktor, by JetBrains", "Network requests", "Apache 2.0", "https://ktor.io"),
            Credit("Koin", "Dependency injection", "Apache 2.0", "https://insert-koin.io"),
            Credit("Coil", "Loading pictures on Android", "Apache 2.0", "https://coil-kt.github.io/coil/"),
            Credit("SKIE, by Touchlab", "Shared code in Swift", "Apache 2.0", "https://skie.touchlab.co"),
            Credit("Maps Compose, by Google", "The map on Android", "Apache 2.0", "https://github.com/googlemaps/android-maps-compose"),
            Credit("Firebase App Check, by Google", "Protects the lookup service", "Apache 2.0", "https://github.com/firebase/firebase-ios-sdk"),
            Credit("Sentry SDKs", "Crash reports", "MIT", "https://github.com/getsentry"),
        ),
    ),
)

/** The privacy policy (#157): `docs/privacy-policy.md`, served by GitHub Pages. Also the Play listing's link. */
const val PRIVACY_POLICY_URL = "https://jeffrwatts.github.io/AstroPlanner/privacy-policy"
