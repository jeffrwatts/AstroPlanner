import Shared
import SwiftUI

private let campaignsCredit = "From AAVSO Observing Campaigns. Star positions and ranges from the AAVSO International Variable Star Index (VSX)."

/// AAVSO's current photometry campaigns (ADR 0038), the third way to find a star in Photometry's
/// search: those with a star up at the time shown first, filtered by what was typed. Matches
/// Android over the same shared ViewModel.
struct CampaignList: View {
    let state: CampaignsUiState?
    let openCampaign: (Int32) -> Void

    var body: some View {
        Group {
            if let message {
                Text(message)
                    .font(.body)
                    .multilineTextAlignment(.center)
                    .foregroundStyle(.secondary)
                    .padding(24)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
            } else {
                List {
                    Text("AAVSO campaigns: researchers asking for photometry of these stars. Those with a star up at the time shown come first. Open one to see what it asks for and add its stars.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                    ForEach(state?.campaigns ?? [], id: \.id) { campaign in
                        Button { openCampaign(campaign.id) } label: {
                            HStack(alignment: .top, spacing: 12) {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(campaign.title).font(.headline)
                                    Text(campaign.dates).font(.subheadline).foregroundStyle(.secondary)
                                    Text(campaign.summary).font(.subheadline).foregroundStyle(.secondary)
                                }
                                Spacer(minLength: 0)
                                if let up = upText(campaign) {
                                    Text(up.text)
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(up.highlighted ? SkyColors.accent : .secondary)
                                        .multilineTextAlignment(.trailing)
                                }
                            }
                            .frame(maxWidth: .infinity, minHeight: 64, alignment: .leading)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                    }
                    Text(campaignsCredit).font(.footnote).foregroundStyle(.secondary)
                }
                .listStyle(.plain)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    /// Only with a location: without one, nothing is known about when the stars are up.
    private func upText(_ campaign: CampaignListItem) -> (text: String, highlighted: Bool)? {
        guard let zoneId = state?.timeZoneId else { return nil }
        if campaign.upCount > 0 { return ("\(campaign.upCount) up", true) }
        if let rise = campaign.nextRise { return ("Rises \(SkyClock(zoneId: zoneId).time(rise))", false) }
        return ("Not up", false)
    }

    private var message: String? {
        guard let state else { return "Downloading the current campaigns…" }
        let campaigns = state.campaigns ?? []
        switch state.status {
        case .loading: return "Downloading the current campaigns…"
        case .unavailable where campaigns.isEmpty: return "The campaigns download the next time you open them online."
        default:
            if !campaigns.isEmpty { return nil }
            return state.query.trimmingCharacters(in: .whitespaces).isEmpty ? "No campaign is asking for photometry right now." : "No campaign matches."
        }
    }
}

/// One campaign: what it asks for, its forum thread, and its targets to open and add.
struct CampaignView: View {
    let campaignId: Int32
    let open: (Route) -> Void

    @State private var scope = ScreenScope()
    @State private var state: CampaignUiState?

    var body: some View {
        let viewModel = scope.viewModels.campaign(campaignId: campaignId)
        Group {
            if state?.isMissing == true {
                Text("This campaign has ended or is no longer listed.")
                    .font(.body)
                    .multilineTextAlignment(.center)
                    .foregroundStyle(.secondary)
                    .padding(24)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
            } else if let campaign = state?.campaign {
                List {
                    header(campaign)
                    Section {
                        ForEach(Array(campaign.targets.enumerated()), id: \.offset) { _, target in
                            if let row = target.row {
                                Button { openObject(row.id) } label: { CampaignTargetView(target: target, zoneId: state?.timeZoneId) }
                                    .buttonStyle(.plain)
                            } else {
                                CampaignTargetView(target: target, zoneId: state?.timeZoneId)
                            }
                        }
                    } header: {
                        Text("Targets").font(.title2.bold()).foregroundStyle(.primary).textCase(nil)
                    }
                    Text(campaignsCredit).font(.footnote).foregroundStyle(.secondary)
                }
                .listStyle(.plain)
            } else {
                ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .navigationTitle("Campaign \(campaignId)")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            for await uiState in viewModel.uiState {
                state = uiState
            }
        }
    }

    private func header(_ campaign: CampaignDetail) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(campaign.title).font(.title2).accessibilityAddTraits(.isHeader)
            Text("\(campaign.dates) · \(campaign.requestedDataTypes)").font(.headline).foregroundStyle(.secondary)
            if !campaign.abstract.isEmpty { Text(campaign.abstract).font(.body) }
            if let forum = campaign.forumUrl, let url = URL(string: forum) {
                Link(destination: url) {
                    Label("Campaign forum", systemImage: "arrow.up.right.square").labelStyle(TrailingIconLabelStyle())
                }
                .buttonStyle(.bordered)
                .accessibilityHint("Opens the campaign's forum thread in the browser")
            }
        }
        .padding(.vertical, 8)
    }

    private func openObject(_ id: String) {
        open(.objectDetails(objectId: id, openedAtMillis: Int64(Date().timeIntervalSince1970 * 1000)))
    }
}

/// A target as the tab shows one, with the campaign's own spelling when VSX names it differently.
private struct CampaignTargetView: View {
    let target: CampaignTargetRow
    let zoneId: String?

    var body: some View {
        let row = target.row
        HStack(spacing: 12) {
            Image(defaultPictureName(kind: .deepSky, deepSkyType: row?.objectType ?? .variableStar))
                .resizable()
                .scaledToFill()
                .frame(width: 56, height: 56)
                .clipShape(RoundedRectangle(cornerRadius: 8))
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text(row?.name ?? target.name).font(.headline)
                if let row {
                    if row.name != target.name { Text(target.name).font(.subheadline).foregroundStyle(.secondary) }
                    Text(row.description_).font(.subheadline).foregroundStyle(.secondary)
                    if !target.range.isEmpty { Text(target.range).font(.subheadline).foregroundStyle(.secondary) }
                } else {
                    Text("Not matched to a star yet").font(.subheadline).foregroundStyle(.secondary)
                }
            }
            Spacer(minLength: 12)
            if target.inPhotometry {
                Image(systemName: "checkmark").foregroundStyle(.tint).accessibilityLabel("In Photometry")
            }
            if let row, let position = row.position {
                VStack(alignment: .trailing, spacing: 2) {
                    if row.isUp {
                        AltitudeLabel(position: position)
                        AzimuthLabel(position: position)
                    } else if let rises = row.rises, let zoneId {
                        Text("Rises \(SkyClock(zoneId: zoneId).time(rises))").font(.headline).multilineTextAlignment(.trailing)
                    } else {
                        Text("Doesn't rise").font(.headline)
                    }
                }
            }
        }
        .frame(minHeight: 64)
        .contentShape(Rectangle())
        .opacity(row?.position != nil && row?.isUp == false ? 0.6 : 1)
    }
}
