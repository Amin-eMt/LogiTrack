using LogiTrack.NotificationService.Notifications;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace LogiTrack.NotificationService.Controllers;

[ApiController]
[Authorize]
[Route("api/notifications")]
public sealed class NotificationsController(InMemoryNotificationStore notifications) : ControllerBase
{
    private bool CarrierFeed => User.IsInRole("carrier") || User.IsInRole("transporteur");

    [HttpGet]
    public ActionResult<NotificationPage> List([FromQuery] int page = 0, [FromQuery] int size = 20)
    {
        if (page < 0 || size is < 1 or > 100)
        {
            ModelState.AddModelError("pagination", "page doit être positif ou nul et size entre 1 et 100.");
            return ValidationProblem(ModelState);
        }

        var subject = User.FindFirst("sub")?.Value;
        if (string.IsNullOrWhiteSpace(subject))
            return Forbid();
        return Ok(notifications.ListFor(subject, page, size, CarrierFeed));
    }

    [HttpPut("{id:guid}/read")]
    public IActionResult MarkRead(Guid id)
    {
        var subject = User.FindFirst("sub")?.Value;
        if (string.IsNullOrWhiteSpace(subject))
            return Forbid();
        return notifications.MarkRead(id, subject, CarrierFeed) ? NoContent() : NotFound();
    }
}
