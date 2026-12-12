# MK Explorer 2.3

Gestionnaire de fichiers Android conçu autour du fonctionnement local, de la transparence et du respect des autorisations du système.

## Fonctionnalités intégrées

### Fichiers
- Sélection d'un dossier avec le sélecteur officiel Android (Storage Access Framework).
- Navigation dans les sous-dossiers et retour au dossier précédent.
- Recherche par nom et tri par nom, taille ou date.
- Ouverture des fichiers avec une application compatible.
- Création de fichiers et de dossiers.
- Renommage, copie et déplacement.
- Partage des fichiers avec les applications Android.
- Consultation des propriétés (type, taille, date et emplacement).
- Favoris locaux pour retrouver rapidement des éléments.
- Historique local des 20 derniers fichiers ouverts, avec réouverture rapide et effacement de la liste sans supprimer les fichiers.
- Filtres par catégories : images, vidéos, audio, documents, archives et APK.
- Affichage au choix en liste ou en grille à deux colonnes.
- Affichage optionnel des fichiers cachés.
- Sélection multiple avec copie groupée, déplacement groupé (copie vérifiée avant suppression des originaux) et suppression groupée avec confirmation.
- Création et extraction d'archives ZIP, avec contrôle des chemins, limite de 1 000 entrées et de 512 Mo décompressés.
- Suppression uniquement après confirmation explicite.

### Applications
- Liste des applications accessibles depuis le lanceur Android.
- Ouverture d'une application et accès à sa fiche système.
- L'archivage ou la désactivation restent soumis aux possibilités d'Android et aux droits accordés par le fabricant ou l'administrateur de l'appareil. MK Explorer ne contourne pas ces restrictions.

### Sécurité et stockage
- Analyse locale des autorisations sensibles déclarées par les applications visibles.
- Tableau de bord et historique local des analyses.
- Analyse récursive du dossier sélectionné : nombre de fichiers et dossiers, taille totale, éléments masqués et types de fichiers à examiner.
- Repérage heuristique de scripts, exécutables, paquets APK et doubles extensions.
- Recherche facultative de réputation via VirusTotal : après confirmation, l'application calcule localement l'empreinte SHA-256 et ouvre la recherche de cette empreinte. Le fichier lui-même n'est pas téléversé par MK Explorer.

## Limites importantes

- Une autorisation déclarée par une application n'est pas nécessairement accordée.
- Un type de fichier signalé ou une double extension ne prouve pas qu'un fichier est malveillant. L'analyse locale n'est pas un antivirus et ne lit pas le contenu pour détecter tous les logiciels malveillants.
- La recherche VirusTotal nécessite une connexion Internet et dépend du service tiers. Seule l'empreinte SHA-256 est transmise lors de cette action explicite.
- L'analyse du stockage est limitée à 20 000 éléments par lancement et à 200 éléments signalés affichés.
- La liste des applications dépend de la visibilité autorisée par Android. Les opérations de désactivation/archivage ne sont pas forcées.
- Aucune IA générative distante n'est embarquée : les contrôles locaux sont heuristiques et fonctionnent sans clé API. La recherche en ligne est une consultation externe, pas une réponse d'IA intégrée.

## Confidentialité

- Les explorations, statistiques et historiques sont traités localement sur l'appareil.
- MK Explorer n'envoie pas automatiquement le contenu des fichiers.
- Toute recherche de réputation en ligne est déclenchée manuellement et après confirmation.

## Compilation

Le dépôt contient un workflow GitHub Actions qui compile l'APK de débogage (assembleDebug) avec Java 17, Gradle 8.9 et Android SDK 35.

1. Ouvrir l'onglet Actions du dépôt.
2. Choisir le dernier workflow Android build terminé avec succès.
3. Télécharger l'artefact MK-Explorer-2.3.0-debug.

L'APK de débogage sert aux essais et à l'installation manuelle. Une publication Play Store nécessite une version release signée avec une clé de signature gérée par le propriétaire du projet.

## Configuration Android

- Application : com.mkexplorer
- Version : 2.3.0
- minSdk: 23
- targetSdk: 35
- versionCode: 3
