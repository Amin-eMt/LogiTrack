# Vérification d'intégration backend

> **Note d'historique :** les résultats ci-dessous précèdent l'intégration de la PR #24. Pour l'état courant, consulter [la passation mise à jour](demo-handoff-amine-marouane.md). La PR #24 a été fusionnée dans `develop` au commit `4d9b666`; ses builds .NET et Angular ont réussi, et Amine a confirmé le parcours de démonstration avec les vrais services.

## Résultats

- Java Fleet et Shipment ont passé 14 et 21 tests Maven.
- Un test sur PostgreSQL Docker neuf a vérifié Flyway, les références UUID,
  plusieurs ressources par transporteur et une affectation Shipment → Fleet.
- La démo Docker Java a réussi avec des JWT réels, la réservation Fleet et
  les refus d'accès attendus. Le volume RabbitMQ isolé a nécessité une
  correction de propriété du fichier cookie au premier démarrage.
- Les PR #7, #11 et #21 ont été assemblées dans une copie locale détachée
  avec la PR Java #22. Aucune fusion GitHub n'a été effectuée.
- La solution .NET compile dans cette copie. Les tests de stockage et de
  consommation RabbitMQ des notifications ont réussi.
- Le smoke YARP de #20 a réussi pour les routes de santé et les refus sans JWT.
  Avec un JWT chauffeur du realm Java, Shipment a répondu 200 et la passerelle
  configurée pour l'audience .NET a répondu 401.

## Points à régler avec Amine

1. Choisir une configuration Keycloak commune. Le realm de démo Java utilise
   notamment `chauffeur`, tandis que la politique .NET exige `driver`.
   Les deux fichiers de realm contiennent aussi des audiences différentes.
   Vérifier les audiences Fleet, Shipment et .NET, ainsi que le rôle de
   service `tracking-service` avec de vrais jetons.
2. Compléter et vérifier les routes YARP pour les profils, transporteurs,
   chauffeurs et véhicules. Vérifier aussi la politique des réservations
   internes, accessibles uniquement au client de service autorisé.
3. Le démarrage de mission et les notifications de #11 et #21 utilisent des
   magasins en mémoire. Définir la persistance et la reprise attendues.
4. Tester le parcours réel demande → offre → réservation → démarrage de
   mission → notification. GPS, incidents, livraison et QR restent à
   intégrer et valider selon le périmètre retenu ensemble.
5. Vérifier l'historique Flyway sur une base de test et la reprise d'une
   compensation Fleet interrompue avant une utilisation partagée.

Les tests isolés ne valident pas encore le parcours métier complet. Les
ajustements des contrats et de la configuration commune restent à convenir
avec Amine.
