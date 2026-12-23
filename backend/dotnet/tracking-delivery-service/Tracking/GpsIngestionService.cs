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
    InMemoryMissionStore missions, InMemoryGpsStore positions, IShipmentAssignmentClient assignments)
{
    public async Task<GpsRecordResult> RecordAsync(
        Guid shipmentId, string driverSubject, GpsMeasurement measurement, CancellationToken cancellationToken)
    {
        var access = await CheckAccessAsync(shipmentId, driverSubject, cancellationToken);
        if (access is not null)
            return access.Value;

        return positions.RecordLatest(shipmentId, measurement);
    }

    public async Task<GpsCurrentResult> GetCurrentAsync(
        Guid shipmentId, string driverSubject, CancellationToken cancellationToken)
    {
        var access = await CheckAccessAsync(shipmentId, driverSubject, cancellationToken);
        if (access == GpsRecordResult.MissionNotActive)
            return new GpsCurrentResult(GpsCurrentStatus.MissionNotActive);
        if (access == GpsRecordResult.Forbidden)
            return new GpsCurrentResult(GpsCurrentStatus.Forbidden);

        var latest = positions.GetLatest(shipmentId);
        return latest is null
            ? new GpsCurrentResult(GpsCurrentStatus.NoPosition)
            : new GpsCurrentResult(GpsCurrentStatus.Found, latest);
    }

    private async Task<GpsRecordResult?> CheckAccessAsync(
        Guid shipmentId, string driverSubject, CancellationToken cancellationToken)
    {
        var activeDriver = missions.GetActiveDriver(shipmentId);
        if (activeDriver is null)
            return GpsRecordResult.MissionNotActive;
        if (!string.Equals(activeDriver, driverSubject, StringComparison.Ordinal))
            return GpsRecordResult.Forbidden;

        // Une session en mémoire peut devenir obsolète après une réaffectation dans Shipment.
        var assignment = await assignments.FindAsync(shipmentId, cancellationToken);
        if (assignment is null || assignment.Status != "ASSIGNED")
            return GpsRecordResult.MissionNotActive;
        if (!string.Equals(assignment.DriverUserId, driverSubject, StringComparison.Ordinal))
            return GpsRecordResult.Forbidden;
        return null;
    }
}
