# Séance d'encadrement LogiTrack — déroulé court

## Ce qu'il faut montrer

1. Ouvrir `docs/rapport/fiche-encadrement.pdf` : trois pages sur le binôme, les résultats vérifiés et les limites. Le rapport PFA plus long est dans `docs/rapport/rapport-pfa-logitrack.tex` et reste en cours de rédaction. `docs/rapport/apercu-interface-avancement.png` sert de capture de secours si la page web ne peut pas être ouverte.
2. Dans `frontend/web-angular`, exécuter `npm start`, puis ouvrir `http://localhost:4200/`. La page présente le parcours et les modules. Sans services démarrés, la présentation reste visible, mais les boutons de lecture en direct ne renverront pas de données.
3. Si Keycloak et les services sont prêts, se connecter, vérifier la passerelle et les services, puis consulter une position d'expédition et les notifications d'un compte autorisé. Ne montrer un résultat en direct que si le test du jour l'a confirmé.
4. Montrer les preuves dans `docs/architecture/demo-integration-check.md` : tests Java, contrôles de rôle, GPS, SignalR et notification via RabbitMQ. Pour la notification, `scripts/smoke-protected-notification.ps1 -Offline` reconstruit et démarre temporairement les services Java, Notification et RabbitMQ ; il exige Keycloak local, Docker et les fichiers de configuration privés déjà présents. Il arrête les services qu'il a lancés à la fin.
5. Conclure par les tâches restantes : revues et fusions des PR, essais navigateur complets, persistance, livraison QR, captures et diagrammes du rapport.

## Avant d'entrer en séance

- Vérifier l'orthographe des deux noms et renseigner établissement, encadrant et année universitaire dans la fiche et le rapport.
- Ouvrir le PDF et la page Angular avant l'arrivée de l'encadrant. La page web utilise l'URL `http://localhost:4200/` ; Keycloak et YARP utilisent respectivement `http://localhost:8180/` et `http://localhost:5000/` dans la configuration locale.
- Si le démarrage des services est incertain, conserver le PDF et les résultats de tests datés comme support principal. Une compilation Angular réussie ne prouve pas le fonctionnement navigateur de bout en bout.
- Ne pas afficher de mots de passe, de jetons, de `.env` ni de fichiers `*.local.json` pendant la démonstration.

## Message oral en 30 secondes

> Nous développons LogiTrack à deux, chacun sur son poste. Marouane a réalisé les services Java pour les demandes, les offres, la flotte et l'affectation. Amine a réalisé la passerelle et les services .NET de suivi GPS et de notification. Nous avons testé localement le parcours protégé jusqu'à l'envoi GPS et, séparément, l'événement d'affectation jusqu'à la notification du chauffeur. Nous présentons aujourd'hui une interface d'avancement ; il reste l'intégration finale des PR, la persistance et la livraison avec preuve.

## Vérification rapide avant présentation

Depuis la racine du dépôt :

```powershell
npm --prefix frontend/web-angular run build
git status --short
```

Le premier résultat attendu est une compilation Angular sans erreur. Le second permet de voir les changements locaux de la branche de démonstration avant toute synchronisation Git.
