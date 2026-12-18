# Test local de la chaîne Tracking → Shipment

Ce test vérifie l'authentification de bout en bout avec **Keycloak local**, **Tracking .NET** et **Shipment Java**. Il utilise H2 en mémoire pour Shipment : aucune donnée Supabase n'est modifiée. Il ne crée pas d'expédition ; un chauffeur valide doit donc recevoir `404` pour un identifiant aléatoire.

## 1. Keycloak

Depuis la racine du dépôt Tracking, démarrer Keycloak et préparer le compte de service. Le fichier `infrastructure/keycloak/.env` doit déjà contenir les mots de passe locaux.

```powershell
docker compose --env-file infrastructure/keycloak/.env up -d
./infrastructure/keycloak/Configure-TrackingService.ps1
```

## 2. Shipment Java

Dans un terminal placé dans `backend/java/shipment-service` de la branche Java de Marouane (PR #5), utiliser le profil `local,integration`. Avec la version testée `175b6b2`, le profil H2 local doit recevoir explicitement les paramètres de schéma présents dans les tests Java :

```powershell
$env:SPRING_PROFILES_ACTIVE = 'local,integration'
$env:KEYCLOAK_ISSUER_URI = 'http://localhost:8180/realms/logitrack'
$env:KEYCLOAK_JWK_SET_URI = 'http://localhost:8180/realms/logitrack/protocol/openid-connect/certs'
$env:KEYCLOAK_AUDIENCE = 'logitrack-shipment-api'
$env:LOGITRACK_FLEET_RESERVATION_ENABLED = 'false'
$env:SPRING_DATASOURCE_URL = 'jdbc:h2:mem:logitrack;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE;MODE=PostgreSQL;INIT=CREATE SCHEMA IF NOT EXISTS shipment'
$env:SPRING_FLYWAY_ENABLED = 'true'
$env:SPRING_JPA_HIBERNATE_DDL_AUTO = 'none'
./mvnw.cmd -q spring-boot:run
```

Le service doit répondre sur `http://localhost:8082/actuator/health`. Le profil `integration` active la validation JWT. La réservation Fleet est désactivée pour ce test de lecture.

## 3. Tracking .NET

Dans un autre terminal, depuis la racine du dépôt Tracking :

```powershell
$trackingCredentials = Get-Content infrastructure/keycloak/tracking-service.local.json | ConvertFrom-Json
$env:Shipment__ClientId = $trackingCredentials.Shipment__ClientId
$env:Shipment__ClientSecret = $trackingCredentials.Shipment__ClientSecret
dotnet run --project backend/dotnet/tracking-delivery-service --launch-profile http
```

Tracking doit écouter sur `http://localhost:5095`. Ne pas copier le secret dans un fichier suivi par Git.

## 4. Vérification

Dans un troisième terminal à la racine du dépôt Tracking :

```powershell
./scripts/smoke-tracking-shipment.ps1
```

Le script crée un client et un chauffeur **temporaires** dans Keycloak, teste les réponses, puis les supprime. Résultats attendus :

| Appel de démarrage | Réponse | Ce qui est vérifié |
|---|---:|---|
| Sans jeton | `401` | Tracking exige une identité. |
| Jeton sans rôle `driver` | `403` | Tracking vérifie le rôle du chauffeur. |
| Chauffeur valide, expédition absente | `404` | Tracking obtient son jeton de service, Shipment accepte cet appel et cherche l'expédition. |

Le test d'un `204` demande une expédition réellement affectée au `sub` du chauffeur de test. Il reste à faire avec une stratégie de données de test coordonnée avec Marouane. Un `503` à la place du dernier `404` indique que Tracking ne peut pas joindre Keycloak ou Shipment, ou que l'appel interne est rejeté.
