# FordHome

Application Android personnelle pour piloter un Ford Kuga hybride rechargeable, plus simple et plus rapide que FordPass.

- **Véhicule** : verrouillage, batterie et essence en un coup d'œil, démarrage à distance, chauffage ou climatisation avec la température voulue.
- **Consommation** : énergie consommée pendant les recharges, par jour, semaine, mois, année ou sur une période choisie, avec le coût estimé.

## Installer l'APK

Chaque push sur `main` compile l'application avec GitHub Actions. Depuis le téléphone Android, ouvrir la page
[Releases › latest](../../releases/tag/latest), télécharger `FordHome.apk` et l'installer (autoriser l'installation
depuis le navigateur si Android le demande).

## Fonctionnement

L'app utilise l'API non officielle de FordPass, la même que l'app Ford, en s'appuyant sur le travail de
l'intégration Home Assistant [marq24/ha-fordpass](https://github.com/marq24/ha-fordpass) :

- connexion au compte Ford dans une page web intégrée (les jetons sont chiffrés avec l'Android Keystore) ;
- état de la voiture en temps réel par websocket tant que l'app est ouverte ;
- historique des recharges : Ford ne renvoie que les 20 dernières recharges faites à un lieu de recharge enregistré dans FordPass,
  l'app les conserve ensuite sur le téléphone pour les graphiques sur de longues périodes.

À savoir :

- Ford peut changer son API à tout moment ; il est conseillé d'utiliser un second compte FordPass partagé avec la voiture.
- Le réveil de la voiture (bouton actualiser) est limité à 20 fois par 24 h pour ne pas vider la batterie 12 V.
- Ce projet n'est pas affilié à Ford.

## Compiler soi-même

```
./gradlew assembleRelease
```

Pour que les mises à jour s'installent par-dessus la version précédente, la CI signe l'APK avec la clé fournie dans les
secrets `FORDHOME_KEYSTORE_B64`, `FORDHOME_KEYSTORE_PASSWORD`, `FORDHOME_KEY_ALIAS` et `FORDHOME_KEY_PASSWORD`.
