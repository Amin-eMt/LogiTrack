using LogiTrack.NotificationService.Notifications;
using LogiTrack.NotificationService.Controllers;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;
using System.Security.Claims;
using System.Text.Json;

var store = new InMemoryNotificationStore(TimeProvider.System);
var first = store.Add("owner", "ShipmentAssigned", "Mission affectée", "Un chauffeur est affecté.");
var second = store.Add("owner", "TransportStarted", "Transport démarré", "Le transport a commencé.");
var foreign = store.Add("other", "ShipmentAssigned", "Autre expédition", "Notification privée.");

var firstPage = store.ListFor("owner", 0, 1);
Check(firstPage.TotalItems == 2 && firstPage.Items.Count == 1 && firstPage.Items[0].Id == second.Id,
    "owner sees first page ordered by creation");
var nextPage = store.ListFor("owner", 1, 1);
Check(nextPage.TotalItems == 2 && nextPage.Items.Single().Id == first.Id,
    "owner sees second page");
Check(store.ListFor("other", 0, 20).Items.Single().Id == foreign.Id,
    "other account sees only its own notification");
Check(!store.MarkRead(foreign.Id, "owner"), "owner cannot mark another account's notification");
Check(store.MarkRead(first.Id, "owner"), "owner marks its notification as read");
var readAt = store.ListFor("owner", 1, 1).Items.Single().ReadAt;
Check(readAt is not null && store.MarkRead(first.Id, "owner") &&
    store.ListFor("owner", 1, 1).Items.Single().ReadAt == readAt,
    "repeated mark-read preserves the original timestamp");
Check(!store.MarkRead(Guid.NewGuid(), "owner"), "unknown notification stays hidden");
var eventId = Guid.NewGuid();
var repeated = await Task.WhenAll(Enumerable.Range(0, 20).Select(_ => Task.Run(() =>
    store.Add("owner", "ShipmentAssigned", "Mission affectée", "Message de test.", eventId))));
Check(repeated.Select(item => item.Id).Distinct().Count() == 1 &&
    store.ListFor("owner", 0, 20).TotalItems == 3,
    "repeated event creates one notification even under concurrent processing");
var sameEventForOther = store.Add("other", "ShipmentAssigned", "Mission affectée",
    "Message de test.", eventId);
Check(sameEventForOther.Id != repeated[0].Id &&
    store.ListFor("other", 0, 20).TotalItems == 2 &&
    store.Add("other", "ShipmentAssigned", "Mission affectée", "Message de test.", eventId).Id
        == sameEventForOther.Id,
    "one event can notify two recipients without duplicating either notification");
var eventStore = new InMemoryNotificationStore(TimeProvider.System);
var handler = new ShipmentAssignedNotificationHandler(eventStore);
var assignedEventId = Guid.NewGuid();
var assignedBody = JsonSerializer.SerializeToUtf8Bytes(new
{
    shipmentId = Guid.NewGuid(), driverUserId = "driver-keycloak-sub", vehiclePlate = "A-123",
    status = "ASSIGNED"
});
Check(handler.Handle("ShipmentAssigned", assignedEventId.ToString(), assignedBody),
    "Java ShipmentAssigned payload creates a notification");
Check(handler.Handle("ShipmentAssigned", assignedEventId.ToString(), assignedBody) &&
    eventStore.ListFor("driver-keycloak-sub", 0, 20).TotalItems == 1,
    "redelivered Java event is deduplicated");
Check(eventStore.ListFor("owner", 0, 20).TotalItems == 0 &&
    eventStore.ListFor("driver-keycloak-sub", 0, 20).Items.Single().SourceEventId == assignedEventId,
    "only the assigned driver receives the notification");
var acceptedOfferBody = JsonSerializer.SerializeToUtf8Bytes(new { carrierUserId = "carrier-keycloak-sub" });
Check(handler.Handle("OfferAccepted", Guid.NewGuid().ToString(), acceptedOfferBody) &&
    eventStore.ListFor("carrier-keycloak-sub", 0, 20).Items.Single().Type == "OfferAccepted",
    "accepted offer notifies the carrier");
