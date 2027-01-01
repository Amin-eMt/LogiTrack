package com.logitrack.shipmentservice.config;

import com.logitrack.shipmentservice.client.FleetReservationClient;
import com.logitrack.shipmentservice.client.FleetAccessTokenProvider;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.util.UUID;

/**
 * Câblage du client de réservation flotte.
 *
 * <ul>
 *   <li>Quand {@code logitrack.fleet.reservation.enabled=true}, un {@link RestClient}
 *       dédié est fourni et {@code HttpFleetReservationClient} (voir client) prend le relais.</li>
 *   <li>Sinon, un client « no-op » par défaut est exposé : l'acceptation d'offre reste
 *       testable hors-ligne (build, tests, démarrage local sans service Fleet), et une
 *       réservation réelle n'est pas simulée en production si l'activation est oubliée.</li>
 * </ul>
 */
@Configuration
public class FleetClientConfig {

    @Bean
    @ConditionalOnProperty(name = "logitrack.fleet.reservation.enabled", havingValue = "true")
    public RestClient fleetRestClient(
            @Value("${security.oauth2.enabled:false}") boolean secured,
            @Value("${logitrack.fleet.oauth2.token-uri:}") String tokenUri,
            @Value("${logitrack.fleet.oauth2.client-id:}") String clientId,
            @Value("${logitrack.fleet.oauth2.client-secret:}") String clientSecret) {
        var builder = RestClient.builder();
        if (secured || !tokenUri.isBlank()) {
            if (tokenUri.isBlank() || clientId.isBlank() || clientSecret.isBlank()) {
                throw new IllegalStateException("Fleet client credentials must be configured when JWT validation is enabled");
            }
            var provider = new FleetAccessTokenProvider(RestClient.create(), tokenUri, clientId, clientSecret);
            builder.requestInterceptor((request, body, execution) -> {
                request.getHeaders().setBearerAuth(provider.accessToken());
                return execution.execute(request, body);
            });
        }
        return builder.build();
    }

    @Bean
    @ConditionalOnMissingBean(FleetReservationClient.class)
    public FleetReservationClient noOpFleetReservationClient(
            @Value("${security.oauth2.enabled:false}") boolean secured) {
        if (secured) {
            throw new IllegalStateException(
                    "Fleet reservation must be enabled when JWT security is enabled");
        }
        Logger log = LoggerFactory.getLogger(FleetClientConfig.class);
        return new FleetReservationClient() {
            @Override
            public String vehiclePlateForCarrier(String carrierUserId) {
                return "LOCAL-TEST"; // Profil hors ligne uniquement, sans réservation réelle.
            }

            @Override
            public VehicleDetails vehicleDetailsForCarrier(String carrierUserId) {
                return new VehicleDetails("LOCAL-TEST", Integer.MAX_VALUE);
            }

            @Override
            public UUID reserve(UUID shipmentId, String driverUserId, String vehiclePlate, String carrierUserId, int weightKg) {
                log.info("Fleet reservation disabled: skip driver/vehicle reservation for shipment {}", shipmentId);
                return UUID.randomUUID();
            }

            @Override
            public void release(UUID shipmentId) {
                log.info("Fleet reservation disabled: skip release for shipment {}", shipmentId);
            }
        };
    }
}
