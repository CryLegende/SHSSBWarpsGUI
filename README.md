<div align="center">

<img src="assets/logo.png" alt="SkyHand" width="140">

# SHSSBWarpsGUI

*Menus des warps d'île SuperiorSkyblock2 : liste, téléportation, nom, icône et description.*

<img src="https://img.shields.io/badge/Paper-26.3-f2a900?style=for-the-badge" alt="Paper 26.3"> <img src="https://img.shields.io/badge/Java-25-e76f00?style=for-the-badge" alt="Java 25"> <img src="https://img.shields.io/badge/SkyHand-Opale-3aa655?style=for-the-badge" alt="SkyHand Opale">

</div>

---

## Présentation

Menus des warps d'île SuperiorSkyblock2 : liste, téléportation, nom, icône et description.

Utilisé sur : **Opale**.

### Liste des warps et favoris

`/is warps` montre une tête par chef d'île qui a au moins un warp public : les warps mis en avant d'abord, puis les chefs en ligne, puis les plus visités. Un **Shift-Clic** sur une tête ajoute le joueur aux favoris, ou l'en retire ; le menu reste ouvert, à la même page, et la ligne des favoris (en haut) se met à jour.

Seuls les favoris montrés par la liste comptent dans la limite (`favorites.max-count`). Un favori dont le chef n'a plus aucun warp public disparaît des données de tout le monde (fichier, et base en mode réseau) :

- tout de suite quand le dernier warp public est supprimé ou rendu privé, ou quand l'île est dissoute, par le menu du plugin comme par les commandes et menus de SuperiorSkyblock2 ;
- sinon à l'ouverture du menu et par un passage toutes les dix minutes, seulement s'il est vu mort deux fois à au moins deux minutes d'écart, et seulement quand le serveur connaît toutes les îles (seul, ou en réseau avec SHSkyBridge) : une île pas encore chargée, ou tout juste créée sur un autre serveur, n'efface rien.

Un warp renommé garde ses visites et sa mise en avant ; le compteur d'un warp supprimé disparaît. Une île cédée à un autre chef (commande, menu ou staff de SuperiorSkyblock2) garde tout : dans les favoris de chaque joueur, l'ancien chef devient le nouveau à la même place (un joueur qui avait les deux en garde un, le nouveau chef ne garde pas sa propre île), et les visites et les mises en avant payées passent au nouveau chef avec leur échéance.

### Warps privés, téléportation et visites

Un warp privé n'apparaît pas dans la liste et n'est visible et utilisable que par les membres de l'île, comme dans SuperiorSkyblock2 (et par le staff : `shssbwarpsgui.admin.editothers` pour le voir, `superior.admin.bypass` pour s'y téléporter). Les warps d'une île s'ouvrent toujours au nom de son chef, même par un membre (`/is warp`).

Un clic sur un warp passe par la téléportation de SuperiorSkyblock2 : son délai (`warps-warmup`), annulé si le joueur bouge, ses messages et son contrôle de l'emplacement. La visite est comptée quand le joueur arrive au warp (pas s'il annule), au plus une fois par joueur et par warp pendant `visit-counter.cooldown-seconds` ; les membres de l'île ne comptent pas.

La mise en avant payante est refusée pour un warp privé ou supprimé entre-temps. Une icône de warp (`/is editwarp <warp> confirmicon`) garde l'aspect de l'objet en main mais pas son contenu (boîte de shulker, sac, livre) : rien de lourd ne part dans le menu des visiteurs.

### Têtes de joueurs

