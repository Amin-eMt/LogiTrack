package com.logitrack.identityfleet.service;

import com.logitrack.identityfleet.domain.Chauffeur;
import com.logitrack.identityfleet.domain.Utilisateur;
import com.logitrack.identityfleet.domain.Transporteur;
import com.logitrack.identityfleet.repository.TransporteurRepository;
import com.logitrack.identityfleet.domain.Reservation;
import com.logitrack.identityfleet.domain.Vehicule;
import com.logitrack.identityfleet.dto.ReservationRequest;
import com.logitrack.identityfleet.dto.ReservationByResourceRequest;
import com.logitrack.identityfleet.exception.ResourceConflictException;
import com.logitrack.identityfleet.exception.ResourceNotFoundException;
import com.logitrack.identityfleet.repository.ChauffeurRepository;
import com.logitrack.identityfleet.repository.UtilisateurRepository;
import com.logitrack.identityfleet.repository.ReservationRepository;
import com.logitrack.identityfleet.repository.VehiculeRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Gestion des réservations de ressources flotte.
 *
 * Une réservation bloque un chauffeur ET un véhicule pour une expédition donnée.
 * La disponibilité est contrôlée à l'insertion ; l'index unique d'appoint dans la
 * base (V2) est la garantie finale contre une double réservation concurrente.
 */
@Service
public class ReservationService {
    public record CarrierVehicle(String vehiclePlate, Integer capacityKg) { }

    private final TransporteurRepository transporteurRepository;
    private final ReservationRepository reservationRepository;
    private final ChauffeurRepository chauffeurRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final VehiculeRepository vehiculeRepository;

    public ReservationService(ReservationRepository reservationRepository,
                              ChauffeurRepository chauffeurRepository,
                              VehiculeRepository vehiculeRepository,
                              UtilisateurRepository utilisateurRepository, TransporteurRepository transporteurRepository) {
        this.transporteurRepository = transporteurRepository;
        this.reservationRepository = reservationRepository;
        this.chauffeurRepository = chauffeurRepository;
        this.vehiculeRepository = vehiculeRepository;
        this.utilisateurRepository = utilisateurRepository;
    }

    @Transactional
    public Reservation reserve(ReservationRequest request) {
        if (reservationRepository.existsByShipmentIdAndStatut(request.getShipmentId(), Reservation.Statut.ACTIVE)) {
            throw new ResourceConflictException("Une réservation active existe déjà pour l'expédition " + request.getShipmentId());
        }

        Chauffeur chauffeur = chauffeurRepository.findById(request.getChauffeurId())
                .orElseThrow(() -> new ResourceNotFoundException("Chauffeur introuvable: " + request.getChauffeurId()));
        Vehicule vehicule = vehiculeRepository.findById(request.getVehiculeId())
                .orElseThrow(() -> new ResourceNotFoundException("Véhicule introuvable: " + request.getVehiculeId()));

        // Les deux points d'entrée (UUID et identifiants métier) passent par ce contrôle.
        String transporteurId = chauffeur.getTransporteurId();
        if (transporteurId == null || transporteurId.isBlank()
                || !transporteurId.equals(vehicule.getTransporteurId())) {
            throw new ResourceConflictException(
                    "Le chauffeur et le véhicule doivent appartenir au même transporteur");
        }

        Utilisateur carrierUser = utilisateurRepository.findByKeycloakSub(request.getCarrierUserId())
                .filter(u -> u.getRole() == Utilisateur.Role.TRANSPORTEUR)
                .orElseThrow(() -> new ResourceNotFoundException("Profil transporteur introuvable"));
        Transporteur carrier = transporteurRepository.findByUtilisateurId(carrierUser.getId().toString())
                .orElseThrow(() -> new ResourceNotFoundException("Transporteur introuvable"));
        if (!carrier.getId().toString().equals(transporteurId)) {
            throw new ResourceConflictException("Les ressources doivent appartenir au transporteur de l'offre acceptée");
        }

        // Contrôle d'optimisme : la ressource doit être disponible et non réservée.
        if (!Boolean.TRUE.equals(chauffeur.getDisponible())) {
            throw new ResourceConflictException("Le chauffeur " + chauffeur.getId() + " n'est pas disponible");
        }
        if (!Boolean.TRUE.equals(vehicule.getDisponible())) {
            throw new ResourceConflictException("Le véhicule " + vehicule.getId() + " n'est pas disponible");
        }
        if (reservationRepository.existsByChauffeurIdAndStatut(request.getChauffeurId(), Reservation.Statut.ACTIVE)) {
            throw new ResourceConflictException("Le chauffeur " + request.getChauffeurId() + " est déjà réservé");
        }
        if (reservationRepository.existsByVehiculeIdAndStatut(request.getVehiculeId(), Reservation.Statut.ACTIVE)) {
            throw new ResourceConflictException("Le véhicule " + request.getVehiculeId() + " est déjà réservé");
        }

        Reservation reservation = new Reservation(request.getShipmentId(), request.getChauffeurId(), request.getVehiculeId());
        try {
            reservation = reservationRepository.saveAndFlush(reservation);
        } catch (DataIntegrityViolationException ex) {
            // Garant de dernier recours (concurrence) : l'index unique rejette la double réservation.
            throw new ResourceConflictException("Conflit de réservation : ressource déjà réservée", ex);
        }

        // On ne modifie volontairement pas le flag disponible du chauffeur/véhicule :
        // c'est l'existence d'une réservation ACTIVE qui est la source de vérité.
        return reservation;
    }

