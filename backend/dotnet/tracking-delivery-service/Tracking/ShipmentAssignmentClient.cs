using System.Net;
using System.Net.Http.Headers;
using System.Text.Json;

namespace LogiTrack.TrackingDelivery.Tracking;

public sealed record ShipmentAssignment(
    Guid ShipmentId, string DriverUserId, string Status, string? ClientUserId = null);

public interface IShipmentAssignmentClient
{
    Task<ShipmentAssignment?> FindAsync(Guid shipmentId, CancellationToken cancellationToken);
}

public sealed class ShipmentDependencyException : Exception
{
    public ShipmentDependencyException(string message, Exception? inner = null) : base(message, inner) { }
}

public sealed class ShipmentAssignmentClient(
    HttpClient httpClient, IConfiguration configuration, IHostEnvironment environment) : IShipmentAssignmentClient
{
    private static readonly JsonSerializerOptions JsonOptions = new(JsonSerializerDefaults.Web);

    public async Task<ShipmentAssignment?> FindAsync(Guid shipmentId, CancellationToken cancellationToken)
    {
        var clientId = configuration["Shipment:ClientId"];
        var clientSecret = configuration["Shipment:ClientSecret"];
        var authority = configuration["Keycloak:Authority"];
        var baseUrl = configuration["Shipment:BaseUrl"];
        if (string.IsNullOrWhiteSpace(clientId) || string.IsNullOrWhiteSpace(clientSecret) ||
            string.IsNullOrWhiteSpace(authority) || !Uri.TryCreate(baseUrl, UriKind.Absolute, out var baseUri) ||
            (baseUri.Scheme != Uri.UriSchemeHttps &&
                !(baseUri.Scheme == Uri.UriSchemeHttp && environment.IsDevelopment() && baseUri.IsLoopback)))
            throw new ShipmentDependencyException("Shipment service credentials or URL are not configured.");

        try
        {
            using var form = new FormUrlEncodedContent(new Dictionary<string, string>
            {
                ["grant_type"] = "client_credentials",
                ["client_id"] = clientId,
                ["client_secret"] = clientSecret
            });
            using var tokenResponse = await httpClient.PostAsync(
                $"{authority.TrimEnd('/')}/protocol/openid-connect/token", form, cancellationToken);
            if (!tokenResponse.IsSuccessStatusCode)
                throw new ShipmentDependencyException("Keycloak refused the Tracking service account.");

            using var tokenDocument = JsonDocument.Parse(await tokenResponse.Content.ReadAsStreamAsync(cancellationToken));
            var accessToken = tokenDocument.RootElement.GetProperty("access_token").GetString();
            if (string.IsNullOrWhiteSpace(accessToken))
                throw new ShipmentDependencyException("Keycloak did not return a service token.");

            using var request = new HttpRequestMessage(HttpMethod.Get,
                new Uri(new Uri(baseUri.ToString().TrimEnd('/') + "/"),
                    $"internal/shipments/{shipmentId:D}/assignment"));
            request.Headers.Authorization = new AuthenticationHeaderValue("Bearer", accessToken);
            using var response = await httpClient.SendAsync(request, cancellationToken);
            if (response.StatusCode == HttpStatusCode.NotFound)
                return null;
            if (!response.IsSuccessStatusCode)
                throw new ShipmentDependencyException("Shipment refused the internal assignment lookup.");

            var assignment = await JsonSerializer.DeserializeAsync<ShipmentAssignment>(
                await response.Content.ReadAsStreamAsync(cancellationToken), JsonOptions, cancellationToken);
            if (assignment is null || assignment.ShipmentId != shipmentId ||
                string.IsNullOrWhiteSpace(assignment.DriverUserId) || string.IsNullOrWhiteSpace(assignment.Status) ||
                string.IsNullOrWhiteSpace(assignment.ClientUserId))
                throw new ShipmentDependencyException("Shipment returned an invalid assignment.");
            return assignment;
        }
        catch (ShipmentDependencyException) { throw; }
        catch (Exception ex) when (!cancellationToken.IsCancellationRequested &&
            ex is (HttpRequestException or JsonException or KeyNotFoundException or TaskCanceledException))
        {
            throw new ShipmentDependencyException("Shipment assignment lookup is unavailable.", ex);
        }
    }
}
