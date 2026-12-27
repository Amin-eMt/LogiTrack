using System.Security.Cryptography;
using System.Text;

namespace LogiTrack.TrackingDelivery.Domain;

public sealed class DeliveryQrToken
{
    private const int TokenLength = 43;
    private readonly byte[] tokenHash;
    private readonly object gate = new();
    private bool consumed;

    public Guid ShipmentId { get; }
    public DateTimeOffset ExpiresAtUtc { get; }

    private DeliveryQrToken(Guid shipmentId, DateTimeOffset expiresAtUtc, byte[] tokenHash)
    {
        ShipmentId = shipmentId;
        ExpiresAtUtc = expiresAtUtc;
        this.tokenHash = tokenHash;
    }

    public static (DeliveryQrToken Challenge, string Token) Issue(
        Guid shipmentId, TimeSpan lifetime, TimeProvider clock)
    {
        if (shipmentId == Guid.Empty)
            throw new ArgumentException("Shipment ID is required.", nameof(shipmentId));
        if (lifetime <= TimeSpan.Zero)
            throw new ArgumentOutOfRangeException(nameof(lifetime), "Lifetime must be positive.");
        ArgumentNullException.ThrowIfNull(clock);

        var random = RandomNumberGenerator.GetBytes(32);
        var token = Convert.ToBase64String(random).TrimEnd('=').Replace('+', '-').Replace('/', '_');
        var hash = SHA256.HashData(Encoding.UTF8.GetBytes(token));
        var challenge = new DeliveryQrToken(shipmentId, clock.GetUtcNow().Add(lifetime), hash);
        return (challenge, token);
    }

    public bool TryConsume(Guid shipmentId, string? token, TimeProvider clock)
    {
        ArgumentNullException.ThrowIfNull(clock);
        if (token is null || token.Length != TokenLength)
            return false;

        var candidateHash = SHA256.HashData(Encoding.UTF8.GetBytes(token));
        lock (gate)
        {
            if (consumed || shipmentId != ShipmentId || clock.GetUtcNow() >= ExpiresAtUtc ||
                !CryptographicOperations.FixedTimeEquals(tokenHash, candidateHash))
                return false;

            consumed = true;
            return true;
        }
    }
}
