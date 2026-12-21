namespace LogiTrack.TrackingDelivery.Domain;

public sealed record GpsMeasurement
{
    public GpsCoordinates Coordinates { get; }
    public DateTimeOffset MeasuredAtUtc { get; }

    public GpsMeasurement(GpsCoordinates coordinates, DateTimeOffset measuredAt)
    {
        Coordinates = coordinates ?? throw new ArgumentNullException(nameof(coordinates));
        if (measuredAt == default)
            throw new ArgumentException("Measurement time is required.", nameof(measuredAt));

        MeasuredAtUtc = measuredAt.ToUniversalTime();
    }
}
