package com.logitrack.identityfleet.security;

import com.logitrack.identityfleet.domain.Chauffeur;
import com.logitrack.identityfleet.domain.Transporteur;
import com.logitrack.identityfleet.domain.Utilisateur;
import com.logitrack.identityfleet.exception.ResourceNotFoundException;
import com.logitrack.identityfleet.repository.ChauffeurRepository;
import com.logitrack.identityfleet.repository.TransporteurRepository;
import com.logitrack.identityfleet.repository.UtilisateurRepository;
import com.logitrack.identityfleet.repository.VehiculeRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Checks ownership against persisted Fleet data for driver and vehicle mutations. */
@Component
public class FleetMutationAccess {
    private final boolean oauthEnabled;
    private final UtilisateurRepository users;
    private final TransporteurRepository carriers;
    private final ChauffeurRepository drivers;
    private final VehiculeRepository vehicles;

    public FleetMutationAccess(@Value("${security.oauth2.enabled:false}") boolean oauthEnabled,
            UtilisateurRepository users, TransporteurRepository carriers,
            ChauffeurRepository drivers, VehiculeRepository vehicles) {
        this.oauthEnabled = oauthEnabled;
        this.users = users;
        this.carriers = carriers;
        this.drivers = drivers;
        this.vehicles = vehicles;
    }

    public void requireCarrier(String carrierId) {
        if (isAdministrator()) return;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!(auth instanceof JwtAuthenticationToken jwt)
                || !(hasRole(auth, "TRANSPORTEUR") || hasRole(auth, "CARRIER"))
                || jwt.getToken().getSubject() == null || jwt.getToken().getSubject().isBlank()) {
            throw new AccessDeniedException("Accès au transporteur refusé");
        }
        Utilisateur user = users.findByKeycloakSub(jwt.getToken().getSubject())
                .filter(u -> u.getRole() == Utilisateur.Role.TRANSPORTEUR)
                .orElseThrow(() -> new AccessDeniedException("Accès au transporteur refusé"));
        Transporteur carrier = carriers.findByUtilisateurId(user.getId().toString())
                .orElseThrow(() -> new AccessDeniedException("Accès au transporteur refusé"));
        if (!carrier.getId().toString().equals(carrierId)) {
            throw new AccessDeniedException("Accès au transporteur refusé");
        }
    }

    public void requireDriver(UUID id) {
        if (isAdministrator()) return;
        Chauffeur driver = drivers.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Chauffeur introuvable"));
        requireCarrier(driver.getTransporteurId());
    }

    public void requireVehicle(UUID id) {
        if (isAdministrator()) return;
        String carrierId = vehicles.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Véhicule introuvable"))
                .getTransporteurId();
        requireCarrier(carrierId);
    }

    private boolean isAdministrator() {
        // The explicit local OAuth-off profile retains its permissive behavior.
        if (!oauthEnabled) return true;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth instanceof JwtAuthenticationToken
                && (hasRole(auth, "ADMIN") || hasRole(auth, "ADMINISTRATEUR"));
    }

    private boolean hasRole(Authentication auth, String role) {
        return auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_" + role));
    }

    public static void requireNewId(UUID id) {
        if (id != null) throw new IllegalArgumentException("L'identifiant doit être généré par le service");
    }
}
