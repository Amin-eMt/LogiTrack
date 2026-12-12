# LogiTrack — Project guidance for Codex

## Project context
LogiTrack is a two-person academic PFA project for road freight logistics. It connects clients (shippers) with professional carriers, from transport requests and offers through assignment, GPS tracking and delivery confirmation.

The original requirements document and previous UML diagrams are drafts, not binding specifications. The architecture, service boundaries, features and team responsibilities below are proposals to validate with both developers. Do not silently turn them into final requirements.

## Collaboration rules
- Developers: Mohamed Amine (Amine) and Marouane.
- Explain decisions in simple French by default; use English identifiers in code.
- Work incrementally, one phase at a time. Explain commands, expected results and verification steps. Wait for confirmation before moving to the next major phase.
- Inspect the existing repository and installed tools before generating files. Do not overwrite existing work or assume tools are installed.
- Ask before changing architecture, dependencies, database ownership or shared contracts.
- Do not commit secrets, deploy resources, or make remote Git changes without authorization.

## Proposed business workflow
1. Client creates a transport request containing goods, origin and destination.
2. Carriers consult requests and submit offers with price and estimated delivery time.
3. Client accepts an offer; carrier assigns an available driver and vehicle.
4. Driver receives a mission in the mobile application and starts transport.
5. Mobile app sends GPS positions; authorized users follow the shipment on the web.
6. Driver can report incidents (breakdown, delay, damaged goods, etc.).
7. Delivery is confirmed using a secure, shipment-specific QR token; a delivery proof is recorded.
8. Relevant parties receive notifications. Complaints, ratings and PDF proof are proposed extensions; validate scope first.

Actors: client, carrier, driver, administrator. Validate whether the recipient is a separate actor. QR scanning direction and recipient authentication remain open decisions. A QR token alone is not conclusive proof of physical receipt.

## Proposed architecture
| Component | Technology | Proposed owner |
|---|---|---|
| Identity & Fleet | Java / Spring Boot | Marouane |
| Shipment | Java / Spring Boot | Marouane |
| Tracking & Delivery | ASP.NET Core Web API | Amine |
| Notification | ASP.NET Core Web API | Amine |
| API Gateway | YARP / .NET | Shared, Amine can lead |
| Web frontend | Angular | Shared |
| Driver mobile app | Flutter | Shared, Amine can lead tracking features |
| Authentication | Keycloak / OIDC | Shared |
| Database | Supabase-hosted PostgreSQL, PostGIS | Shared |
| Messaging | RabbitMQ | Shared |
| Live tracking | ASP.NET Core SignalR | Amine |
| Local infrastructure | Docker Compose | Shared |

Frontend split proposal: Marouane handles client/carrier request, offer and fleet screens; Amine handles tracking/admin screens and driver mission, GPS, incident and delivery features. Reassess workload together, particularly Flutter and real-time GPS. Four services are a starting proposal, not a requirement.

## Service responsibilities and data ownership
- Identity & Fleet: application user profiles, carriers, drivers, vehicles, availability and resource reservations. Keycloak owns credentials and authentication; application profiles reference its subject ID.
- Shipment: requests, goods, goods types, offers, accepted offer, shipment and assignment; owns the canonical shipment lifecycle.
- Tracking & Delivery: tracking sessions, GPS positions, incidents, delivery proofs and QR token validation; references shipment IDs without duplicating the full shipment aggregate.
- Notification: notification records, read status, delivery attempts and optional preferences; consumes relevant business events.
- Complaints and ratings: ownership and scope not yet decided.

## Communication and security
- Angular and Flutter authenticate using Keycloak OIDC (Authorization Code with PKCE for public clients). Use bearer access tokens for protected APIs.
- YARP routes API traffic to Java and .NET services, including SignalR connections when configured. Each service validates tokens and enforces authorization and resource ownership; gateway validation alone is insufficient.
- REST for synchronous operations (e.g. shipment requests fleet reservation). Java may use OpenFeign or another HTTP client; .NET may use typed HttpClient.
- RabbitMQ for asynchronous business events. Do not send every GPS position through RabbitMQ.
- Flutter sends GPS updates through the gateway to Tracking; Tracking persists positions and publishes authorized live updates through SignalR to Angular.
- Use resource reservation rather than a simple availability check to avoid double assignment. Define failure handling and release behavior.
- Define event schemas, idempotent consumers, retries and reliable publication (e.g. transactional outbox) before production-like integration.
- GPS access must be limited to authorized shipment participants; collect only during active missions and define retention.
- QR tokens should be random or securely signed, expiring, single-use and validated server-side against the shipment and authorized confirmation workflow. Do not embed personal data.

## Database strategy
Latest preference: use Supabase for PostgreSQL and PostGIS. DBeaver is optional; Supabase dashboard can be used for SQL and administration. Keycloak remains the authentication provider; do not introduce Supabase Auth without an explicit decision.

For a PFA, consider one Supabase project with isolated schemas and dedicated least-privilege database roles per service: identity_fleet, shipment, tracking, notification. Validate provider connectivity, SSL, pooling and migration compatibility. Separate projects/databases are an alternative. No cross-service direct table access or cross-service foreign keys. Keep migrations owned by each service (Flyway or equivalent for Java, EF Core migrations for .NET). Enable PostGIS for tracking if needed. Do not expose database credentials to Angular or Flutter. Avoid exposing private schemas through Supabase Data API. Use separate local/test data and never run destructive tests against shared data.

Supabase is a preference, not yet a confirmed deployed resource. Local PostgreSQL/PostGIS via Docker is an optional fallback or test environment; avoid running redundant database infrastructure by default. Keycloak requires its own persistent database/configuration.

