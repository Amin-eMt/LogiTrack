package com.logitrack.identityfleet.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "carrier_registration_review", schema = "identity_fleet")
public class CarrierRegistrationReview {
    public enum Status { PENDING, APPROVING, APPROVED, REJECTED }
    @Id @GeneratedValue private UUID id;
    @Column(name = "keycloak_sub", nullable = false, unique = true) private String subject;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private Status status;
    @Column(nullable = false) private String email;
    @Column(name = "document_type") private String documentType;
    @JdbcTypeCode(SqlTypes.VARBINARY) @Column(name = "document_ciphertext", columnDefinition = "bytea")
    private byte[] ciphertext;
    @JdbcTypeCode(SqlTypes.VARBINARY) @Column(name = "document_nonce", columnDefinition = "bytea")
    private byte[] nonce;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "reviewed_by") private String reviewedBy;

    protected CarrierRegistrationReview() {}
    public CarrierRegistrationReview(String subject, String email, String type, byte[] ciphertext, byte[] nonce) {
        this.subject = subject;
        this.email = email;
        this.documentType = type;
        this.ciphertext = ciphertext;
        this.nonce = nonce;
        this.status = Status.PENDING;
        this.createdAt = Instant.now();
    }
    public UUID getId() { return id; }
    public String getSubject() { return subject; }
    public String getEmail() { return email; }
    public Status getStatus() { return status; }
    public String getDocumentType() { return documentType; }
    public byte[] getCiphertext() { return ciphertext; }
    public byte[] getNonce() { return nonce; }
    public Instant getCreatedAt() { return createdAt; }
    public void approving(String admin) { status = Status.APPROVING; reviewedBy = admin; }
    public void finish(Status next, String admin) {
        status = next;
        reviewedBy = admin;
        ciphertext = null;
        nonce = null;
        documentType = null;
    }
}
