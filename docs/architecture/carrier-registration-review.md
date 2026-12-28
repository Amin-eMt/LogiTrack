# Inscription et validation des transporteurs

## Parcours

POST /api/registrations accepte un objet JSON pour CLIENT. Pour TRANSPORTEUR,
envoyer multipart/form-data avec une partie `registration` de type
application/json et une partie `document` contenant un PDF, JPEG ou PNG de
5 Mio maximum. La plaque et la capacité en kg sont requises pour le transporteur.
Les champs acceptés sont nom, prenom, email, password, type, immatriculation et
capaciteKg. Tout champ inconnu est refusé. Le serveur choisit le rôle.

Le client reçoit 201 avec `{"role":"CLIENT","status":"ACTIVE","registrationId":null}`.
Le transporteur reçoit 202 avec `{"role":"TRANSPORTEUR","status":"PENDING","registrationId":"<uuid>"}`.
Son compte Keycloak est désactivé. Le profil Fleet, le véhicule et le chauffeur
partagent le même sujet Keycloak. Le compte devient utilisable après approbation.

## Administration

Toutes ces routes exigent un JWT administrateur (realm role admin ou
administrateur, audience Fleet lorsque sa validation est configurée).

- GET /api/admin/carrier-registrations?page=0&size=20 renvoie une page Spring
  contenant les résumés id, email, status et createdAt. Taille maximale 100.
- GET /api/admin/carrier-registrations/{id}/document renvoie le fichier en
  téléchargement privé avec Cache-Control no-store.
- POST /api/admin/carrier-registrations/{id}/approve active le compte et renvoie
  le résumé APPROVED. Une activation échouée laisse APPROVING et peut être
  relancée. Un dossier refusé ne peut pas être approuvé.
- POST /api/admin/carrier-registrations/{id}/reject renvoie REJECTED et conserve
  le compte désactivé. Un dossier en cours d’activation ne peut pas être refusé.

Les décisions effacent le contenu chiffré du dossier actif. Les sauvegardes de
base restent soumises à leur propre politique de rétention. Prévoir une procédure
de rapprochement pour les comptes refusés ou les activations interrompues.

Erreurs principales 400 validation ou rôle invalide, 401 absence de JWT pour
l’administration, 403 rôle insuffisant, 404 dossier ou document absent, 409
doublon ou état incompatible, 413 fichier trop grand, 429 limite locale de
requêtes, 503 Keycloak ou chiffrement indisponible.

## Configuration

Le client confidentiel `logitrack-registration` doit disposer d’un compte de
service autorisé à gérer les utilisateurs et lire les rôles du realm. Utiliser
les rôles realm existants client et carrier (ou transporteur selon configuration).
La configuration existante REGISTRATION_ENABLED, REGISTRATION_KEYCLOAK_BASE_URL,
REGISTRATION_KEYCLOAK_REALM, REGISTRATION_CLIENT_ID et
REGISTRATION_CLIENT_SECRET doit être fournie au processus Java. Le script local
scripts/configure-registration-local.py provisionne un client lorsque nécessaire.
Ne jamais publier les secrets. Fournir REGISTRATION_DOCUMENT_KEY, une clé AES
256 bits encodée en Base64, depuis le gestionnaire de secrets. Conserver la clé
hors de la base et prévoir sa rotation avec migration des documents existants.

Le chiffrement utilise AES-GCM avec un nonce aléatoire de 12 octets et un tag
de 128 bits. Le type déclaré est contrôlé avec la signature du fichier. Cette
vérification ne constitue pas une analyse antivirus. Prévoir une analyse
antimalware et des limites de débit au niveau de la passerelle avant exposition
publique. Le limiteur mémoire actuel convient à une instance locale.

La route publique YARP POST /api/registrations doit rester accessible. Pour
l’administration, Amine doit ajouter une route YARP vers Fleet pour
/api/admin/carrier-registrations/{**remainder}, avec validation JWT et audience
Fleet. Java vérifie également le rôle. Flutter doit envoyer la partie JSON et
le fichier pour un transporteur, et afficher l’attente pour HTTP 202.

## Vérification

Depuis backend/java/identity-fleet-service, exécuter
`mvn -o test "-Dspring.profiles.active=local" "-Dsecurity.oauth2.enabled=false"`.
Les tests utilisent H2 et des doubles Keycloak. Une vérification avec un vrai
realm, la clé de chiffrement et YARP reste nécessaire avant la démonstration.