    /**
     * Réservation par identifiants métier : le chauffeur est résolu par son sub Keycloak
     * via le profil applicatif et le véhicule par son immatriculation. C'est le contrat utilisé
     * par le service Shipment, qui ne connaît pas les UUIDs internes de la flotte.
     */
    @Transactional
    public Reservation reserveByResource(ReservationByResourceRequest request) {
        Chauffeur chauffeur;
        if (request.getDriverUserId() != null && request.getDriverUserId().equals(request.getCarrierUserId())) {
            String registeredPlate = vehiclePlateForCarrier(request.getCarrierUserId());
            if (!registeredPlate.equals(request.getVehiclePlate())) {
                throw new ResourceConflictException("Le véhicule ne correspond pas au transporteur de l’offre");
            }
            // Un transporteur peut conduire lui-même. Le verrou évite de créer deux profils
            // techniques lors de réservations simultanées pour le même utilisateur.
            Utilisateur user = utilisateurRepository.findByKeycloakSubForUpdate(request.getDriverUserId())
                    .filter(u -> u.getRole() == Utilisateur.Role.TRANSPORTEUR)
                    .orElseThrow(() -> new ResourceNotFoundException("Profil transporteur introuvable"));
            Transporteur carrier = transporteurRepository.findByUtilisateurId(user.getId().toString())
                    .orElseThrow(() -> new ResourceNotFoundException("Transporteur introuvable"));
            chauffeur = chauffeurRepository.findByUtilisateurId(user.getId().toString())
                    .orElseGet(() -> chauffeurRepository.save(new Chauffeur(
                            user.getId().toString(), carrier.getId().toString(), null)));
            if (!carrier.getId().toString().equals(chauffeur.getTransporteurId())) {
                throw new ResourceConflictException("Le profil de conduite appartient à un autre transporteur");
            }
        } else {
            // Compatibilité avec les profils chauffeur déjà enregistrés.
            Utilisateur user = utilisateurRepository.findByKeycloakSub(request.getDriverUserId())
                    .filter(u -> u.getRole() == Utilisateur.Role.CHAUFFEUR)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Profil chauffeur introuvable pour le sub Keycloak " + request.getDriverUserId()));
            chauffeur = chauffeurRepository.findByUtilisateurId(user.getId().toString())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Chauffeur introuvable pour l'utilisateur " + request.getDriverUserId()));
        }
        Vehicule vehicule = vehiculeRepository.findByImmatriculation(request.getVehiclePlate())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Véhicule introuvable pour l'immatriculation " + request.getVehiclePlate()));

        if (request.getWeightKg() == null || request.getWeightKg() <= 0
                || vehicule.getCapaciteKg() == null || vehicule.getCapaciteKg() < request.getWeightKg()) {
            throw new ResourceConflictException("La capacité du véhicule est insuffisante pour le poids de la marchandise");
        }

        return reserve(new ReservationRequest(request.getShipmentId(), chauffeur.getId(), vehicule.getId(), request.getCarrierUserId()));
    }

    /** Résout le véhicule unique du transporteur pour Shipment. La réservation vérifie ensuite sa disponibilité. */
    @Transactional(readOnly = true)
    public String vehiclePlateForCarrier(String carrierUserId) {
        return vehicleForCarrier(carrierUserId).vehiclePlate();
    }

    /** Retourne les caractéristiques du véhicule disponible pour valider une offre avant publication. */
    @Transactional(readOnly = true)
    public CarrierVehicle vehicleForCarrier(String carrierUserId) {
        Utilisateur user = utilisateurRepository.findByKeycloakSub(carrierUserId)
                .filter(u -> u.getRole() == Utilisateur.Role.TRANSPORTEUR)
                .orElseThrow(() -> new ResourceNotFoundException("Profil transporteur introuvable"));
        Transporteur carrier = transporteurRepository.findByUtilisateurId(user.getId().toString())
                .orElseThrow(() -> new ResourceNotFoundException("Transporteur introuvable"));
        List<Vehicule> vehicles = vehiculeRepository.findByTransporteurId(carrier.getId().toString());
        if (vehicles.size() != 1 || !Boolean.TRUE.equals(vehicles.get(0).getDisponible())) {
            throw new ResourceConflictException("Le transporteur doit posséder un unique véhicule disponible");
        }
        Vehicule vehicle = vehicles.get(0);
        return new CarrierVehicle(vehicle.getImmatriculation(), vehicle.getCapaciteKg());
    }

    @Transactional
    public void release(UUID shipmentId) {
        Reservation reservation = reservationRepository
                .findFirstByShipmentId(shipmentId)
                .filter(r -> r.getStatut() == Reservation.Statut.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Aucune réservation active pour l'expédition " + shipmentId));
        reservation.release();
        reservationRepository.save(reservation);
    }

    @Transactional(readOnly = true)
    public List<Reservation> findByShipmentId(UUID shipmentId) {
        return reservationRepository.findByShipmentId(shipmentId);
    }

    @Transactional(readOnly = true)
    public Reservation getActiveByShipmentId(UUID shipmentId) {
        return reservationRepository.findFirstByShipmentId(shipmentId)
                .filter(r -> r.getStatut() == Reservation.Statut.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Aucune réservation active pour l'expédition " + shipmentId));
    }
}
