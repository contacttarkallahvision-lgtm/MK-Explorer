# MK Explorer 2.2

Gestionnaire de fichiers Android conçu pour fonctionner d'abord hors ligne, avec des fonctions avancées connectées lorsqu'Internet est disponible.

## Principes du projet

- Analyse et opérations locales sans connexion Internet lorsque les API Android le permettent.
- Fonctions avancées en ligne séparées des fonctions essentielles hors ligne.
- Suppression automatisée uniquement après confirmation explicite de l'utilisateur.
- Gestion des applications installées : archivage ou désactivation uniquement lorsque la version d'Android, les privilèges disponibles et les API système l'autorisent.
- Respect du modèle de sécurité Android : aucune promesse d'accès root, d'espionnage ou de contrôle silencieux d'autres applications.

## Feuille de route

1. Construire une interface Android native.
2. Ajouter l'exploration des fichiers et dossiers avec les autorisations Android appropriées.
3. Ajouter les analyses locales hors ligne.
4. Ajouter séparément les fonctions avancées nécessitant Internet.
5. Ajouter les opérations sensibles avec confirmation explicite et gestion des erreurs.

## État

Socle Android initialisé dans le dépôt. La compilation, les tests sur appareil et les fonctionnalités restent à réaliser et à vérifier.
