using System.Text.Json;

namespace LogiTrack.NotificationService.Notifications;

public sealed class ShipmentAssignedNotificationHandler(InMemoryNotificationStore store)
{
    // Le poller Java publie actuellement le payload seul ; le type et l'ID sont dans les en-têtes.
    public bool Handle(string? eventType, string? eventId, ReadOnlyMemory<byte> body)
    {
        if (string.IsNullOrWhiteSpace(eventType))
            throw new InvalidDataException("Notification event requires x-logitrack.event-type header.");
        if (eventType is not ("ShipmentAssigned" or "TransportStarted"))
            return false;

        if (!Guid.TryParse(eventId, out var parsedEventId) || parsedEventId == Guid.Empty)
            throw new InvalidDataException("ShipmentAssigned requires a valid x-logitrack.event-id header.");

        using var document = JsonDocument.Parse(body);
        var payload = document.RootElement;
        if (payload.ValueKind != JsonValueKind.Object ||
            !payload.TryGetProperty("shipmentId", out var shipmentIdValue) ||
            !Guid.TryParse(shipmentIdValue.GetString(), out var shipmentId) || shipmentId == Guid.Empty)
            throw new InvalidDataException($"{eventType} requires a valid shipmentId.");

        if (eventType == "ShipmentAssigned")
        {
            if (!TryReadString(payload, "driverUserId", out var driverUserId) ||
                !TryReadString(payload, "status", out var status) || status != "ASSIGNED")
                throw new InvalidDataException("ShipmentAssigned requires driverUserId and status ASSIGNED.");

            store.Add(driverUserId, "ShipmentAssigned", "Mission affectée",
                "Une nouvelle mission vous a été affectée.", parsedEventId, shipmentId);
            return true;
        }

        if (!TryReadString(payload, "clientUserId", out var clientUserId))
            throw new InvalidDataException("TransportStarted requires clientUserId.");
        store.Add(clientUserId, "TransportStarted", "Transport démarré",
            "Le transporteur a démarré la mission. Vous pouvez suivre son trajet sur la carte.",
            parsedEventId, shipmentId);
        return true;
    }

    private static bool TryReadString(JsonElement payload, string name, out string value)
    {
        value = string.Empty;
        if (!payload.TryGetProperty(name, out var property) || property.ValueKind != JsonValueKind.String)
            return false;
        value = property.GetString() ?? string.Empty;
        return !string.IsNullOrWhiteSpace(value);
    }
}
