using System.Text.Json;

namespace LogiTrack.NotificationService.Notifications;

public sealed class ShipmentAssignedNotificationHandler(InMemoryNotificationStore store)
{
    // Le poller Java publie actuellement le payload seul ; le type et l'ID sont dans les en-têtes.
    public bool Handle(string? eventType, string? eventId, ReadOnlyMemory<byte> body)
    {
        if (string.IsNullOrWhiteSpace(eventType))
            throw new InvalidDataException("Notification event requires x-logitrack.event-type header.");
        if (!string.Equals(eventType, "ShipmentAssigned", StringComparison.Ordinal))
            return false;

        if (!Guid.TryParse(eventId, out var parsedEventId) || parsedEventId == Guid.Empty)
            throw new InvalidDataException("ShipmentAssigned requires a valid x-logitrack.event-id header.");

        using var document = JsonDocument.Parse(body);
        var payload = document.RootElement;
        if (payload.ValueKind != JsonValueKind.Object ||
            !payload.TryGetProperty("shipmentId", out var shipmentIdValue) ||
            !Guid.TryParse(shipmentIdValue.GetString(), out var shipmentId) || shipmentId == Guid.Empty ||
            !payload.TryGetProperty("driverUserId", out var driverUserIdValue) ||
            driverUserIdValue.ValueKind != JsonValueKind.String ||
            string.IsNullOrWhiteSpace(driverUserIdValue.GetString()) ||
            !payload.TryGetProperty("status", out var statusValue) ||
            statusValue.ValueKind != JsonValueKind.String ||
            statusValue.GetString() != "ASSIGNED")
            throw new InvalidDataException("ShipmentAssigned requires shipmentId, driverUserId and status ASSIGNED.");

        store.Add(driverUserIdValue.GetString()!, "ShipmentAssigned", "Mission affectée",
            "Une nouvelle mission vous a été affectée.", parsedEventId);
        return true;
    }
}
