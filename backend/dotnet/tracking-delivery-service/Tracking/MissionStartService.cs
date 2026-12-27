using System.Collections.Concurrent;

namespace LogiTrack.TrackingDelivery.Tracking;

public enum MissionStartResult { Started, AlreadyStarted, NotFound, Forbidden, Conflict }

public sealed class InMemoryMissionStore
{
    private readonly ConcurrentDictionary<Guid, string> activeDrivers = new();

    public string? GetActiveDriver(Guid shipmentId) =>
        activeDrivers.TryGetValue(shipmentId, out var driverSubject) ? driverSubject : null;

    public MissionStartResult Start(Guid shipmentId, string driverSubject)
    {
        if (activeDrivers.TryAdd(shipmentId, driverSubject))
            return MissionStartResult.Started;
        return activeDrivers.TryGetValue(shipmentId, out var existing) && existing == driverSubject
            ? MissionStartResult.AlreadyStarted
            : MissionStartResult.Conflict;
    }
}

public sealed class MissionStartService(IShipmentAssignmentClient assignments, InMemoryMissionStore sessions)
{
    public async Task<MissionStartResult> StartAsync(
        Guid shipmentId, string driverSubject, CancellationToken cancellationToken)
    {
        var assignment = await assignments.FindAsync(shipmentId, cancellationToken);
        if (assignment is null)
            return MissionStartResult.NotFound;
        if (assignment.DriverUserId != driverSubject)
            return MissionStartResult.Forbidden;
        if (assignment.Status != "ASSIGNED")
            return MissionStartResult.Conflict;
        return sessions.Start(shipmentId, driverSubject);
    }
}
