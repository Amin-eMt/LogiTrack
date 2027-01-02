using System.Text.Json;

namespace LogiTrack.NotificationService.Notifications;

public sealed class ShipmentAssignedNotificationHandler(InMemoryNotificationStore store)
{
    // Le poller Java publie actuellement le payload seul ; le type et l'ID sont dans les en-têtes.
    public bool Handle(string? eventType, string? eventId, ReadOnlyMemory<byte> body)
    {
        if (string.IsNullOrWhiteSpace(eventType))
            throw new InvalidDataException("Notification event requires x-logitrack.event-type header.");
        if (eventType is not ("ShipmentAssigned" or "TransportStarted" or "OfferCreated" or "OfferAccepted" or "ShipmentRequestCreated"))
            return false;

        if (!Guid.TryParse(eventId, out var parsedEventId) || parsedEventId == Guid.Empty)
            throw new InvalidDataException("ShipmentAssigned requires a valid x-logitrack.event-id header.");

        using var document = JsonDocument.Parse(body);
        var payload = document.RootElement;
        if (eventType == "OfferAccepted")
        {
            if (!TryReadString(payload, "carrierUserId", out var carrierUserId))
                throw new InvalidDataException("OfferAccepted requires carrierUserId.");
            store.Add(carrierUserId, eventType, "Offre accept\\u00e9e",
                "Le client a accept\\u00e9 votre proposition. Votre mission est pr\\u00eate \u00e0 d\\u00e9marrer.", parsedEventId);
            return true;
        }

        if (eventType is "OfferCreated" or "ShipmentRequestCreated")
        {
            if (!TryReadString(payload, "clientUserId", out var owner))
                throw new InvalidDataException("Request event requires clientUserId.");
            store.Add(owner, eventType,
                eventType == "OfferCreated" ? "Nouvelle proposition" : "Demande publi�e",
                eventType == "OfferCreated" ? "Un transporteur a propos� un prix. Consultez vos demandes." : "Votre demande est visible par les transporteurs.", parsedEventId);
            if (eventType == "ShipmentRequestCreated")
                store.Add("@carriers", eventType, "Nouvelle demande de transport",
                    "Une nouvelle demande est disponible. Consultez les demandes pour proposer votre prix.", parsedEventId);
            return true;
        }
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
