using Microsoft.AspNetCore.Mvc;

namespace TrackingDeliveryService.Controllers;

[ApiController]
[Route("health")]
public sealed class HealthController : ControllerBase
{
    [HttpGet]
    public IActionResult Get() => Ok(new { status = "healthy" });
}
