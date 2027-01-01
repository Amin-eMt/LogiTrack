package com.logitrack.identityfleet.service;

import com.logitrack.identityfleet.domain.Transporteur;
import com.logitrack.identityfleet.domain.Utilisateur;
import com.logitrack.identityfleet.domain.Vehicule;
import com.logitrack.identityfleet.dto.MyProfileResponse;
import com.logitrack.identityfleet.dto.MyProfileUpdateRequest;
import com.logitrack.identityfleet.exception.ResourceConflictException;
import com.logitrack.identityfleet.repository.ReservationRepository;
import com.logitrack.identityfleet.repository.TransporteurRepository;
import com.logitrack.identityfleet.repository.UtilisateurRepository;
import com.logitrack.identityfleet.repository.VehiculeRepository;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MyProfileService {
    private final UtilisateurRepository users;
    private final TransporteurRepository carriers;
    private final VehiculeRepository vehicles;
    private final ReservationRepository reservations;

    public MyProfileService(UtilisateurRepository users, TransporteurRepository carriers,
            VehiculeRepository vehicles, ReservationRepository reservations) {
        this.users = users;
        this.carriers = carriers;
        this.vehicles = vehicles;
        this.reservations = reservations;
    }

    @Transactional
    public MyProfileResponse get(Jwt jwt) {
        return response(resolveUser(jwt));
    }

    @Transactional
    public MyProfileResponse update(Jwt jwt, MyProfileUpdateRequest request) {
        Utilisateur user = resolveUser(jwt);
        user.setPrenom(request.prenom().trim());
        user.setNom(request.nom().trim());
        user.setUpdatedAt(LocalDateTime.now());

        if (user.getRole() == Utilisateur.Role.TRANSPORTEUR
                && (request.immatriculation() != null || request.capaciteKg() != null)) {
            updateVehicle(user, request);
        } else if (user.getRole() != Utilisateur.Role.TRANSPORTEUR
                && (request.immatriculation() != null || request.capaciteKg() != null)) {
            throw new AccessDeniedException("Seul un transporteur peut modifier son véhicule");
        }
        return response(users.save(user));
    }

    private Utilisateur resolveUser(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null || jwt.getSubject().isBlank()) {
            throw new AccessDeniedException("Connexion requise");
        }
        Utilisateur.Role role = roleFrom(jwt);
        String email = jwt.getClaimAsString("email");
        if (email == null || email.isBlank()) {
            throw new AccessDeniedException("E-mail absent du jeton Keycloak");
        }
        String givenName = value(jwt.getClaimAsString("given_name"));
        String familyName = value(jwt.getClaimAsString("family_name"));
        return users.findByKeycloakSubForUpdate(jwt.getSubject()).map(existing -> {
            if (existing.getRole() != role) {
                throw new ResourceConflictException("Le rôle du profil ne correspond pas au compte Keycloak");
            }
            return existing;
        }).orElseGet(() -> {
            var duplicateEmail = users.findByEmail(email);
            if (duplicateEmail.isPresent()) {
                throw new ResourceConflictException("Cet e-mail est déjà lié à un autre profil");
            }
            String first = givenName.isBlank() ? value(jwt.getClaimAsString("preferred_username")) : givenName;
            return users.saveAndFlush(new Utilisateur(jwt.getSubject(), email,
                    familyName.isBlank() ? "À compléter" : familyName,
                    first.isBlank() ? "À compléter" : first, role));
        });
    }

    private Utilisateur.Role roleFrom(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        Object rawRoles = realmAccess == null ? null : realmAccess.get("roles");
        if (rawRoles instanceof Iterable<?> roles) {
            for (Object value : roles) {
                if (!(value instanceof String role)) continue;
                if (role.equalsIgnoreCase("carrier") || role.equalsIgnoreCase("transporteur")) {
                    return Utilisateur.Role.TRANSPORTEUR;
                }
                if (role.equalsIgnoreCase("client") || role.equalsIgnoreCase("expediteur")) {
                    return Utilisateur.Role.CLIENT;
                }
                if (role.equalsIgnoreCase("admin") || role.equalsIgnoreCase("administrateur")) {
                    return Utilisateur.Role.ADMINISTRATEUR;
                }
            }
        }
        throw new AccessDeniedException("Rôle LogiTrack requis");
    }

    private void updateVehicle(Utilisateur user, MyProfileUpdateRequest request) {
        if (request.immatriculation() == null || request.immatriculation().isBlank()
                || request.capaciteKg() == null || request.capaciteKg() <= 0) {
            throw new IllegalArgumentException("Immatriculation et capacité positive requises");
        }
        Transporteur carrier = carriers.findByUtilisateurId(user.getId().toString())
                .orElseThrow(() -> new ResourceConflictException("Profil Fleet à compléter"));
        var registered = vehicles.findByTransporteurId(carrier.getId().toString());
        if (registered.size() != 1) {
            throw new ResourceConflictException("Enregistrez d’abord un véhicule dans votre profil Fleet");
        }
        Vehicule vehicle = registered.get(0);
        if (reservations.existsByVehiculeIdAndStatut(vehicle.getId(),
                com.logitrack.identityfleet.domain.Reservation.Statut.ACTIVE)) {
            throw new ResourceConflictException("Le véhicule ne peut pas être modifié pendant une mission active");
        }
        String plate = request.immatriculation().trim().toUpperCase(Locale.ROOT);
        vehicles.findByImmatriculationIgnoreCase(plate)
                .filter(other -> !other.getId().equals(vehicle.getId()))
                .ifPresent(other -> { throw new ResourceConflictException("Cette immatriculation est déjà enregistrée"); });
        vehicle.setImmatriculation(plate);
        vehicle.setCapaciteKg(request.capaciteKg());
        vehicle.setUpdatedAt(LocalDateTime.now());
        vehicles.save(vehicle);
    }

    private MyProfileResponse response(Utilisateur user) {
        String carrierId = null;
        String vehicleId = null;
        String plate = null;
        Integer capacity = null;
        if (user.getRole() == Utilisateur.Role.TRANSPORTEUR) {
            Transporteur carrier = carriers.findByUtilisateurId(user.getId().toString()).orElse(null);
            if (carrier != null) {
                carrierId = carrier.getId().toString();
                var registered = vehicles.findByTransporteurId(carrierId);
                if (registered.size() == 1) {
                    Vehicule vehicle = registered.get(0);
                    vehicleId = vehicle.getId().toString();
                    plate = vehicle.getImmatriculation();
                    capacity = vehicle.getCapaciteKg();
                }
            }
        }
        return new MyProfileResponse(user.getKeycloakSub(), user.getEmail(), user.getPrenom(),
                user.getNom(), user.getRole().name(), carrierId, vehicleId, plate, capacity);
    }

    private String value(String value) { return value == null ? "" : value.trim(); }
}
