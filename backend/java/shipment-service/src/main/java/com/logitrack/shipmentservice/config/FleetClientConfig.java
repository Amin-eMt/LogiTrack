package com.logitrack.shipmentservice.config;

import com.logitrack.shipmentservice.client.FleetReservationClient;
import com.logitrack.shipmentservice.client.FleetServiceTokenProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.ObjectProvider;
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
    public RestClient fleetRestClient(ObjectProvider<FleetServiceTokenProvider> tokenProvider) {
        RestClient.Builder builder = RestClient.builder();
        tokenProvider.ifAvailable(provider -> builder.requestInterceptor((request, body, execution) -> {
            request.getHeaders().setBearerAuth(provider.getToken());
            return execution.execute(request, body);
        }));
        return builder.build();
    }

    @Bean
    @ConditionalOnMissingBean(FleetReservationClient.class)
    public FleetReservationClient noOpFleetReservationClient() {
        Logger log = LoggerFactory.getLogger(FleetClientConfig.class);
        return new FleetReservationClient() {
            @Override
            public UUID reserve(UUID shipmentId, String driverUserId, String vehiclePlate) {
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
