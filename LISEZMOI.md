# Fuscall

## Obtenir l'APK
1. Créer un dépôt GitHub et y envoyer tout le contenu de ce dossier (y compris `.github`).
2. Onglet Actions > APK > télécharger `Fuscall-apk`.
3. Installer l'APK sur le téléphone.

## Utilisation
1. Autoriser les contacts et les appels, puis choisir Fuscall comme application Téléphone.
2. Cocher les personnes et toucher « Appeler le groupe ».

## Groupes et messages
- Cocher des contacts puis « Enregistrer » pour créer un groupe ; « Groupes » pour le reprendre ou le supprimer.
- « Message » : SMS à chaque membre (facturé par destinataire), ou image par MMS / WhatsApp.
- Un membre absent peut rappeler : il rejoint la conférence (le double appel doit être activé).

## Mise à jour automatique
- Secrets GitHub requis : KEYSTORE_B64 et KEYSTORE_PASSWORD (Settings > Secrets and variables > Actions). Gardez-en une copie privée.
- Chaque envoi sur `main` publie une version ; l'application la propose à son ouverture.

## À savoir
- Si Android bloque une autorisation : Paramètres > Applications > Fuscall > menu ⋮ > Autoriser les paramètres restreints.
- Version d'essai : pas de clavier pendant l'appel ni de journal d'appels.
- Une messagerie vocale qui décroche sera ajoutée à la conférence.
- Pour revenir à l'ancienne application : Paramètres > Applications par défaut > Téléphone.
