# DistoGCal

Application bureau pour windows uniquement, permettant de créer et mettre à jour un google calendar (gcal) à partir d'un json de Distorama.

## Spécification fonctionnelle

### Visualiser les événements à ajouter et à mettre à jour

Au démarrage de l’application (si un compte google est configuré), la fenêtre afficher la liste des événements issue de distorama du mois courant. En faisant une comparaison avec les dernières données du distorama et le contenu du gcal.
Les événement sont comparés en utilisant date et lieu, un événement est considéré égal si le jour et le lieu normalisé sont égaux.
La règle de comparaison de lieu pour les normaliser:
- ne garder que la partie avant la première virgule
- supprimer les mots de 3 caractères ou moins
- supprimer les accents
- comparer en ignorant la case

Un événement nouveau par rapport à la dernière version distorama et absent du gcal : est sélectionné par défaut et à un fond vert.
Un événement existant dans gcal : est non sélectionné par défaut, sans couleur de fond.
Un événement déjà existant dans la dernière version distorama et identique : est non sélectionné par défaut, sans couleur de fond.
Un événement différent par rapport à la dernière version distorama et présent dans gcal : est sélectionné par défaut et à un fond bleu.
Un événement existait dans la dernière version mais n'existe plus, il est considéré supprimé, il est sélectionné par défaut et à un fond rouge.

La liste des événements ne tient compte que du mois courant, elle est trié par date chronologique.
Pour chaque jour, un titre avec le jour (Mardi 4 novembre) et un tableau.
Les tableaux ont 3 colonnes, la premiere colonne est la dernière valeur enregistrée, la 2eme colonne est la nouvelle valeur, la 3eme est la valeur de gcal. Si les valeurs de la colonne 1 et 2 sont différentes, les différences sont surlignées.
Les colonnes 1 et 2 sont affichées avec la valeur desc puis retour à la ligne et details.

### Lancer la mise à jour du gcal des événements sélectionnés

Effectue la mise à jour du gcal en fonction des événements sélectionnées, enregistre l’état de ce qui est enregistré et sélectionné.
Si un événement n’existe pas dans gcal, il est créé, sinon il est mis à jour.

Lors de la création d’un événement gcal, ajouter à la fin de la description du gcal sur une nouvelle ligne et séparé par une ligne blanche : “Source : https://distorama.neocities.org/”
La correspondance entre le json et gcal est :
- les dates sont au format yyyy-MM-dd
- “desc” correspond au titre de l’événement
- “details” contient : [lieu] - [heure de début] - [description]
  - parfois l’heure de début est absente : [lieu] - [description], dans ce cas l’heure par défaut est 20h
  - parfois l’heure de fin est également présente [lieu] - [heure de début] à [heure de fin] - [description]
  - les heures sont au format HH'h' ou HH'h'mm
- calcul de l’heure de fin, durée par défaut est 3h mais pas après minuit. Certains lieux on des règles spéciales :
  - le ravelin, l'heure de fin 22h30
  - la mécanique des fluide, l'heure de fin est 22h si l'heure de début est inférieur ou égale à 20h
  - le winger, l'heure de fin est 21h30

Si le details est vide, laisser le lieu vide, mettre les heures par défaut et laisser la description vide.

### S'authentifier sur google, et choisir quel calendrier utiliser

Au démarrage de l'application, si aucun compte google n’est configuré, l’utilisateur est invité à se connecter et choisir le calendrier parmi tous ses calendrier.
Le token d’authentification est enregistré pour ne pas se connecter à chaque fois.
L’utilisateur peut se déconnecter et supprimer les informations de connexion enregistrées.

### Gestion des erreurs

Faire un fichier de log dans le répertoire courant avec JUL.
Si une erreur surviens, ouvrir un dialog à la fin de l'opération indiquant simplement qu'une erreur c'est produite.
Si c'est une erreur d'authentification, inviter l'utilisateur à se ré-authentifier.

## Spécification technique 

### Stack technique

- Java 25
- JavaFX natif
- build maven avec un seul module
- APIv3 pour google calendar en utilisant la librairie de google

### OAuth flow

L'application écoute en http sur un port libre (en incrémentant si le port est pris)
L'application ouvre la page d'authent google (avec Desktop.getDesktop().browse()) avec un redirect_uri en http://localhost
L'application recoit les info sur le port ouvert.

### Persistance de données

Un fichier json dans le répertoire utilisateur appdata, contenant le token d'authentification et l'état des dernières données distorama.
Par exemple :
```json
{
  "authent": {
    "accesToken": "",
    "refreshToken": ""
  }
  "distorama": {
    "lastFetch": "2024-04-13T08:30:00Z"
    "state": [
      {
        "date": "2026-08-05",
        "events": [
          {"desc": "Rural Art System (RAS2026) : Camp de vacances (jusqu'au 12/08)", "details": "Terreblanque"},
          {"desc": "DEAFEN (raw violence crust) + BARRAKAS (raw pk/Costa Rica)", "details": "La Mécanique des Fluides - 20h"},
          {"desc": "VELLEITY (hyper éléctroacoustique/Mars.", "details": "Le Caméléon - 20h - 5€ min."}         
        ]
      },
      {
        "date": "2026-08-06",
        "events": [
          {"desc": "LES PANTOUFLES (noise)","details": "Le Ravelin - 20h - 5/7€"}
        ]
      }
    ]
  }
}
```

### Autres décisions

Les données sont récupéré uniquement au démarrage.
Url de récupération du json: https://distorama.neocities.org/events.json
Un exemple dans le fichier eventsExample.json
Le format du json est défini dans eventsSchema.json

Code et commentaires en anglais.
