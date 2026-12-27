using LogiTrack.TrackingDelivery.Tracking;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace LogiTrack.TrackingDelivery.Controllers;

public sealed record ConfirmDeliveryRequest(string Token);

[ApiController]
[Route("api/deliveries/{shipmentId:guid}")]
public sealed class DeliveriesController(DeliveryService deliveries) : ControllerBase
{
    [HttpPost("qr-token")]
    [Authorize(Roles = "client")]
    public async Task<IActionResult> IssueQr(Guid shipmentId, CancellationToken cancellationToken)
    {
        var subject = User.FindFirst("sub")?.Value;
        if (string.IsNullOrWhiteSpace(subject))
            return Forbid();

        try
        {
            var (result, qr) = await deliveries.IssueQrAsync(shipmentId, subject, cancellationToken);
            return result switch
            {
                DeliveryIssueResult.Issued => Ok(new
                {
                    shipmentId,
                    token = qr!.Token,
                    expiresAtUtc = qr.ExpiresAtUtc
                }),
                DeliveryIssueResult.NotFound => NotFound(),
                DeliveryIssueResult.Forbidden => Forbid(),
                _ => Conflict()
            };
        }
        catch (ShipmentDependencyException)
        {
            return StatusCode(StatusCodes.Status503ServiceUnavailable);
        }
    }

    [HttpPost("confirm")]
    [Authorize(Roles = "driver")]
    public async Task<IActionResult> Confirm(
        Guid shipmentId, [FromBody] ConfirmDeliveryRequest request, CancellationToken cancellationToken)
    {
        var subject = User.FindFirst("sub")?.Value;
        if (string.IsNullOrWhiteSpace(subject))
            return Forbid();

        try
        {
            var result = await deliveries.ConfirmAsync(
                shipmentId, subject, request.Token, cancellationToken);
            return result switch
            {
                DeliveryConfirmResult.Confirmed => NoContent(),
                DeliveryConfirmResult.NotFound => NotFound(),
                DeliveryConfirmResult.Forbidden => Forbid(),
                DeliveryConfirmResult.InvalidToken => BadRequest(),
                _ => Conflict()
            };
        }
        catch (ShipmentDependencyException)
        {
            return StatusCode(StatusCodes.Status503ServiceUnavailable);
        }
    }

    [HttpGet("proof")]
    [Authorize(Roles = "driver,client")]
    public async Task<IActionResult> GetProof(Guid shipmentId, CancellationToken cancellationToken)
    {
        var subject = User.FindFirst("sub")?.Value;
        if (string.IsNullOrWhiteSpace(subject))
            return Forbid();

        try
        {
            var result = await deliveries.GetProofAsync(
                shipmentId, subject, User.IsInRole("driver"), cancellationToken);
            return result.Result switch
            {
                DeliveryProofResult.Found => Ok(result.Proof),
                DeliveryProofResult.Forbidden => Forbid(),
                _ => NotFound()
            };
        }
        catch (ShipmentDependencyException)
        {
            return StatusCode(StatusCodes.Status503ServiceUnavailable);
        }
    }
}
