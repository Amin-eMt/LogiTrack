using System.Collections.Concurrent;

namespace LogiTrack.TrackingDelivery.Tracking;

public sealed record TrackingIncident(
    Guid Id,
    Guid ShipmentId,
    string ReportedByDriverUserId,
    string Type,
    string Description,
    DateTimeOffset ReportedAtUtc);

public enum IncidentCreateResult { Created, NotFound, Forbidden, Conflict }
public enum IncidentLookupStatus { Found, NotFound, Forbidden }
public sealed record IncidentLookup(IncidentLookupStatus Status, TrackingIncident? Incident = null);

public sealed class InMemoryIncidentStore
{
    private readonly ConcurrentDictionary<Guid, TrackingIncident> incidents = new();

    public TrackingIncident Add(Guid shipmentId, string driverSubject, string type,
        string description, DateTimeOffset reportedAtUtc)
    {
        var incident = new TrackingIncident(
            Guid.NewGuid(), shipmentId, driverSubject, type.Trim(), description.Trim(), reportedAtUtc);
        incidents[incident.Id] = incident;
        return incident;
    }

    public TrackingIncident? Find(Guid incidentId) =>
        incidents.TryGetValue(incidentId, out var incident) ? incident : null;
}

public sealed class IncidentService(
    IShipmentAssignmentClient assignments,
    InMemoryMissionStore missions,
    InMemoryIncidentStore incidents,
    TimeProvider clock)
{
    public async Task<(IncidentCreateResult Result, TrackingIncident? Incident)> ReportAsync(
        Guid shipmentId, string driverSubject, string type, string description,
        CancellationToken cancellationToken)
    {
        var assignment = await assignments.FindAsync(shipmentId, cancellationToken);
        if (assignment is null)
            return (IncidentCreateResult.NotFound, null);
        if (!string.Equals(assignment.DriverUserId, driverSubject, StringComparison.Ordinal))
            return (IncidentCreateResult.Forbidden, null);
        if (assignment.Status != "ASSIGNED" ||
            !string.Equals(missions.GetActiveDriver(shipmentId), driverSubject, StringComparison.Ordinal))
            return (IncidentCreateResult.Conflict, null);

        return (IncidentCreateResult.Created,
            incidents.Add(shipmentId, driverSubject, type, description, clock.GetUtcNow()));
    }

    public async Task<IncidentLookup> GetAsync(
        Guid incidentId, string subject, bool isDriver, bool isClient, bool isAdmin,
        CancellationToken cancellationToken)
    {
        var incident = incidents.Find(incidentId);
        if (incident is null)
            return new IncidentLookup(IncidentLookupStatus.NotFound);
        if (isAdmin || (isDriver &&
            string.Equals(incident.ReportedByDriverUserId, subject, StringComparison.Ordinal)))
            return new IncidentLookup(IncidentLookupStatus.Found, incident);

        var assignment = await assignments.FindAsync(incident.ShipmentId, cancellationToken);
        if (assignment is null)
            return new IncidentLookup(IncidentLookupStatus.NotFound);
        return isClient && string.Equals(assignment.ClientUserId, subject, StringComparison.Ordinal)
            ? new IncidentLookup(IncidentLookupStatus.Found, incident)
            : new IncidentLookup(IncidentLookupStatus.Forbidden);
    }
}
