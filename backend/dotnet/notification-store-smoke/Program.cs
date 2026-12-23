using LogiTrack.NotificationService.Notifications;
using LogiTrack.NotificationService.Controllers;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;
using System.Security.Claims;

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
var ownerApi = ControllerFor("owner");
Check(ownerApi.List().Result is OkObjectResult { Value: NotificationPage ownerPage } &&
    ownerPage.TotalItems == 2, "HTTP controller lists the authenticated owner's notifications");
Check(ownerApi.MarkRead(foreign.Id) is NotFoundResult,
    "HTTP controller hides another account's notification");
Check(ownerApi.MarkRead(first.Id) is NoContentResult,
    "HTTP controller marks the owner's notification as read");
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
