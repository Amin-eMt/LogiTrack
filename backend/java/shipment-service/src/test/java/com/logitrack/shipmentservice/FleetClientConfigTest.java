package com.logitrack.shipmentservice;

import com.logitrack.shipmentservice.config.FleetClientConfig;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FleetClientConfigTest {
    @Test
    void jwtModeCannotUseTheOfflineReservationClient() {
        var config = new FleetClientConfig();
        assertThatThrownBy(() -> config.noOpFleetReservationClient(true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Fleet reservation must be enabled");
        assertThat(config.noOpFleetReservationClient(false)).isNotNull();
    }
}
