using System.Collections.Concurrent;
using LogiTrack.TrackingDelivery.Domain;

namespace LogiTrack.TrackingDelivery.Tracking;

public sealed record DeliveryProof(
    Guid Id,
    Guid ShipmentId,
    string DriverUserId,
    DateTimeOffset ConfirmedAtUtc);

public enum DeliveryIssueResult { Issued, NotFound, Forbidden, Conflict }
public enum DeliveryConfirmResult { Confirmed, NotFound, Forbidden, Conflict, InvalidToken }
public enum DeliveryProofResult { Found, NotFound, Forbidden }

public sealed record IssuedDeliveryQr(string Token, DateTimeOffset ExpiresAtUtc);
public sealed record DeliveryProofLookup(DeliveryProofResult Result, DeliveryProof? Proof = null);

public sealed class InMemoryDeliveryStore
{
    internal sealed class Entry
    {
        public object Gate { get; } = new();
        public DeliveryQrToken? Challenge { get; set; }
        public DeliveryProof? Proof { get; set; }
    }

    private readonly ConcurrentDictionary<Guid, Entry> entries = new();

    internal Entry ForShipment(Guid shipmentId) => entries.GetOrAdd(shipmentId, _ => new Entry());
    internal bool TryGet(Guid shipmentId, out Entry? entry) => entries.TryGetValue(shipmentId, out entry);
}

public sealed class DeliveryService(
    IShipmentAssignmentClient assignments,
    InMemoryMissionStore missions,
    InMemoryDeliveryStore deliveries,
    TimeProvider clock,
    IConfiguration configuration)
{
    public async Task<(DeliveryIssueResult Result, IssuedDeliveryQr? Qr)> IssueQrAsync(
        Guid shipmentId, string clientSubject, CancellationToken cancellationToken)
    {
        var assignment = await assignments.FindAsync(shipmentId, cancellationToken);
        if (assignment is null)
            return (DeliveryIssueResult.NotFound, null);
        if (!string.Equals(assignment.ClientUserId, clientSubject, StringComparison.Ordinal))
            return (DeliveryIssueResult.Forbidden, null);
        if (assignment.Status != "ASSIGNED" ||
            !string.Equals(missions.GetActiveDriver(shipmentId), assignment.DriverUserId, StringComparison.Ordinal))
            return (DeliveryIssueResult.Conflict, null);

        var lifetimeMinutes = configuration.GetValue("Delivery:QrLifetimeMinutes", 5);
        if (lifetimeMinutes is < 1 or > 60)
            throw new InvalidOperationException("Delivery:QrLifetimeMinutes must be between 1 and 60.");

        var (challenge, token) = DeliveryQrToken.Issue(
            shipmentId, TimeSpan.FromMinutes(lifetimeMinutes), clock);
        var entry = deliveries.ForShipment(shipmentId);
        lock (entry.Gate)
        {
            if (entry.Proof is not null)
                return (DeliveryIssueResult.Conflict, null);
            entry.Challenge = challenge;
        }
        return (DeliveryIssueResult.Issued, new IssuedDeliveryQr(token, challenge.ExpiresAtUtc));
    }

    public async Task<DeliveryConfirmResult> ConfirmAsync(
        Guid shipmentId, string driverSubject, string token,
        CancellationToken cancellationToken)
    {
        var assignment = await assignments.FindAsync(shipmentId, cancellationToken);
        if (assignment is null)
            return DeliveryConfirmResult.NotFound;
        if (!string.Equals(assignment.DriverUserId, driverSubject, StringComparison.Ordinal))
            return DeliveryConfirmResult.Forbidden;
        if (assignment.Status != "ASSIGNED" ||
            !string.Equals(missions.GetActiveDriver(shipmentId), driverSubject, StringComparison.Ordinal))
            return DeliveryConfirmResult.Conflict;

        if (!deliveries.TryGet(shipmentId, out var entry) || entry is null)
            return DeliveryConfirmResult.InvalidToken;

        lock (entry.Gate)
        {
            if (entry.Proof is not null)
                return DeliveryConfirmResult.Conflict;
            if (entry.Challenge is null || !entry.Challenge.TryConsume(shipmentId, token, clock))
                return DeliveryConfirmResult.InvalidToken;

            entry.Proof = new DeliveryProof(Guid.NewGuid(), shipmentId, driverSubject, clock.GetUtcNow());
            entry.Challenge = null;
            return DeliveryConfirmResult.Confirmed;
        }
    }

    public async Task<DeliveryProofLookup> GetProofAsync(
        Guid shipmentId, string subject, bool isDriver, CancellationToken cancellationToken)
    {
        var assignment = await assignments.FindAsync(shipmentId, cancellationToken);
        if (assignment is null)
            return new DeliveryProofLookup(DeliveryProofResult.NotFound);
        var isAssignedDriver = isDriver &&
            string.Equals(assignment.DriverUserId, subject, StringComparison.Ordinal);
        var isOwnerClient = !isDriver &&
            string.Equals(assignment.ClientUserId, subject, StringComparison.Ordinal);
        if (!isAssignedDriver && !isOwnerClient)
            return new DeliveryProofLookup(DeliveryProofResult.Forbidden);
        if (!deliveries.TryGet(shipmentId, out var entry) || entry is null)
            return new DeliveryProofLookup(DeliveryProofResult.NotFound);
        lock (entry.Gate)
            return entry.Proof is null
                ? new DeliveryProofLookup(DeliveryProofResult.NotFound)
                : new DeliveryProofLookup(DeliveryProofResult.Found, entry.Proof);
    }
}
