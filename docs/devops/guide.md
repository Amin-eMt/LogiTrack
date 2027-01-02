# DevOps LogiTrack

## GitHub

Le dépôt est Amin-eMt/LogiTrack. Le travail se fait sur une branche feature,
avec une PR vers develop et une revue par le binôme. main est réservé aux
versions stables. Ne jamais ajouter les fichiers .env ni les secrets locaux.

## Docker

Depuis la racine, construire les images avec

```powershell
docker compose -f docker-compose.devops.yml build
```

Ce fichier sert à construire les images des applications. Le démarrage métier
complet utilise la configuration locale du projet, Keycloak, RabbitMQ et les
variables décrites dans README.md et scripts/Start-LocalDockerJava.ps1.
Les images .NET utilisent les projets existants et leurs fichiers partagés.
Angular est servi par Nginx. Les images seules ne configurent pas Keycloak.

## Azure Pipelines

Dans Azure DevOps, créer un pipeline depuis GitHub et sélectionner
azure-pipelines.yml. Autoriser la connexion au dépôt. Le pipeline valide Java
avec Maven, .NET avec dotnet et Angular avec npm, puis construit les images.
Configurer la validation des PR GitHub dans Azure DevOps si nécessaire.
Aucun déploiement cloud n’est lancé par ce pipeline.

## Monitoring

Avec la pile locale complète démarrée et YARP accessible sur le port 5000

```powershell
python scripts/monitor-health.py --gateway http://localhost:5000
```

Le script contrôle le statut HTTP et le contenu des routes de santé de YARP,
Fleet, Shipment, Tracking et Notifications. Un échec renvoie un code non nul.
Conserver la sortie datée dans Confluence. Ce contrôle ponctuel ne fournit
pas de collecte continue ni d’alertes. Pour une extension, définir avec le
binôme un système de collecte et des seuils d’alerte.
