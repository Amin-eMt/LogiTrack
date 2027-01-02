# Surveillance locale des services

Le script vérifie les points de santé de YARP, Identity & Fleet, Shipment,
Tracking et Notification à travers la passerelle.

```powershell
python scripts/devops/check-health.py
python scripts/devops/check-health.py --interval 10 --count 6
```

Chaque passage écrit une ligne JSON avec l’heure UTC, le statut HTTP, l’état
et la latence de chaque route. Un état incorrect ou une erreur réseau entraîne
un code de sortie 1. En mode périodique, toute erreur observée est conservée
dans le code de sortie final. `Ctrl+C` interrompt la surveillance.

Pour un autre port local, utiliser `--gateway http://127.0.0.1:5000`.
Ces contrôles indiquent la santé déclarée par les services et la disponibilité
des routes YARP. Ils ne mesurent pas les métriques métier et ne remplacent pas
des alertes en production.

Vérification hors ligne des utilitaires de test

```powershell
python -m unittest discover -s scripts/devops -p "test_*.py"
```
