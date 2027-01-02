# Vérification locale LogiTrack

## Périmètre

Vérification du code suivi au commit `b91a2ce`, exporté dans une copie temporaire isolée. Les modifications locales non commitées ont été exclues. Les services Java ont été exécutés dans un projet Docker Compose distinct. Les services .NET et YARP ont été lancés sur la machine locale. Les comptes et documents utilisés étaient fictifs.

## Résultats

| Vérification | Résultat |
|---|---|
| Identity & Fleet, Maven `verify` hors ligne | 39 tests, 0 échec, 0 erreur |
| Shipment, Maven `verify` hors ligne | 32 tests, 0 échec, 0 erreur |
| Compilation .NET | Réussie |
| Inscription client via YARP | HTTP 201, `CLIENT` / `ACTIVE` |
| Inscription transporteur avec PDF fictif | HTTP 202, `TRANSPORTEUR` / `PENDING` |
| Approbation par un administrateur | HTTP 200, connexion du transporteur possible |
| Profil Fleet et véhicule | HTTP 200, identité et véhicule vérifiés |
| Demande, offre et acceptation via YARP | HTTP 200 pour chaque étape |
| Réservation Fleet | HTTP 200, état `ACTIVE` |
| Démarrage de mission et envoi GPS | HTTP 204 pour chaque étape |
| SignalR | Position reçue par le client autorisé |
| Notification | Notification `ShipmentAssigned` reçue |

Le test métier a été adapté au parcours d’inscription multipart et à la validation administrateur. Il a utilisé des jetons Keycloak réels. Une seconde exécution a validé le nouveau script `scripts/devops/smoke-business-e2e.py`, avec un client OIDC temporaire supprimé après le test. Le guide se trouve dans [smoke-test.md](smoke-test.md).

## Commandes de vérification Java

Depuis chaque répertoire de service Java sous Windows

```powershell
.\mvnw.cmd -o verify -Dspring.profiles.active=local -Dsecurity.oauth2.enabled=false
```

Pour le parcours intégré, suivre le [guide du test local](smoke-test.md).

## Limites

Le test a été exécuté dans une copie isolée, avec un correctif local des permissions du fichier cookie du volume RabbitMQ de test. Ce correctif n’a pas été appliqué au dépôt. Le test ne valide pas l’interface Flutter ou Angular et ne couvre pas les scénarios négatifs d’autorisation. La configuration de test et les secrets ne sont pas versionnés.