Les têtes des menus (une par joueur dans la liste des warps, celle des informations sur l'île) portent le skin du joueur tel que [SHSkins](https://github.com/CryLegende/SHSkins) le connaît : le serveur est en mode hors ligne, et le skin d'un joueur n'est pas celui du compte Mojang du même nom. SHSkins garde les skins en mémoire sur chaque serveur : la tête est complète dès l'ouverture du menu, sans requête réseau ni fichier de cache. Sans SHSkins, ou pour un joueur qu'il ne connaît pas, la tête garde le skin par défaut.

### Saisies par dialogue natif (clients 1.21.6 et plus)

Depuis le menu de gestion d'un warp (clic droit sur le warp), les saisies s'ouvrent dans une fenêtre Minecraft avec les boutons **Valider** et **Annuler** (Échap annule) :

- **Renommer** : champ de texte prérempli avec le nom actuel (longueur visible maximale des noms d'île de SuperiorSkyblock2, nom déjà pris sur l'île).
- **Description** : champ multiligne, une ligne de description par ligne du champ (le séparateur `//` du chat marche aussi), prérempli avec la description actuelle. Chaque ligne est grise sauf si elle commence par un code couleur, `manage-warp-gui.max-lore-lines` lignes au maximum ; un champ vide efface la description.
- **Suppression** : fenêtre de confirmation Oui / Non à la place du menu de confirmation ; Non ou Échap revient au menu de gestion.

Les erreurs s'affichent en rouge dans la fenêtre, qui se rouvre avec le texte déjà saisi. Le warp est revérifié au moment d'agir : île et warp toujours là, joueur membre de l'île ou `shssbwarpsgui.admin.editothers`.

Les clients plus anciens, ou `dialogues.actif: false`, saisissent dans le chat (`annuler`, `fin`, `clear`, `//`) et gardent le menu de confirmation. Avec ViaVersion, le plugin lit la version du client (`dialogues.min-protocol`, 771 = 1.21.6) ; sans ViaVersion tous les clients reçoivent le dialogue. Le choix de l'icône (objet en main) et la mise en avant payante ne passent pas par ces fenêtres.

Chaque fenêtre porte un jeton secret à usage unique, valable `dialogues.expiration` secondes : un clic ancien, rejoué, forgé ou venant d'un autre joueur est ignoré.

- **Rendu des fenêtres** : le titre est la première ligne du texte (la barre de titre ne garde que l'icône d'avertissement du client) et le joueur est aveuglé (effet Cécité) tant que la fenêtre est affichée, le texte se lit sur fond noir. L'effet est retiré dès que le joueur clique un bouton du dialogue, sinon dès qu'il tourne la caméra, se déplace ou ouvre un inventaire ; un joueur déjà aveugle pour une autre raison n'est pas touché. Option `aveugler-pendant-dialogues` (`true` par défaut).

### Mode réseau (plusieurs serveurs Opale)

Avec [SHNetwork](https://github.com/CryLegende/SHNetwork) et `reseau.actif: true` (valeur par défaut), les favoris, les compteurs de visites et les warps mis en avant sont dans la base commune et un joueur retrouve les mêmes favoris, les mêmes compteurs et les mêmes warps mis en avant sur tous les serveurs. Sans SHNetwork, ou avec `actif: false`, ces données restent dans `favorites.yml`, `warp_visits.yml` et `featured_warps.yml`, et aucune connexion à la base n'est ouverte.

| Donnée | Fichier local | Table commune | Fonctionnement |
|---|---|---|---|
| Favoris d'un joueur | `favorites.yml` | `shssbwarps_favorites` (viewer, target) | une ligne ajoutée ou retirée à chaque clic ; relus à l'arrivée du joueur, une fois que le serveur de départ a fini d'écrire (barrière de SHNetwork) ; un chef sans warp public est retiré de toutes les lignes, une île cédée y passe au nouveau chef, et la mémoire des autres serveurs suit par un message |
| Visites d'un warp | `warp_visits.yml` | `shssbwarps_visits` (owner, warp, visits) | `visits = visits + 1` à chaque visite : deux serveurs qui comptent en même temps ne perdent rien ; le délai entre deux visites du même joueur reste propre à chaque serveur ; le compteur suit un warp renommé |
| Warps mis en avant | `featured_warps.yml` | `shssbwarps_featured` (owner, warp, warp_name, expiry) | écrits à la mise en avant, relus par les autres serveurs dès l'annonce du changement ; une mise en avant échue est retirée une seule fois pour tout le réseau (la suppression de la ligne désigne le serveur qui prévient le propriétaire, où qu'il soit) |

Les menus ne lisent jamais la base : compteurs et mises en avant sont gardés en mémoire et relus toutes les `reseau.rafraichissement-secondes` secondes, hors du fil principal ; les écritures partent sur un fil à part.

Ce qui change aussi en réseau :

- **Statut « En Ligne »** : un propriétaire connecté sur un autre serveur est « En Ligne » dans la liste des warps et compté dans « Membres en ligne » ; la liste met en tête les propriétaires en ligne sur tout le réseau. Un joueur invisible n'est masqué que sur son propre serveur (l'invisibilité d'un joueur d'un autre serveur n'est pas connue).
- **`/is warps <pseudo>`** reconnaît un joueur qui n'a joué que sur un autre serveur (SuperiorSkyblock2 connaît tous les joueurs) et la complétion propose les joueurs de tout le réseau.
- **Liste des warps** : avec [SHSkyBridge](https://github.com/CryLegende/SHSkyBridge), chaque serveur connaît toutes les îles et tous leurs warps : la liste est celle du réseau entier sans rien lire d'autre.
- **Téléportation à un warp d'une île hébergée par un autre serveur** : après le délai de téléportation de SuperiorSkyblock2 (annulé si le joueur bouge), le joueur est envoyé sur le serveur de l'île, à l'emplacement du warp, après les contrôles habituels (warp privé, île verrouillée, joueur banni). Le plugin ne passe pas par `Island#warpPlayer` pour ces îles : SuperiorSkyblock2 y vérifie que le bloc du warp est sûr dans la copie du monde de ce serveur, qui est périmée, et avec `delete-unsafe-warps: true` il supprimerait le warp pour tout le réseau. L'hôte d'une île est lu dans la table `island_host` de SHSkyBridge ; une île sans ligne est chez `reseau.hote-par-defaut`, ou, s'il est vide, chez `hote-par-defaut` de SHSkyBridge. Sans SHSkyBridge, c'est la téléportation de SuperiorSkyblock2.

`/shssbwarpsgui import` (permission `shssbwarpsgui.admin.import`) copie une fois `favorites.yml`, `warp_visits.yml` et `featured_warps.yml` dans la base, sans rien écraser (un favori déjà là reste, un compteur garde le plus grand total, une mise en avant l'échéance la plus tardive) ; elle peut être relancée. À faire à l'activation du mode réseau : en mode réseau, les fichiers ne sont pas lus.

L'utilisateur MariaDB de `reseau.base-de-donnees` doit pouvoir créer les trois tables (ou elles existent déjà) et lire `island_host`.

## Dépendances

- Obligatoires : `SuperiorSkyblock2`, `Vault`
- Optionnelles : `PlaceholderAPI`, `ViaVersion`, `SHSkins` (skin des têtes de joueurs), `SHNetwork` (mode réseau), `SHSkyBridge` (warps d'îles hébergées par un autre serveur)

## Commandes

Commandes joueur : ce sont des sous-commandes de `/is` de SuperiorSkyblock2, interceptées par le plugin.

| Commande | Alias | Description | Permission |
|---|---|---|---|
| `/is warps [joueur]` | — | Liste des warps de tous les joueurs, ou ceux de l'île d'un joueur. | `shssbwarpsgui.use`, `shssbwarpsgui.warps.list.other` |
| `/is warp [nom]` | — | Warps de votre île, ou téléportation à l'un d'eux. | `shssbwarpsgui.warp.self`, `shssbwarpsgui.warp.teleport` |
| `/is editwarp <warp> <confirmicon\|rename>` | — | L'objet en main devient l'icône du warp, ou renomme le warp. | `shssbwarpsgui.warp.edit` |

Administration :

| Commande | Alias | Description | Permission |
|---|---|---|---|
| `/shssbwarpsgui reload` | `/swgadmin`, `/shssbwarps` | Recharge `config.yml` et `messages.yml` ; si un fichier est illisible, l'ancienne configuration reste active. Ne touche ni aux favoris, ni aux visites, ni aux warps mis en avant. La section `reseau` demande un redémarrage. | `shssbwarpsgui.admin.reload` |
| `/shssbwarpsgui import` | `/swgadmin`, `/shssbwarps` | Avec SHNetwork : copie les fichiers dans la base du réseau. | `shssbwarpsgui.admin.import` |
| `/shssbwarpsgui featured` | `/swgadmin`, `/shssbwarps` | Liste les warps mis en avant avec leur propriétaire et leur échéance. | `shssbwarpsgui.admin.featured` |

Les sous-commandes d'administration marchent aussi depuis la console. Le bouton retour des warps d'un joueur ouverts par `/is warp`, `/is warps <joueur>` ou un classement mène à la liste des warps de tous les joueurs.

## Permissions

| Permission | Description | Par défaut |
|---|---|---|
| `shssbwarpsgui.use` | Ouvrir la liste des warps de tous les joueurs avec `/is warps`. | `true` |
| `shssbwarpsgui.warps.list.other` | Voir les warps de l'île d'un autre joueur avec `/is warps <pseudo>`. | `true` |
| `shssbwarpsgui.warp.self` | Voir les warps de son île avec `/is warp`. | `true` |
| `shssbwarpsgui.warp.teleport` | Se téléporter à un warp de son île avec `/is warp <nom>`. | `true` |
| `shssbwarpsgui.warp.edit` | Changer l'icône ou le nom d'un warp de son île avec `/is editwarp`. | `true` |
| `shssbwarpsgui.admin` | Toutes les sous-commandes de `/shssbwarpsgui` (parent de `admin.reload`, `admin.import`, `admin.featured`). | `op` |
| `shssbwarpsgui.admin.reload` | `/shssbwarpsgui reload`. | `op` |
| `shssbwarpsgui.admin.import` | `/shssbwarpsgui import`. | `op` |
| `shssbwarpsgui.admin.featured` | `/shssbwarpsgui featured`. | `op` |
| `shssbwarpsgui.admin.editothers` | Voir et gérer les warps d'une autre île, warps privés compris (menu de gestion). | `op` |
| `shssbwarpsgui.admin.featureothers` | Mettre en avant ou retirer la mise en avant du warp d'un autre joueur. | `op` |

## Configuration

Fichiers par défaut, avec des valeurs d'exemple. Cliquez sur un fichier pour l'ouvrir :

<pre>
plugins/SHSSBWarpsGUI/
├── <a href="src/main/resources/config.yml">config.yml</a>     résumé des commandes et des permissions, menus, mise en avant, favoris, compteur de visites, dialogues (réglages), mode réseau
└── <a href="src/main/resources/messages.yml">messages.yml</a>   tous les textes : messages, gestion d'un warp, favoris, mise en avant, confirmations, textes des dialogues
</pre>

La section `reseau` (mode réseau, base de données, délais) ne sert qu'avec SHNetwork et demande un redémarrage ; ses textes (import, warp payant) restent dans `config.yml`.

Une option ou un texte qu'une version du plugin apporte est ajouté seul au `config.yml` ou au `messages.yml` du serveur, avec son commentaire, à côté des options voisines ; les valeurs, les commentaires et la mise en page du fichier du serveur ne changent pas (les objets d'exemple des menus ne sont jamais recopiés). Une clé qui manque encore est lue dans le fichier embarqué dans le jar. Quand `messages.yml` n'existe pas encore, il est créé avec les textes des sections de messages de `config.yml` quand elles s'y trouvent.

## Compilation

Java 25 et Maven :

```bash
mvn clean package
```

Le jar est généré dans `target/` ; `mvn clean package` lance aussi les tests unitaires (`src/test`).

Le plugin compile contre l'API de SHSkins : le jar de SHSkins doit d'abord être installé dans le dépôt Maven local (`mvn install` dans `SHSkins-Velocity`).

---

<div align="center">

<sub>Développé par <b>Cry_Legende</b> pour le serveur <b>SkyHand</b> · Tous droits réservés</sub>

</div>