## Initial REST contract proposals
- Fleet: POST /api/drivers, POST /api/vehicles, GET /api/drivers/available, GET /api/vehicles/available; internal reservation/release endpoints to define.
- Shipment: POST and GET /api/shipments/requests; GET /api/shipments/requests/{id}; POST and GET /api/shipments/requests/{id}/offers; POST /api/shipments/offers/{id}/accept; PUT /api/shipments/{id}/assignment.
- Tracking: POST /api/tracking/{shipmentId}/start; POST and GET /api/tracking/{shipmentId}/positions; GET /api/tracking/{shipmentId}/current.
- Delivery: POST /api/deliveries/{shipmentId}/confirm; GET /api/deliveries/{shipmentId}/proof; QR issuance endpoint to define.
- Incidents: POST /api/incidents; GET /api/incidents/{id}.
- Notifications: GET /api/notifications; PUT /api/notifications/{id}/read.

These are provisional; define authorization, DTOs, validation, error formats, pagination and ID conventions together in OpenAPI before implementation.

## Proposed events
| Event | Producer | Consumers |
|---|---|---|
| ShipmentRequestCreated | Shipment | Notification |
| OfferAccepted | Shipment | Notification |
| ShipmentAssigned | Shipment | Tracking, Notification |
| TransportStarted | Tracking | Shipment, Notification |
| IncidentReported | Tracking | Notification |
| DeliveryConfirmed | Tracking | Shipment, Notification |

Naming and consumers are proposed refinements: tracking should start from an assigned mission, and Shipment must receive lifecycle updates. Agree on canonical names and state transitions. Use a versioned event envelope with eventId, eventType, occurredAt (UTC), schemaVersion, correlationId and payload. Agree on IDs and payloads before coding.

## UML domain model (draft)
Entities discussed: Utilisateur, Client, Transporteur, Chauffeur, Administrateur, Vehicule, DemandeExpedition, Marchandise, TypeMarchandise, Offre, Expedition, Adresse, Trajet, PositionGPS, Incident, PreuveLivraison, Reclamation, Evaluation, Notification.
- A client creates requests; a request contains one or more goods (validate cardinality).
- Each good belongs to a goods type; a request receives offers from carriers.
- An accepted offer leads to a shipment; a shipment is assigned a driver and vehicle.
- A carrier manages drivers and vehicles; a shipment has GPS positions, optional delivery proof and possible incidents.
- Incident = operational problem during transport; complaint = client dissatisfaction.
- Validate user inheritance versus role/profile modeling and all cardinalities. Do not map every UML class to a separate service.
- Use PlantUML source (@startuml ... @enduml) for diagrams. Store reviewed diagrams in docs/uml.

## Proposed repository structure
```text
LogiTrack/
  backend/
    java/
      identity-fleet-service/
      shipment-service/
    dotnet/
      tracking-delivery-service/
      notification-service/
      gateway/
  frontend/
    web-angular/
    mobile-flutter/
  infrastructure/
    docker/
    keycloak/
    database/
  contracts/
    openapi/
    events/
  docs/
    uml/
    architecture/
  AGENTS.md
  README.md
  .gitignore
  .env.example
  docker-compose.yml
```
Git: main for stable releases, develop for integration, short-lived feature/* branches and pull requests reviewed by the other developer. Agree on branch protection where available. Commit small coherent changes. Do not commit .env, credentials, build outputs or IDE-specific secrets.

## Environment and development standards
- Git, GitHub, VS Code, IntelliJ IDEA (Java), Android Studio (Flutter/Android), Postman.
- Proposed JDK 21 LTS, Maven wrapper, .NET 10 SDK, compatible Node.js LTS and Angular CLI, Flutter stable, Docker Desktop/Compose. Confirm installed versions and framework compatibility before pinning them; use identical project versions across machines.
- Amine commonly uses Windows and VS Code; check both developers' actual OS and tools before issuing OS-specific commands.
- Use environment-based configuration and document ports, dependencies and startup commands in README. Pin container image versions rather than latest tags.
- Java: controller/service/repository separation, DTOs, validation, migrations and tests.
- .NET: controllers, services, repositories where useful, DI, EF Core, DTOs, validation, ProblemDetails, structured logging and tests.
- Prefer simple maintainable implementations over unnecessary architectural layers. Add health endpoints and test each service independently; use mocks or test doubles until dependencies exist.

## Current status and immediate next step
Planning has been discussed in ChatGPT. No repository, installation, Supabase project, or working service has been confirmed. Do not claim any of them exists without inspecting or asking.

Start with Phase 1 only:
1. Ask whether a shared GitHub repository already exists and whether Codex is opened in its local folder.
2. Inspect current directory and Git status if available. Check OS and installed SDKs (git --version, java -version, mvn -version, dotnet --list-sdks, node -v, npm -v, flutter doctor, docker compose version), as appropriate.
3. Propose the initial repository structure, .gitignore, README and version choices. Get confirmation before scaffolding.
4. Set up shared Git workflow and document how Marouane clones and contributes.

Subsequent phases, after confirmation:
- Phase 2: configure infrastructure (Supabase connectivity or local DB, RabbitMQ, Keycloak) and environment variables; verify health and connectivity.
- Phase 3: initialize minimal Java/.NET services, YARP, Angular and Flutter; verify each starts and gateway routes correctly.
- Phase 4: agree on domain model, state machine, REST/event contracts and security roles; test a minimal end-to-end integration.
- Phase 5: implement request/offer/assignment, then mission/GPS, delivery confirmation and notifications; add incidents and other validated features incrementally.
- Phase 6: integration tests, security checks, documentation, CI and demonstration preparation.

Do not build the entire application in one turn. At the end of each step report what changed, commands to reproduce, test results, blockers and the next proposed step.
