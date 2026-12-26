package com.logitrack.shipmentservice.dto;

/** The offer identifier is supplied by the route. Fleet resources are resolved by Shipment. */
public class AcceptOfferDto {
    private String offerId;

    public String getOfferId() { return offerId; }
    public void setOfferId(String offerId) { this.offerId = offerId; }
}