var wrongStatusBody = JsonSerializer.SerializeToUtf8Bytes(new
{
    shipmentId = Guid.NewGuid(), driverUserId = "driver-keycloak-sub", status = "CANCELLED"
});
try
{
    handler.Handle("ShipmentAssigned", Guid.NewGuid().ToString(), wrongStatusBody);
    throw new Exception("ShipmentAssigned with wrong status was accepted.");
}
catch (InvalidDataException)
{
    Check(eventStore.ListFor("driver-keycloak-sub", 0, 20).TotalItems == 1,
        "non-assigned shipment does not notify the driver");
}
try
{
    handler.Handle("ShipmentAssigned", "invalid-id", assignedBody);
    throw new Exception("Invalid event ID was accepted.");
}
catch (InvalidDataException)
{
    Check(eventStore.ListFor("driver-keycloak-sub", 0, 20).TotalItems == 1,
        "malformed ShipmentAssigned is rejected without creating a notification");
}
var ownerApi = ControllerFor("owner");
Check(ownerApi.List().Result is OkObjectResult { Value: NotificationPage ownerPage } &&
    ownerPage.TotalItems == 3, "HTTP controller lists the authenticated owner's notifications");
Check(ownerApi.MarkRead(foreign.Id) is NotFoundResult,
    "HTTP controller hides another account's notification");
Check(ownerApi.MarkRead(first.Id) is NoContentResult,
    "HTTP controller marks the owner's notification as read");
var feed = new InMemoryNotificationStore(TimeProvider.System);
var feedHandler = new ShipmentAssignedNotificationHandler(feed);
var requestEvent = Guid.NewGuid().ToString();
feedHandler.Handle("ShipmentRequestCreated", requestEvent,
    JsonSerializer.SerializeToUtf8Bytes(new { clientUserId = "request-owner" }));
Check(feed.ListFor("request-owner", 0, 20).TotalItems == 1, "request owner receives confirmation");
Check(feed.ListFor("unrelated-client", 0, 20).TotalItems == 0, "client cannot read carrier feed");
var feedItem = feed.ListFor("carrier-one", 0, 20, true).Items.Single();
Check(!feed.MarkRead(feedItem.Id, "unrelated-client"), "client cannot mark carrier feed read");
Check(feed.MarkRead(feedItem.Id, "carrier-one", true), "carrier can read public request notification");
Check(feed.ListFor("carrier-two", 0, 20, true).Items.Single().ReadAt is null, "feed read status is private per carrier");
feedHandler.Handle("OfferCreated", Guid.NewGuid().ToString(),
    JsonSerializer.SerializeToUtf8Bytes(new { clientUserId = "request-owner" }));
Check(feed.ListFor("request-owner", 0, 20).TotalItems == 2, "offer notifies request owner");
var acceptedEventId = Guid.NewGuid();
var acceptedBody = JsonSerializer.SerializeToUtf8Bytes(new { carrierUserId = "carrier-one" });
Check(feedHandler.Handle("OfferAccepted", acceptedEventId.ToString(), acceptedBody),
    "accepted offer notifies the carrier");
Check(feedHandler.Handle("OfferAccepted", acceptedEventId.ToString(), acceptedBody) &&
    feed.ListFor("carrier-one", 0, 20, true).Items.Count(item => item.Type == "OfferAccepted") == 1,
    "accepted-offer notification is idempotent");
Console.WriteLine("Notification store smoke passed.");

NotificationsController ControllerFor(string subject)
{
    var identity = new ClaimsIdentity([new Claim("sub", subject)], "test");
    return new NotificationsController(store)
    {
        ControllerContext = new ControllerContext
        {
            HttpContext = new DefaultHttpContext { User = new ClaimsPrincipal(identity) }
        }
    };
}

static void Check(bool condition, string scenario)
{
    if (!condition)
        throw new Exception($"Notification store smoke failed: {scenario}");
    Console.WriteLine($"{scenario}: passed");
}
