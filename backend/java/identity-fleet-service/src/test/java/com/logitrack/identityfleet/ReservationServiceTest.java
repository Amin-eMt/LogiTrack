package com.logitrack.identityfleet;

import com.logitrack.identityfleet.domain.Chauffeur;
import com.logitrack.identityfleet.domain.Reservation;
import com.logitrack.identityfleet.domain.Transporteur;
import com.logitrack.identityfleet.domain.Utilisateur;
import com.logitrack.identityfleet.domain.Vehicule;
import com.logitrack.identityfleet.dto.ReservationByResourceRequest;
import com.logitrack.identityfleet.dto.CarrierOnboardingRequest;
import com.logitrack.identityfleet.service.CarrierOnboardingService;
import com.logitrack.identityfleet.service.RegistrationProfileService;
import com.logitrack.identityfleet.dto.RegistrationRequest;
import com.logitrack.identityfleet.dto.ReservationRequest;
import com.logitrack.identityfleet.exception.ResourceConflictException;
import com.logitrack.identityfleet.repository.ChauffeurRepository;
import com.logitrack.identityfleet.repository.ReservationRepository;
import com.logitrack.identityfleet.repository.TransporteurRepository;
import com.logitrack.identityfleet.repository.UtilisateurRepository;
import com.logitrack.identityfleet.repository.VehiculeRepository;
import com.logitrack.identityfleet.service.ReservationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Test de la réservation de flotte : une ressource (chauffeur ou véhicule)
 * ne peut pas être réservée deux fois de façon active.
 */
@SpringBootTest
class ReservationServiceTest {

    @DynamicPropertySource
    static void overrideDatasourceProperties(DynamicPropertyRegistry registry) {
        // H2 en mode PostgreSQL + Flyway : le schéma identity_fleet et les tables
        // (dont reservation + index unique V2) sont créés par les migrations.
        // INIT crée le schéma avant toute connexion (H2 n'a pas de CREATE SCHEMA IF NOT EXISTS
        // dans une connection-init-sql, mais le supporte dans la clause INIT de l'URL).
        // DATABASE_TO_LOWER=TRUE : identifiants en minuscules, cohérent avec le mode
        // PostgreSQL (sinon H2 crée IDENTITY_FLEET et identity_fleet en double).
        registry.add("spring.datasource.url",
                () -> "jdbc:h2:mem:logitrack-reservation;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE;MODE=PostgreSQL;INIT=CREATE SCHEMA IF NOT EXISTS identity_fleet");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        // Le code applique le schéma identity_fleet ; on cible ce schéma sur la
        // connexion applicative, sinon H2 cherche dans public par défaut.
        registry.add("spring.datasource.hikari.connection-init-sql", () -> "SET SCHEMA identity_fleet");
    }

    @Autowired UtilisateurRepository utilisateurRepository;
    @Autowired TransporteurRepository transporteurRepository;
    @Autowired ChauffeurRepository chauffeurRepository;
    @Autowired VehiculeRepository vehiculeRepository;
    @Autowired ReservationRepository reservationRepository;
    @Autowired ReservationService reservationService;
    @Autowired CarrierOnboardingService onboarding;
    @Autowired RegistrationProfileService registrationProfiles;
    @Autowired com.logitrack.identityfleet.service.UtilisateurService utilisateurService;
    @Autowired com.logitrack.identityfleet.service.VehiculeService vehiculeService;

    // Le transporteur persisté : ses ressources (chauffeur/véhicule) référencent sa vraie clé.
    private String transporteurId;

    @Test
    void registrationPersistsClientAndCarrierProfiles() {
        var client = new RegistrationRequest("Client", "Test", "client-reg@test.invalid", "test-password-only",
                RegistrationRequest.AccountType.CLIENT, null, null);
        registrationProfiles.create("sub-client-reg", client.email(), client, null);
        assertThat(utilisateurRepository.findByKeycloakSub("sub-client-reg").orElseThrow().getRole())
                .isEqualTo(Utilisateur.Role.CLIENT);
        var carrier = new RegistrationRequest("Carrier", "Test", "carrier-reg@test.invalid", "test-password-only",
                RegistrationRequest.AccountType.TRANSPORTEUR, "REG-123", 2000);
        registrationProfiles.create("sub-carrier-reg", carrier.email(), carrier,
                new com.logitrack.identityfleet.service.RegistrationDocumentCipher.Encrypted("application/pdf", new byte[]{1}, new byte[12]));
        var registered = onboarding.current("sub-carrier-reg");
        assertThat(registered.immatriculation()).isEqualTo("REG-123");
        assertThat(vehiculeRepository.findById(UUID.fromString(registered.vehicleId())).orElseThrow().getCapaciteKg())
                .isEqualTo(2000);
    }

