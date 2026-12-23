using System.Collections.Concurrent;
using LogiTrack.TrackingDelivery.Domain;

namespace LogiTrack.TrackingDelivery.Tracking;

public enum GpsRecordResult { Recorded, MissionNotActive, Forbidden, OutOfOrder }

public sealed class InMemoryGpsStore
{
    private readonly ConcurrentDictionary<Guid, GpsMeasurement> latestByShipment = new();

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
        var assignedDriver = missions.GetActiveDriver(shipmentId);
        if (assignedDriver is null)
            return GpsRecordResult.MissionNotActive;
        if (!string.Equals(assignedDriver, driverSubject, StringComparison.Ordinal))
            return GpsRecordResult.Forbidden;

        // Une mission en mémoire peut devenir obsolète après une réaffectation dans Shipment.
        // Aucun GPS n'est accepté si l'affectation courante ne peut pas être confirmée.
        var assignment = await assignments.FindAsync(shipmentId, cancellationToken);
        if (assignment is null || assignment.Status != "ASSIGNED")
            return GpsRecordResult.MissionNotActive;
        if (!string.Equals(assignment.DriverUserId, driverSubject, StringComparison.Ordinal))
            return GpsRecordResult.Forbidden;

        return positions.RecordLatest(shipmentId, measurement);
    }
}
