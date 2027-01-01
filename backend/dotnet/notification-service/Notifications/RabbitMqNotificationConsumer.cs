using System.Text;
using RabbitMQ.Client;

namespace LogiTrack.NotificationService.Notifications;

public sealed class RabbitMqNotificationConsumer(
    IConfiguration configuration,
    ShipmentAssignedNotificationHandler handler,
    ILogger<RabbitMqNotificationConsumer> logger) : BackgroundService
{
    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        if (!configuration.GetValue<bool>("RabbitMq:Enabled"))
        {
            logger.LogInformation("RabbitMQ notification consumer is disabled.");
            return;
        }

        var host = configuration["RabbitMq:Host"];
        var username = configuration["RabbitMq:Username"];
        var password = configuration["RabbitMq:Password"];
        var queue = configuration["RabbitMq:Queue"] ?? "notification.events";
        if (string.IsNullOrWhiteSpace(host) || string.IsNullOrWhiteSpace(username) ||
            string.IsNullOrWhiteSpace(password) || string.IsNullOrWhiteSpace(queue))
            throw new InvalidOperationException("RabbitMq Host, Username, Password and Queue are required when enabled.");

        var factory = new ConnectionFactory
        {
            HostName = host,
            Port = configuration.GetValue<int?>("RabbitMq:Port") ?? 5672,
            UserName = username,
            Password = password
        };

        while (!stoppingToken.IsCancellationRequested)
        {
            try
            {
                await using var connection = await factory.CreateConnectionAsync(stoppingToken);
                await using var channel = await connection.CreateChannelAsync(cancellationToken: stoppingToken);
                logger.LogInformation("RabbitMQ notification consumer connected to queue {Queue}.", queue);

                while (!stoppingToken.IsCancellationRequested)
                {
                    var message = await channel.BasicGetAsync(queue, autoAck: false, stoppingToken);
                    if (message is null)
                    {
                        await Task.Delay(TimeSpan.FromSeconds(1), stoppingToken);
                        continue;
                    }

                    try
                    {
                        var headers = message.BasicProperties.Headers;
                        var eventType = Header(headers, "x-logitrack.event-type");
                        var eventId = Header(headers, "x-logitrack.event-id");
                        var handled = handler.Handle(eventType, eventId, message.Body);
                        await channel.BasicAckAsync(message.DeliveryTag, multiple: false, stoppingToken);
                        if (handled)
                            logger.LogInformation("Processed {EventType} event {EventId}.", eventType, eventId);
                    }
                    catch (Exception exception) when (exception is not OperationCanceledException)
                    {
                        // Conserver le message pour correction ; la déduplication couvre une nouvelle livraison.
                        logger.LogError(exception, "Notification message could not be processed; it will be retried.");
                        await channel.BasicNackAsync(message.DeliveryTag, multiple: false, requeue: true, stoppingToken);
                        await Task.Delay(TimeSpan.FromSeconds(5), stoppingToken);
                    }
                }
            }
            catch (OperationCanceledException) when (stoppingToken.IsCancellationRequested)
            {
                break;
            }
            catch (Exception exception)
            {
                logger.LogWarning(exception, "RabbitMQ notification consumer disconnected; retrying.");
                await Task.Delay(TimeSpan.FromSeconds(5), stoppingToken);
            }
        }
    }

    private static string? Header(IDictionary<string, object?>? headers, string name)
    {
        if (headers is null || !headers.TryGetValue(name, out var value))
            return null;
        return value switch
        {
            byte[] bytes => Encoding.UTF8.GetString(bytes),
            ReadOnlyMemory<byte> bytes => Encoding.UTF8.GetString(bytes.Span),
            _ => value?.ToString()
        };
    }
}
