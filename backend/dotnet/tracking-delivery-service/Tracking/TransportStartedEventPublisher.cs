using System.Text.Json;
using RabbitMQ.Client;

namespace LogiTrack.TrackingDelivery.Tracking;

public sealed class TransportStartedEventPublisher(
    IConfiguration configuration,
    ILogger<TransportStartedEventPublisher> logger)
{
    private static readonly JsonSerializerOptions JsonOptions = new(JsonSerializerDefaults.Web);

    public async Task PublishAsync(ShipmentAssignment assignment, CancellationToken cancellationToken)
    {
        var host = configuration["RabbitMq:Host"];
        var username = configuration["RabbitMq:Username"];
        var password = configuration["RabbitMq:Password"];
        if (string.IsNullOrWhiteSpace(host) || string.IsNullOrWhiteSpace(username) ||
            string.IsNullOrWhiteSpace(password))
            throw new InvalidOperationException("RabbitMQ n'est pas configuré pour publier TransportStarted.");

        var eventId = assignment.ShipmentId;
        var payload = JsonSerializer.SerializeToUtf8Bytes(new
        {
            shipmentId = assignment.ShipmentId,
            startedAt = DateTimeOffset.UtcNow,
            driverUserId = assignment.DriverUserId,
            clientUserId = assignment.ClientUserId
        }, JsonOptions);
        var factory = new ConnectionFactory
        {
            HostName = host,
            Port = configuration.GetValue<int?>("RabbitMq:Port") ?? 5672,
            UserName = username,
            Password = password
        };

        await using var connection = await factory.CreateConnectionAsync(cancellationToken);
        await using var channel = await connection.CreateChannelAsync(cancellationToken: cancellationToken);
        var properties = new BasicProperties
        {
            Persistent = true,
            MessageId = eventId.ToString("D"),
            Type = "TransportStarted",
            Headers = new Dictionary<string, object?>
            {
                ["x-logitrack.event-id"] = eventId.ToString("D"),
                ["x-logitrack.event-type"] = "TransportStarted",
                ["x-logitrack.schema-version"] = "1.0"
            }
        };
        await channel.BasicPublishAsync("logitrack.events", "shipment.transportstarted",
            mandatory: false, properties, payload, cancellationToken);
        logger.LogInformation("Published TransportStarted for shipment {ShipmentId}.", assignment.ShipmentId);
    }
}
