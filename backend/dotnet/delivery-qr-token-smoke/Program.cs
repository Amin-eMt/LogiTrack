using LogiTrack.TrackingDelivery.Domain;

var clock = new AdjustableClock(new DateTimeOffset(2026, 12, 24, 12, 0, 0, TimeSpan.Zero));
var shipmentId = Guid.NewGuid();
var (challenge, token) = DeliveryQrToken.Issue(shipmentId, TimeSpan.FromMinutes(5), clock);
Check(token.Length == 43 && !token.Contains('+') && !token.Contains('/'),
    "QR token is URL-safe and has the expected random length");
Check(!challenge.TryConsume(Guid.NewGuid(), token, clock),
    "a token cannot confirm another shipment");
Check(!challenge.TryConsume(shipmentId, "incorrect-token", clock),
    "an invalid token does not consume the challenge");
Check(challenge.TryConsume(shipmentId, token, clock),
    "the correct token confirms its shipment");
Check(!challenge.TryConsume(shipmentId, token, clock),
    "the same token cannot be used twice");

var (expiring, expiringToken) = DeliveryQrToken.Issue(shipmentId, TimeSpan.FromMinutes(5), clock);
clock.Advance(TimeSpan.FromMinutes(5));
Check(!expiring.TryConsume(shipmentId, expiringToken, clock),
    "the token is invalid at its expiration time");

var (concurrent, concurrentToken) = DeliveryQrToken.Issue(shipmentId, TimeSpan.FromMinutes(5), clock);
var attempts = await Task.WhenAll(Enumerable.Range(0, 20).Select(_ => Task.Run(() =>
    concurrent.TryConsume(shipmentId, concurrentToken, clock))));
Check(attempts.Count(accepted => accepted) == 1,
    "simultaneous scans confirm a delivery at most once");

Console.WriteLine("Delivery QR token smoke passed.");

static void Check(bool condition, string scenario)
{
    if (!condition)
        throw new Exception($"Delivery QR token smoke failed: {scenario}");
    Console.WriteLine($"{scenario}: passed");
}

sealed class AdjustableClock(DateTimeOffset current) : TimeProvider
{
    private DateTimeOffset current = current;
    public override DateTimeOffset GetUtcNow() => current;
    public void Advance(TimeSpan duration) => current += duration;
}
