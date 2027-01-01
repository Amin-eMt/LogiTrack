using System.ComponentModel.DataAnnotations;
using LogiTrack.TrackingDelivery.Tracking;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace LogiTrack.TrackingDelivery.Controllers;

public sealed class ReportIncidentRequest
{
    [Required]
    public Guid? ShipmentId { get; init; }

    [Required, StringLength(64, MinimumLength = 1)]
    public string Type { get; init; } = string.Empty;

    [Required, StringLength(2000, MinimumLength = 1)]
    public string Description { get; init; } = string.Empty;
}

[ApiController]
[Route("api/incidents")]
public sealed class IncidentsController(IncidentService incidents) : ControllerBase
{
    [HttpPost]
    [Authorize(Roles = "driver")]
    public async Task<IActionResult> Report(
        [FromBody] ReportIncidentRequest request, CancellationToken cancellationToken)
    {
        var subject = User.FindFirst("sub")?.Value;
        if (string.IsNullOrWhiteSpace(subject))
            return Forbid();

        if (string.IsNullOrWhiteSpace(request.Type) || string.IsNullOrWhiteSpace(request.Description))
            return ValidationProblem("Le type et la description sont obligatoires.");

        if (request.ShipmentId is null || request.ShipmentId == Guid.Empty)
            return ValidationProblem("L'identifiant de l'expédition est obligatoire.");

        try
        {
            var (result, incident) = await incidents.ReportAsync(
                request.ShipmentId.Value, subject, request.Type, request.Description, cancellationToken);
            return result switch
            {
                IncidentCreateResult.Created => CreatedAtAction(
                    nameof(Get), new { id = incident!.Id }, incident),
                IncidentCreateResult.NotFound => NotFound(),
                IncidentCreateResult.Forbidden => Forbid(),
                _ => Problem(statusCode: StatusCodes.Status409Conflict, title: "Mission inactive")
            };
        }
        catch (ShipmentDependencyException)
        {
            return Problem(statusCode: StatusCodes.Status503ServiceUnavailable,
                title: "Affectation indisponible");
        }
    }

    [HttpGet("{id:guid}")]
    [Authorize(Roles = "driver,client,admin")]
    public async Task<IActionResult> Get(Guid id, CancellationToken cancellationToken)
    {
        var subject = User.FindFirst("sub")?.Value;
        if (string.IsNullOrWhiteSpace(subject))
            return Forbid();

        try
        {
            var result = await incidents.GetAsync(id, subject,
                User.IsInRole("driver"), User.IsInRole("client"), User.IsInRole("admin"), cancellationToken);
            return result.Status switch
            {
                IncidentLookupStatus.Found => Ok(result.Incident),
                IncidentLookupStatus.Forbidden => Forbid(),
                _ => NotFound()
            };
        }
        catch (ShipmentDependencyException)
        {
            return Problem(statusCode: StatusCodes.Status503ServiceUnavailable,
                title: "Affectation indisponible");
        }
    }
}
