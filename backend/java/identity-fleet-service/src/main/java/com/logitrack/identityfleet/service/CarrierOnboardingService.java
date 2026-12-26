package com.logitrack.identityfleet.service;

import com.logitrack.identityfleet.domain.Chauffeur;
import com.logitrack.identityfleet.domain.Transporteur;
import com.logitrack.identityfleet.domain.Utilisateur;
import com.logitrack.identityfleet.domain.Vehicule;
import com.logitrack.identityfleet.dto.CarrierOnboardingRequest;
import com.logitrack.identityfleet.exception.ResourceConflictException;
import com.logitrack.identityfleet.exception.ResourceNotFoundException;
import com.logitrack.identityfleet.repository.ChauffeurRepository;
import com.logitrack.identityfleet.repository.TransporteurRepository;
import com.logitrack.identityfleet.repository.UtilisateurRepository;
import com.logitrack.identityfleet.repository.VehiculeRepository;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CarrierOnboardingService {
    private final UtilisateurRepository users;
    private final TransporteurRepository carriers;
    private final ChauffeurRepository drivers;
    private final VehiculeRepository vehicles;

    public CarrierOnboardingService(UtilisateurRepository users, TransporteurRepository carriers,
            ChauffeurRepository drivers, VehiculeRepository vehicles) {
        this.users = users;
        this.carriers = carriers;
        this.drivers = drivers;
        this.vehicles = vehicles;
    }

    public record Result(String subject, String carrierId, String vehicleId, String immatriculation) { }

    @Transactional(readOnly = true)
    public Result current(String subject) {
        if (subject == null || subject.isBlank()) throw new AccessDeniedException("Connexion requise");
        Utilisateur user = users.findByKeycloakSub(subject)
                .filter(u -> u.getRole() == Utilisateur.Role.TRANSPORTEUR)
                .orElseThrow(() -> new ResourceNotFoundException("Profil transporteur introuvable"));
        Transporteur carrier = carriers.findByUtilisateurId(user.getId().toString())
                .orElseThrow(() -> new ResourceNotFoundException("Transporteur introuvable"));
        var registered = vehicles.findByTransporteurId(carrier.getId().toString());
        if (registered.size() > 1) throw new ResourceConflictException("Plusieurs véhicules sont liés au transporteur");
        Vehicule vehicle = registered.isEmpty() ? null : registered.get(0);
        return new Result(subject, carrier.getId().toString(), vehicle == null ? null : vehicle.getId().toString(),
                vehicle == null ? null : vehicle.getImmatriculation());
    }

    /** The subject and email come exclusively from the authenticated Keycloak token. */
    @Transactional
    public Result onboard(String subject, String email, String name, CarrierOnboardingRequest request) {
        if (subject == null || subject.isBlank() || email == null || email.isBlank()) {
            throw new AccessDeniedException("Identité Keycloak incomplète");
        }
        String plate = request.immatriculation().trim().toUpperCase(Locale.ROOT);
        if (plate.isBlank() || request.capaciteKg() == null || request.capaciteKg() <= 0) {
            throw new IllegalArgumentException("Immatriculation et capacité requises");
        }
        Utilisateur user = users.findByKeycloakSubForUpdate(subject).orElseGet(() ->
                users.saveAndFlush(new Utilisateur(subject, email, name, null, Utilisateur.Role.TRANSPORTEUR)));
        if (user.getRole() != Utilisateur.Role.TRANSPORTEUR) {
            throw new ResourceConflictException("Ce compte possède déjà un autre rôle métier");
        }
        Transporteur carrier = carriers.findByUtilisateurId(user.getId().toString()).orElseGet(() ->
                carriers.saveAndFlush(new Transporteur(user.getId().toString(),
                        name == null || name.isBlank() ? "Transporteur" : name, null)));
        String carrierId = carrier.getId().toString();
        carriers.findByIdForUpdate(UUID.fromString(carrierId)).orElseThrow(() ->
                new ResourceNotFoundException("Transporteur introuvable"));
        var existing = vehicles.findByTransporteurId(carrierId);
        if (existing.size() > 1 || (existing.size() == 1 &&
                (!plate.equalsIgnoreCase(existing.get(0).getImmatriculation())
                 || !request.capaciteKg().equals(existing.get(0).getCapaciteKg())))) {
            throw new ResourceConflictException("Un véhicule est déjà lié à ce transporteur");
        }
        if (existing.isEmpty() && vehicles.findByImmatriculationIgnoreCase(plate).isPresent()) {
            throw new ResourceConflictException("Cette immatriculation est déjà enregistrée");
        }
        Vehicule vehicle = existing.isEmpty()
                ? vehicles.saveAndFlush(new Vehicule(carrierId, plate, null, null, request.capaciteKg()))
                : existing.get(0);
        Chauffeur driver = drivers.findByUtilisateurId(user.getId().toString()).orElseGet(() ->
                drivers.saveAndFlush(new Chauffeur(user.getId().toString(), carrierId, null)));
        if (!carrierId.equals(driver.getTransporteurId())) {
            throw new ResourceConflictException("Le profil de conduite appartient à un autre transporteur");
        }
        return new Result(subject, carrierId, vehicle.getId().toString(), vehicle.getImmatriculation());
    }
}
