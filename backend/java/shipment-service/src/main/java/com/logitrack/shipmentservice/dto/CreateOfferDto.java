package com.logitrack.shipmentservice.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public class CreateOfferDto {

    @NotBlank
    private String carrierUserId;

    @NotNull
    private String requestId;

    @Positive
    @NotNull
    private BigDecimal price;

    @Positive
    @NotNull
    private Integer estimatedDeliveryDays;

    public String getCarrierUserId() {
        return carrierUserId;
    }

    public void setCarrierUserId(String carrierUserId) {
        this.carrierUserId = carrierUserId;
    }

    public String getRequestId() {
        return requestId;
    }

    public void setRequestId(String requestId) {
        this.requestId = requestId;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public Integer getEstimatedDeliveryDays() {
        return estimatedDeliveryDays;
    }

    public void setEstimatedDeliveryDays(Integer estimatedDeliveryDays) {
        this.estimatedDeliveryDays = estimatedDeliveryDays;
    }
}
