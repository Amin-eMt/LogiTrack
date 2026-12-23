using System.Collections.Concurrent;
using LogiTrack.TrackingDelivery.Domain;

namespace LogiTrack.TrackingDelivery.Tracking;

public enum GpsRecordResult { Recorded, MissionNotActive, Forbidden, OutOfOrder }
public enum GpsCurrentStatus { Found, NoPosition, MissionNotActive, Forbidden }
public sealed record GpsCurrentResult(GpsCurrentStatus Status, GpsMeasurement? Position = null);

public sealed class InMemoryGpsStore
{
    private readonly ConcurrentDictionary<Guid, GpsMeasurement> latestByShipment = new();

    public GpsMeasurement? GetLatest(Guid shipmentId) =>
        latestByShipment.TryGetValue(shipmentId, out var measurement) ? measurement : null;

    public GpsRecordResult RecordLatest(Guid shipmentId, GpsMeasurement measurement)
    {
        while (true)
        {
            if (latestByShipment.TryGetValue(shipmentId, out var previous))
            {
                if (measurement.MeasuredAtUtc <= previous.MeasuredAtUtc)
                    return GpsRecordResult.OutOfOrder;
                if (latestByShipment.TryUpdate(shipmentId, measurement, previous))
                    return GpsRecordResult.Recorded;
            }
            else if (latestByShipment.TryAdd(shipmentId, measurement))
            {
                return GpsRecordResult.Recorded;
            }
        }
    }
}

public sealed class GpsIngestionService(
    InMemoryMissionStore missions, InMemoryGpsStore positions, IShipmentAssignmentClient assignments,
    ITrackingPositionPublisher publisher, ILogger<GpsIngestionService> logger)
{
    public async Task<GpsRecordResult> RecordAsync(
        Guid shipmentId, string driverSubject, GpsMeasurement measurement, CancellationToken cancellationToken)
    {
        var activeDriver = missions.GetActiveDriver(shipmentId);
        if (activeDriver is null)
            return GpsRecordResult.MissionNotActive;
        if (!string.Equals(activeDriver, driverSubject, StringComparison.Ordinal))
            return GpsRecordResult.Forbidden;

        var assignment = await assignments.FindAsync(shipmentId, cancellationToken);
        if (assignment is null || assignment.Status != "ASSIGNED")
            return GpsRecordResult.MissionNotActive;
        if (!string.Equals(assignment.DriverUserId, driverSubject, StringComparison.Ordinal))
            return GpsRecordResult.Forbidden;

        var result = positions.RecordLatest(shipmentId, measurement);
        if (result != GpsRecordResult.Recorded)
            return result;

        try
        {
            await publisher.PublishAsync(shipmentId, driverSubject, assignment.ClientUserId,
                measurement, cancellationToken);
        }
        catch (Exception ex) when (ex is not OperationCanceledException)
        {
            // La dernière position est conservée ; GET /current permet de la retrouver.
            logger.LogWarning(ex, "Live GPS publication failed for shipment {ShipmentId}", shipmentId);
        }
        return GpsRecordResult.Recorded;
    }

    public async Task<GpsCurrentResult> GetCurrentAsync(
        Guid shipmentId, string subject, bool canReadAsDriver, bool canReadAsClient,
        CancellationToken cancellationToken)
    {
        var activeDriver = missions.GetActiveDriver(shipmentId);
        if (activeDriver is null)
            return new GpsCurrentResult(GpsCurrentStatus.MissionNotActive);

        var assignment = await assignments.FindAsync(shipmentId, cancellationToken);
        if (assignment is null || assignment.Status != "ASSIGNED" ||
            !string.Equals(assignment.DriverUserId, activeDriver, StringComparison.Ordinal))
            return new GpsCurrentResult(GpsCurrentStatus.MissionNotActive);

        var isAssignedDriver = canReadAsDriver &&
            string.Equals(subject, assignment.DriverUserId, StringComparison.Ordinal);
        var isRequestOwner = canReadAsClient &&
            !string.IsNullOrWhiteSpace(assignment.ClientUserId) &&
            string.Equals(subject, assignment.ClientUserId, StringComparison.Ordinal);
        if (!isAssignedDriver && !isRequestOwner)
            return new GpsCurrentResult(GpsCurrentStatus.Forbidden);

        var latest = positions.GetLatest(shipmentId);
        return latest is null
            ? new GpsCurrentResult(GpsCurrentStatus.NoPosition)
            : new GpsCurrentResult(GpsCurrentStatus.Found, latest);
    }

}
