using System.Collections.Concurrent;

namespace LogiTrack.NotificationService.Notifications;

public sealed record NotificationRecord(
    Guid Id,
    string RecipientUserId,
    string Type,
    string Title,
    string Body,
    DateTimeOffset CreatedAt,
    DateTimeOffset? ReadAt = null,
    Guid? SourceEventId = null,
    Guid? ShipmentId = null);

public sealed record NotificationPage(
    IReadOnlyList<NotificationRecord> Items, int Page, int Size, int TotalItems);

public sealed class InMemoryNotificationStore(TimeProvider clock)
{
    private readonly ConcurrentDictionary<Guid, NotificationRecord> notifications = new();
    private readonly Dictionary<(Guid EventId, string RecipientUserId), Guid> notificationIdsByEvent = new();
    private readonly ConcurrentDictionary<(Guid, string), DateTimeOffset> feedReads = new();
    private readonly object eventGate = new();

    public NotificationRecord Add(string recipientUserId, string type, string title, string body,
        Guid? sourceEventId = null, Guid? shipmentId = null)
    {
        ArgumentException.ThrowIfNullOrWhiteSpace(recipientUserId);
        ArgumentException.ThrowIfNullOrWhiteSpace(type);
        ArgumentException.ThrowIfNullOrWhiteSpace(title);
        if (sourceEventId is null)
            return Create();

        lock (eventGate)
        {
            var eventRecipient = (sourceEventId.Value, recipientUserId);
            if (notificationIdsByEvent.TryGetValue(eventRecipient, out var existingId))
                return notifications[existingId];
            var entry = Create();
            notificationIdsByEvent.Add(eventRecipient, entry.Id);
            return entry;
        }

        NotificationRecord Create()
        {
            var entry = new NotificationRecord(Guid.NewGuid(), recipientUserId, type, title, body,
                clock.GetUtcNow(), SourceEventId: sourceEventId, ShipmentId: shipmentId);
            notifications[entry.Id] = entry;
            return entry;
        }
    }

    public NotificationPage ListFor(string recipientUserId, int page, int size, bool carrierFeed = false)
    {
        var owned = notifications.Values
            .Where(item => string.Equals(item.RecipientUserId, recipientUserId, StringComparison.Ordinal) || (carrierFeed && item.RecipientUserId == "@carriers"))
            .Select(item => item.RecipientUserId == "@carriers" ? item with { RecipientUserId = recipientUserId, ReadAt = feedReads.TryGetValue((item.Id, recipientUserId), out var read) ? read : null } : item)
            .OrderByDescending(item => item.CreatedAt)
            .ThenByDescending(item => item.Id)
            .ToArray();
        var offset = (long)page * size;
        var items = offset >= owned.Length
            ? []
            : owned.Skip((int)offset).Take(size).ToArray();
        return new NotificationPage(items, page, size, owned.Length);
    }

    public bool MarkRead(Guid id, string recipientUserId, bool carrierFeed = false)
    {
        while (notifications.TryGetValue(id, out var current))
        {
            if (carrierFeed && current.RecipientUserId == "@carriers")
            {
                feedReads.TryAdd((id, recipientUserId), clock.GetUtcNow());
                return true;
            }
            if (!string.Equals(current.RecipientUserId, recipientUserId, StringComparison.Ordinal))
                return false;
            if (current.ReadAt is not null)
                return true;
            if (notifications.TryUpdate(id, current with { ReadAt = clock.GetUtcNow() }, current))
                return true;
        }
        return false;
    }
}
