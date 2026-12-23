using System.Text.Json;
using LogiTrack.NotificationService.Notifications;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.Logging.Abstractions;
using RabbitMQ.Client;

var host = Environment.GetEnvironmentVariable("LOGITRACK_SMOKE_RABBITMQ_HOST") ?? "localhost";
var port = int.Parse(Environment.GetEnvironmentVariable("LOGITRACK_SMOKE_RABBITMQ_PORT") ?? "5672");
var username = Environment.GetEnvironmentVariable("LOGITRACK_SMOKE_RABBITMQ_USER")
    ?? throw new InvalidOperationException("Set LOGITRACK_SMOKE_RABBITMQ_USER.");
var password = Environment.GetEnvironmentVariable("LOGITRACK_SMOKE_RABBITMQ_PASSWORD")
    ?? throw new InvalidOperationException("Set LOGITRACK_SMOKE_RABBITMQ_PASSWORD.");
var queue = "logitrack.notification.smoke." + Guid.NewGuid().ToString("N");
var factory = new ConnectionFactory { HostName = host, Port = port, UserName = username, Password = password };
await using var connection = await factory.CreateConnectionAsync();
await using var channel = await connection.CreateChannelAsync();
await channel.QueueDeclareAsync(queue, durable: false, exclusive: false, autoDelete: false);

var config = new ConfigurationBuilder().AddInMemoryCollection(new Dictionary<string, string?>
{
    ["RabbitMq:Enabled"] = "true",
    ["RabbitMq:Host"] = host,
    ["RabbitMq:Port"] = port.ToString(),
    ["RabbitMq:Username"] = username,
    ["RabbitMq:Password"] = password,
    ["RabbitMq:Queue"] = queue
}).Build();
var store = new InMemoryNotificationStore(TimeProvider.System);
var consumer = new RabbitMqNotificationConsumer(config,
    new ShipmentAssignedNotificationHandler(store), NullLogger<RabbitMqNotificationConsumer>.Instance);
try
{
    await consumer.StartAsync(CancellationToken.None);
    var eventId = Guid.NewGuid();
    var properties = new BasicProperties
    {
        Headers = new Dictionary<string, object?>
        {
            ["x-logitrack.event-id"] = eventId.ToString(),
            ["x-logitrack.event-type"] = "ShipmentAssigned"
        },
        ContentType = "application/json"
    };
    var body = JsonSerializer.SerializeToUtf8Bytes(new
    {
        shipmentId = Guid.NewGuid(), shipmentRequestId = Guid.NewGuid(),
        acceptedOfferId = Guid.NewGuid(), driverUserId = "driver-smoke-sub",
        vehiclePlate = "SMOKE-1", status = "ASSIGNED", reservationId = Guid.NewGuid(),
        occurredAt = DateTime.UtcNow
    });
    await channel.BasicPublishAsync("", queue, mandatory: false, properties, body);
    await channel.BasicPublishAsync("", queue, mandatory: false, properties, body);

    using var timeout = new CancellationTokenSource(TimeSpan.FromSeconds(20));
    while (store.ListFor("driver-smoke-sub", 0, 20).TotalItems != 1 ||
           (await channel.QueueDeclarePassiveAsync(queue, timeout.Token)).MessageCount != 0)
    {
        await Task.Delay(200, timeout.Token);
    }

    var notification = store.ListFor("driver-smoke-sub", 0, 20).Items.Single();
    if (notification.SourceEventId != eventId || notification.Type != "ShipmentAssigned")
        throw new Exception("RabbitMQ notification does not match the source event.");
    Console.WriteLine("RabbitMQ ShipmentAssigned delivery, ack and dedup passed.");
}
finally
{
    await consumer.StopAsync(CancellationToken.None);
    await channel.QueueDeleteAsync(queue);
}