    @Test
    void onboardingLinksVehicleAndDriverToTheSameSubjectAndReservesWithinCapacity() {
        var request = new CarrierOnboardingRequest("  onb-123  ", 1200);
        var result = onboarding.onboard("kc-onboarding", "onboarding@test.invalid", "Carrier", request);
        assertThat(result.immatriculation()).isEqualTo("ONB-123");
        assertThat(onboarding.onboard("kc-onboarding", "onboarding@test.invalid", "Carrier", request))
                .isEqualTo(result);
        assertThat(onboarding.current("kc-onboarding")).isEqualTo(result);
        var user = utilisateurRepository.findByKeycloakSub("kc-onboarding").orElseThrow();
        assertThat(chauffeurRepository.findByUtilisateurId(user.getId().toString()).orElseThrow()
                .getTransporteurId()).isEqualTo(result.carrierId());
        var vehicle = vehiculeRepository.findById(UUID.fromString(result.vehicleId())).orElseThrow();
        assertThat(vehicle.getTransporteurId()).isEqualTo(result.carrierId());
        UUID shipment = UUID.randomUUID();
        assertThatThrownBy(() -> reservationService.reserveByResource(new ReservationByResourceRequest(
                shipment, result.subject(), result.immatriculation(), result.subject(), 1201)))
                .isInstanceOf(ResourceConflictException.class).hasMessageContaining("capacité");
        assertThat(reservationRepository.findByShipmentId(shipment)).isEmpty();
        var reservation = reservationService.reserveByResource(new ReservationByResourceRequest(
                shipment, result.subject(), result.immatriculation(), result.subject(), 1200));
        assertThat(reservation.getVehiculeId()).isEqualTo(vehicle.getId());
        assertThatThrownBy(() -> onboarding.onboard("kc-onboarding", "onboarding@test.invalid", "Carrier",
                new CarrierOnboardingRequest("OTHER-123", 1200)))
                .isInstanceOf(ResourceConflictException.class);
    }

    @Test
    void onboardingRejectsExistingClientAndCannotClaimAnotherVehicle() {
        utilisateurRepository.save(new Utilisateur("kc-onb-client", "onb-client@test.invalid", null, null,
                Utilisateur.Role.CLIENT));
        assertThatThrownBy(() -> onboarding.onboard("kc-onb-client", "onb-client@test.invalid", "Client",
                new CarrierOnboardingRequest("CLIENT-123", 1000))).isInstanceOf(ResourceConflictException.class);
        onboarding.onboard("kc-owner", "owner@test.invalid", "Owner", new CarrierOnboardingRequest("OWN-123", 1000));
        assertThatThrownBy(() -> onboarding.onboard("kc-intruder", "intruder@test.invalid", "Other",
                new CarrierOnboardingRequest("OWN-123", 1000)))
                .isInstanceOf(ResourceConflictException.class);
        assertThat(utilisateurRepository.findByKeycloakSub("kc-intruder")).isEmpty();
    }

    private Chauffeur newChauffeur(String immo, String permis) {
        Utilisateur u = utilisateurRepository.save(
                new Utilisateur("kc-" + immo, "driver" + immo + "@test.fr", "Ch", "A", Utilisateur.Role.CHAUFFEUR));
        Chauffeur c = new Chauffeur(u.getId().toString(), transporteurId, permis);
        return chauffeurRepository.save(c);
    }

    private Vehicule newVehicule(String immo) {
        return vehiculeRepository.save(new Vehicule(transporteurId, immo, "Renault", "T", 25000));
    }

