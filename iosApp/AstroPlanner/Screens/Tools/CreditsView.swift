import SwiftUI

/// Where the app's data and pictures come from, with the credit each source asks for.
struct CreditsView: View {
    var body: some View {
        List {
            VStack(alignment: .leading, spacing: 6) {
                Text("Places").font(.headline)
                Text("Site elevation and time zone: Open-Meteo.com (CC BY 4.0). Place names and search: Apple Maps.")
                    .font(.body).foregroundStyle(.secondary)
            }
            .padding(.vertical, 4)
            VStack(alignment: .leading, spacing: 6) {
                Text("Sky images").font(.headline)
                Text(skyImagesCredit).font(.body).foregroundStyle(.secondary)
            }
            .padding(.vertical, 4)
        }
        .navigationTitle("Credits")
        .navigationBarTitleDisplayMode(.inline)
    }
}

private let skyImagesCredit = "Sky images (the field-of-view preview, and the pictures of objects without a photo) are from the Digitized Sky Survey. The Digitized Sky Surveys were produced at the Space Telescope Science Institute under U.S. Government grant NAG W-2166. The images of these surveys are based on photographic data obtained using the Oschin Schmidt Telescope on Palomar Mountain and the UK Schmidt Telescope. The plates were processed into the present compressed digital form with the permission of these institutions. Plate copyrights: POSS-I © AURA; POSS-II © California Institute of Technology; southern second-epoch survey © Anglo-Australian Observatory Board; UK Schmidt © STFC/ROE. DSS data and derived products are licensed CC BY-NC-SA 4.0; the images shown here are offered under the same licence, for non-commercial use. Cut-outs made with hips2fits, a service provided by CDS, Strasbourg."