    @Test
    void reservePreventsDoubleAssignment() {
        // Chaîne de référence : un transporteur (référencé par ses ressources).
        Utilisateur tu = utilisateurRepository.save(
                new Utilisateur("kc-carrier", "carrier@test.fr", "Car", "R", Utilisateur.Role.TRANSPORTEUR));
        transporteurId = transporteurRepository
                .save(new Transporteur(tu.getId().toString(), "Transco", "5000000000"))
                .getId().toString();

        Chauffeur c1 = newChauffeur("abc", "CE");
        Vehicule v1 = newVehicule("ABC-1");
        Chauffeur c2 = newChauffeur("def", "CE");
        Vehicule v2 = newVehicule("DEF-2");

        UUID shipment1 = UUID.randomUUID();
        UUID shipment2 = UUID.randomUUID();
        UUID shipment3 = UUID.randomUUID();

        // Réservation initiale réussie.
        Reservation r = reservationService.reserve(new ReservationRequest(shipment1, c1.getId(), v1.getId(), tu.getKeycloakSub()));
        assertThat(r.getStatut()).isEqualTo(Reservation.Statut.ACTIVE);

        // Le chauffeur c1 est déjà réservé -> conflit.
        assertThatThrownBy(() ->
                reservationService.reserve(new ReservationRequest(shipment2, c1.getId(), v2.getId(), tu.getKeycloakSub())))
                .isInstanceOf(ResourceConflictException.class);

        // Le véhicule v1 est déjà réservé -> conflit.
        assertThatThrownBy(() ->
                reservationService.reserve(new ReservationRequest(shipment2, c2.getId(), v1.getId(), tu.getKeycloakSub())))
                .isInstanceOf(ResourceConflictException.class);

        // La même expédition ne peut pas être réservée deux fois.
        assertThatThrownBy(() ->
                reservationService.reserve(new ReservationRequest(shipment1, c2.getId(), v2.getId(), tu.getKeycloakSub())))
                .isInstanceOf(ResourceConflictException.class);

        // Après libération, c1 et v1 sont de nouveau réservables.
        reservationService.release(shipment1);
        Reservation r2 = reservationService.reserve(new ReservationRequest(shipment3, c1.getId(), v1.getId(), tu.getKeycloakSub()));
        assertThat(r2.getStatut()).isEqualTo(Reservation.Statut.ACTIVE);

        // La réservation initiale est passée à l'état RELEASED dans la base
        // (on re-charge l'entité depuis la base : l'objet r du test est détaché après sa transaction).
        Reservation persisted = reservationRepository.findById(r.getId()).orElseThrow();
        assertThat(persisted.getStatut()).isEqualTo(Reservation.Statut.RELEASED);
        assertThat(persisted.getActiveChauffeurUuid()).isNull();
        assertThat(persisted.getActiveVehiculeUuid()).isNull();
    }

    /** Ressources de test : le chauffeur est identifié par son utilisateur, le véhicule par son immatriculation. */
    private record FleetResource(String driverUserId, String vehiclePlate, String carrierUserId) {}

    private FleetResource newFleet(String base) {
        Utilisateur tu = utilisateurRepository.save(
                new Utilisateur("kc-carrier-" + base, "carrier" + base + "@test.fr", "Car", "R", Utilisateur.Role.TRANSPORTEUR));
        String carrierId = transporteurRepository
                .save(new Transporteur(tu.getId().toString(), "Transco-" + base, "5500000000"))
                .getId().toString();
        Utilisateur du = utilisateurRepository.save(
                new Utilisateur("kc-driver-" + base, "driver" + base + "@test.fr", "Ch", "A", Utilisateur.Role.CHAUFFEUR));
        chauffeurRepository.save(new Chauffeur(du.getId().toString(), carrierId, "CE"));
        String plate = "PLT-" + base;
        vehiculeRepository.save(new Vehicule(carrierId, plate, "Renault", "T", 25000));
        return new FleetResource(du.getKeycloakSub(), plate, tu.getKeycloakSub());
    }

    @Test
    void reserveByResourceResolvesDriverAndVehicle() {
        FleetResource f = newFleet("r1");
        UUID shipmentId = UUID.randomUUID();

        Reservation r = reservationService.reserveByResource(
                new ReservationByResourceRequest(shipmentId, f.driverUserId(), f.vehiclePlate(), f.carrierUserId(), 1000));
        assertThat(r.getStatut()).isEqualTo(Reservation.Statut.ACTIVE);
        assertThat(r.getChauffeurId()).isNotNull();
        assertThat(r.getVehiculeId()).isNotNull();

        // Deuxième expédition demandant la même ressource -> conflit.
        assertThatThrownBy(() ->
                reservationService.reserveByResource(
                        new ReservationByResourceRequest(UUID.randomUUID(), f.driverUserId(), f.vehiclePlate(), f.carrierUserId(), 1000)))
                .isInstanceOf(ResourceConflictException.class);
    }

    @Test
    void carrierCanDriveOwnVehicleUsingSameKeycloakSubject() {
        Utilisateur user = utilisateurRepository.save(new Utilisateur(
                "kc-self-carrier", "self-carrier@test.fr", "Car", "R", Utilisateur.Role.TRANSPORTEUR));
        Transporteur carrier = transporteurRepository.save(new Transporteur(
                user.getId().toString(), "Self carrier", "5500000000"));
        Vehicule vehicle = vehiculeRepository.save(new Vehicule(
                carrier.getId().toString(), "SELF-01", "Renault", "T", 25000));
        assertThat(chauffeurRepository.findByUtilisateurId(user.getId().toString())).isEmpty();

        UUID shipmentId = UUID.randomUUID();
        Reservation reservation = reservationService.reserveByResource(new ReservationByResourceRequest(
                shipmentId, user.getKeycloakSub(), vehicle.getImmatriculation(), user.getKeycloakSub(), 1000));
        Chauffeur driver = chauffeurRepository.findByUtilisateurId(user.getId().toString()).orElseThrow();
        assertThat(driver.getTransporteurId()).isEqualTo(carrier.getId().toString());
        assertThat(reservation.getChauffeurId()).isEqualTo(driver.getId());
        assertThat(reservation.getVehiculeId()).isEqualTo(vehicle.getId());

        assertThatThrownBy(() -> reservationService.reserveByResource(new ReservationByResourceRequest(
                UUID.randomUUID(), user.getKeycloakSub(), vehicle.getImmatriculation(), user.getKeycloakSub(), 1000)))
                .isInstanceOf(ResourceConflictException.class);
    }

    @Test
    void cannotCreateASeparateDriverRole() {
        Utilisateur driver = new Utilisateur("kc-no-driver-role", "no-driver-role@test.fr",
                "Driver", "Test", Utilisateur.Role.CHAUFFEUR);
        assertThatThrownBy(() -> utilisateurService.create(driver))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(utilisateurRepository.findByKeycloakSub(driver.getKeycloakSub())).isEmpty();
    }

    @Test
    void resolvesOnlyTheUniqueAvailableVehicleOfTheCarrier() {
        Utilisateur user = utilisateurRepository.save(new Utilisateur(
                "kc-single-vehicle", "single-vehicle@test.fr", "Car", "R", Utilisateur.Role.TRANSPORTEUR));
        Transporteur carrier = transporteurRepository.save(new Transporteur(
                user.getId().toString(), "Single carrier", "5500000000"));
        String carrierId = carrier.getId().toString();
        assertThatThrownBy(() -> reservationService.vehiclePlateForCarrier(user.getKeycloakSub()))
                .isInstanceOf(ResourceConflictException.class);
        Vehicule vehicle = vehiculeService.create(new Vehicule(carrierId, "SINGLE-01", "Renault", "T", 1000));
        assertThat(reservationService.vehiclePlateForCarrier(user.getKeycloakSub())).isEqualTo("SINGLE-01");
        assertThat(reservationService.vehicleForCarrier(user.getKeycloakSub()).capacityKg()).isEqualTo(1000);
        assertThatThrownBy(() -> vehiculeService.create(new Vehicule(carrierId, "SINGLE-02", "Renault", "T", 1000)))
                .isInstanceOf(ResourceConflictException.class);
        vehiculeService.updateDisponible(vehicle.getId(), false);
        assertThatThrownBy(() -> reservationService.vehiclePlateForCarrier(user.getKeycloakSub()))
                .isInstanceOf(ResourceConflictException.class);
    }

    @Test
    void carrierCannotDriveAnotherCarriersVehicle() {
        FleetResource other = newFleet("self-other");
        Utilisateur user = utilisateurRepository.save(new Utilisateur(
                "kc-self-rejected", "self-rejected@test.fr", "Car", "R", Utilisateur.Role.TRANSPORTEUR));
        transporteurRepository.save(new Transporteur(user.getId().toString(), "Rejected carrier", "5500000000"));
        UUID shipmentId = UUID.randomUUID();
        assertThatThrownBy(() -> reservationService.reserveByResource(new ReservationByResourceRequest(
                shipmentId, user.getKeycloakSub(), other.vehiclePlate(), user.getKeycloakSub(), 1000)))
                .isInstanceOf(ResourceConflictException.class);
        assertThat(reservationRepository.findByShipmentId(shipmentId)).isEmpty();
        assertThat(chauffeurRepository.findByUtilisateurId(user.getId().toString())).isEmpty();
    }

    @Test
    void reserveByResourceRejectsApplicationUserIdInsteadOfKeycloakSub() {
        FleetResource f = newFleet("sub-check");
        UUID applicationUserId = utilisateurRepository.findByKeycloakSub(f.driverUserId()).orElseThrow().getId();
        assertThatThrownBy(() -> reservationService.reserveByResource(
                new ReservationByResourceRequest(UUID.randomUUID(), applicationUserId.toString(), f.vehiclePlate(), f.carrierUserId(), 1000)))
                .isInstanceOf(com.logitrack.identityfleet.exception.ResourceNotFoundException.class);
    }

    @Test
    void reserveRejectsDriverAndVehicleFromDifferentCarriers() {
        FleetResource first = newFleet("direct-owner-a");
        FleetResource second = newFleet("direct-owner-b");
        String driverProfileId = utilisateurRepository.findByKeycloakSub(first.driverUserId())
                .orElseThrow().getId().toString();
        Chauffeur driver = chauffeurRepository.findByUtilisateurId(driverProfileId).orElseThrow();
        Vehicule otherVehicle = vehiculeRepository.findByImmatriculation(second.vehiclePlate()).orElseThrow();
        UUID shipmentId = UUID.randomUUID();

        assertThatThrownBy(() -> reservationService.reserve(
                new ReservationRequest(shipmentId, driver.getId(), otherVehicle.getId(), first.carrierUserId())))
                .isInstanceOf(ResourceConflictException.class)
                .hasMessageContaining("même transporteur");

        assertThat(reservationRepository.findByShipmentId(shipmentId)).isEmpty();
        assertThat(chauffeurRepository.findById(driver.getId()).orElseThrow().getDisponible()).isTrue();
        assertThat(vehiculeRepository.findById(otherVehicle.getId()).orElseThrow().getDisponible()).isTrue();
    }

    @Test
    void reserveByResourceRejectsMixedCarriersWithoutBlockingValidRetry() {
        FleetResource first = newFleet("business-owner-a");
        FleetResource second = newFleet("business-owner-b");
        UUID shipmentId = UUID.randomUUID();

        assertThatThrownBy(() -> reservationService.reserveByResource(
                new ReservationByResourceRequest(shipmentId, first.driverUserId(), second.vehiclePlate(), first.carrierUserId(), 1000)))
                .isInstanceOf(ResourceConflictException.class)
                .hasMessageContaining("même transporteur");
        assertThat(reservationRepository.findByShipmentId(shipmentId)).isEmpty();

        Reservation valid = reservationService.reserveByResource(
                new ReservationByResourceRequest(shipmentId, first.driverUserId(), first.vehiclePlate(), first.carrierUserId(), 1000));
        assertThat(valid.getStatut()).isEqualTo(Reservation.Statut.ACTIVE);
        assertThat(reservationRepository.findByShipmentId(shipmentId)).hasSize(1);
    }

    @Test
    void reserveRejectsResourcesOfAnotherCarrierEvenWhenTheyMatchEachOther() {
        FleetResource offered = newFleet("offered-carrier");
        FleetResource other = newFleet("other-carrier");
        UUID shipmentId = UUID.randomUUID();
        assertThatThrownBy(() -> reservationService.reserveByResource(
                new ReservationByResourceRequest(shipmentId, other.driverUserId(),
                        other.vehiclePlate(), offered.carrierUserId(), 1000)))
                .isInstanceOf(ResourceConflictException.class)
                .hasMessageContaining("offre acceptée");
        assertThat(reservationRepository.findByShipmentId(shipmentId)).isEmpty();
        assertThat(reservationService.reserveByResource(new ReservationByResourceRequest(
                shipmentId, offered.driverUserId(), offered.vehiclePlate(), offered.carrierUserId(), 1000)))
                .isNotNull();
    }

    @Test
    void listsAllResourcesForOneCarrier() {
        FleetResource first = newFleet("multi");
        Utilisateur carrierUser = utilisateurRepository.findByKeycloakSub(first.carrierUserId()).orElseThrow();
        transporteurId = transporteurRepository.findByUtilisateurId(carrierUser.getId().toString())
                .orElseThrow().getId().toString();
        newChauffeur("multi-2", "CE");
        newVehicule("MULTI-2");

        assertThat(chauffeurRepository.findByTransporteurId(transporteurId)).hasSize(2);
        assertThat(vehiculeRepository.findByTransporteurId(transporteurId)).hasSize(2);
    }
}
