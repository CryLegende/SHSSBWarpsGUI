<div align="center">

<img src="assets/logo.png" alt="SkyHand" width="140">

# SHSSBWarpsGUI

*Menus des warps d'île SuperiorSkyblock2 : liste, téléportation, nom, icône et description.*

<img src="https://img.shields.io/badge/Paper-26.4-f2a900?style=for-the-badge" alt="Paper 26.4"> <img src="https://img.shields.io/badge/Java-25-e76f00?style=for-the-badge" alt="Java 25"> <img src="https://img.shields.io/badge/SkyHand-Opale-3aa655?style=for-the-badge" alt="SkyHand Opale">

</div>

---

## Présentation

Menus des warps d'île SuperiorSkyblock2 : liste, téléportation, nom, icône et description.

Utilisé sur : **Opale**.

### Liste des warps et favoris

`/is warps` montre une tête par chef d'île qui a au moins un warp public : les warps mis en avant d'abord, puis les chefs en ligne, puis les plus visités. Un **Shift-Clic** sur une tête ajoute le joueur aux favoris, ou l'en retire ; le menu reste ouvert, à la même page, et la ligne des favoris (en haut) se met à jour.

Une tête donne, sans l'ouvrir, les noms des warps publics de l'île (`main-gui.warp-names`) : cinq au plus, les mis en avant d'abord, puis les plus visités, et « et 3 autres ». Une île verrouillée le dit à la place.

Les boutons du bas filtrent la même liste :

- **Par catégorie** ouvre le choix des catégories (`warp-categories` : shops, fermes, casinos, décors, autres par défaut), avec le nombre de warps de chacune ; la liste ne montre alors que les warps rangés dedans.
- **Chercher un joueur** demande un texte dans une fenêtre et cherche d'abord un pseudo (chef d'île, puis membres), ensuite le nom de l'île, le nom d'un warp et sa description. Majuscules, accents et signes ne comptent pas (`crylegende` trouve `Cry_Legende`, `pseudo` trouve le joueur Bedrock `.Pseudo`), un début ou un morceau suffit, et une ou deux fautes de frappe sont acceptées quand rien ne correspond. Un seul résultat, ou un pseudo entier, ouvre directement ses warps. Le pseudo d'un joueur sans warp public est dit tel quel, au lieu de proposer ceux qui lui ressemblent. La recherche se fait hors du fil principal.
- **Au hasard** emmène sur une île de la liste affichée où le joueur n'est jamais allé : SuperiorSkyblock2 garde les visiteurs de chaque île et leur dernière visite, quelle que soit la façon d'y venir. Quand il les a toutes vues, c'est la visite la plus ancienne. Jamais la sienne, une île verrouillée ou une île d'où il est banni. L'arrivée est contrôlée avant de partir, comme le ferait SuperiorSkyblock2 : une arrivée dangereuse est passée sans rien dire, et sans que le warp soit supprimé (`random.tries` îles essayées au plus).
- **Revoir tous les warps** n'apparaît que sur une liste filtrée.

Seuls les favoris montrés par la liste comptent dans la limite (`favorites.max-count`). Un favori dont le chef n'a plus aucun warp public disparaît des données de tout le monde (fichier) :

- tout de suite quand le dernier warp public est supprimé ou rendu privé, ou quand l'île est dissoute, par le menu du plugin comme par les commandes et menus de SuperiorSkyblock2 ;
- sinon à l'ouverture du menu et par un passage toutes les dix minutes, seulement s'il est vu mort deux fois à au moins deux minutes d'écart: une île pas encore chargée n'efface rien.

Un warp renommé garde ses visites et sa mise en avant ; le compteur d'un warp supprimé disparaît. Une île cédée à un autre chef (commande, menu ou staff de SuperiorSkyblock2) garde tout : dans les favoris de chaque joueur, l'ancien chef devient le nouveau à la même place (un joueur qui avait les deux en garde un, le nouveau chef ne garde pas sa propre île), et les visites et les mises en avant payées passent au nouveau chef avec leur échéance.

### Catégories de warps

Un membre de l'île range un warp depuis son menu de gestion, ou avec `/is editwarp <warp> categorie <nom>`. Un warp que personne n'a rangé va dans la première catégorie dont un mot (`words`) est dans son nom, sinon dans sa description. Le choix est gardé dans `warp_categories.yml` et suit le warp comme ses visites (renommage, suppression, île cédée).

SuperiorSkyblock2 a ses propres catégories de warps (`warp-categories` dans sa configuration), mais elles ne permettent pas ce filtre : chaque île y écrit les noms qu'elle veut, un warp n'en change qu'en étant supprimé puis recréé, et un nouveau warp tombe dans la première trouvée. Elles restent éteintes.

### Nouveaux warps des îles en favori

Quand une île ouvre un nouveau warp (créé, ou rendu public avant d'avoir reçu une visite), les joueurs connectés qui l'ont en favori reçoivent un message cliquable, une fois par île et par jour, `new-warp.delay-seconds` secondes après : le chef a le temps de nommer, décrire ou fermer son warp. Un absent l'apprend à sa connexion par le placeholder `%shssbwarpsgui_absence%`, à mettre dans un bloc « Pendant votre absence » (vide s'il n'y a rien à dire).

### Warps privés, téléportation et visites

Un warp privé n'apparaît pas dans la liste et n'est visible et utilisable que par les membres de l'île, comme dans SuperiorSkyblock2 (et par le staff : `shssbwarpsgui.admin.editothers` pour le voir, `superior.admin.bypass` pour s'y téléporter). Les warps d'une île s'ouvrent toujours au nom de son chef, même par un membre (`/is warp`).

Un clic sur un warp passe par la téléportation de SuperiorSkyblock2 : son délai (`warps-warmup`), annulé si le joueur bouge, ses messages et son contrôle de l'emplacement. Le chunk du warp est d'abord chargé hors du fil principal, puis la téléportation part : ce contrôle ne charge jamais un chunk en faisant attendre le serveur. Pendant le délai, le plugin garde ce chunk chargé jusqu'à la fin ; un joueur déconnecté, une île supprimée ou un warp retiré entre-temps n'est pas téléporté. La visite est comptée quand le joueur arrive au warp (pas s'il annule), au plus une fois par joueur et par warp pendant `visit-counter.cooldown-seconds` (un jour) ; les membres de l'île ne comptent pas. Ce délai suit un warp renommé ou une île cédée, et repart de zéro au redémarrage du serveur : les compteurs, eux, sont gardés.

La mise en avant payante est refusée pour un warp privé ou supprimé entre-temps. Une icône de warp (`/is editwarp <warp> confirmicon`) garde l'aspect de l'objet en main mais pas son contenu (boîte de shulker, sac, livre) : rien de lourd ne part dans le menu des visiteurs. Dans le menu de gestion, le bouton « Modifier l'icône » fait la même chose au clic, sans commande à taper.

Modifier un warp (menu de gestion, fenêtre, chat ou commande) demande sur l'île le droit de `/is setwarp`, le supprimer celui de `/is delwarp` : le chef les donne à un rang dans `/is permissions`. Ils sont relus au moment d'agir. Le staff qui a `shssbwarpsgui.admin.editothers` n'en a pas besoin. Un nom ou une description saisis dans une fenêtre ou dans le chat repassent par `/is editwarp` : le filtre de texte du serveur (SHGuard, qui doit connaître la commande `is editwarp`) les lit comme le nom d'un `/is setwarp`.

### Têtes de joueurs

Les têtes des menus (une par joueur dans la liste des warps, celle des informations sur l'île) portent le skin du joueur tel que [SHSkins](https://github.com/CryLegende/SHSkins) le connaît : le serveur est en mode hors ligne, et le skin d'un joueur n'est pas celui du compte Mojang du même nom. SHSkins garde les skins en mémoire sur chaque serveur : la tête est complète dès l'ouverture du menu, sans requête réseau ni fichier de cache. Sans SHSkins, ou pour un joueur qu'il ne connaît pas, la tête garde le skin par défaut.

### Saisies par dialogue natif (clients 1.21.6 et plus)

Les saisies s'ouvrent dans une fenêtre Minecraft avec les boutons **Valider** et **Annuler** (Échap annule) :

- **Renommer** : champ de texte prérempli avec le nom actuel (longueur visible maximale des noms d'île de SuperiorSkyblock2, nom déjà pris sur l'île).
- **Description** : champ multiligne, une ligne de description par ligne du champ (le séparateur `//` du chat marche aussi), prérempli avec la description actuelle. Chaque ligne est grise sauf si elle commence par un code couleur, `manage-warp-gui.max-lore-lines` lignes au maximum ; un champ vide efface la description.
- **Recherche** (bouton « Chercher un joueur » de la liste) : champ de texte ; sans résultat, la fenêtre revient avec le texte et la raison.
- **Suppression** : fenêtre de confirmation Oui / Non à la place du menu de confirmation ; Non ou Échap revient au menu de gestion.

Les erreurs s'affichent en rouge dans la fenêtre, qui se rouvre avec le texte déjà saisi. Le warp est revérifié au moment d'agir : île et warp toujours là, joueur membre de l'île avec le droit de gérer les warps (`/is permissions`, Membre+ par défaut), ou `shssbwarpsgui.admin.editothers`.

Les clients plus anciens, ou `dialogues.actif: false`, saisissent dans le chat (`annuler`, `fin`, `clear`, `//`) et gardent le menu de confirmation. Avec ViaVersion, le plugin lit la version du client (`dialogues.min-protocol`, 771 = 1.21.6) ; sans ViaVersion tous les clients reçoivent le dialogue. Le choix de l'icône (objet en main) et la mise en avant payante ne passent pas par ces fenêtres.

Chaque fenêtre porte un jeton secret à usage unique, valable `dialogues.expiration` secondes : un clic ancien, rejoué, forgé ou venant d'un autre joueur est ignoré.

- **Rendu des fenêtres** : le titre est la première ligne du texte (la barre de titre ne garde que l'icône d'avertissement du client) et le joueur est aveuglé (effet Cécité) tant que la fenêtre est affichée, le texte se lit sur fond noir. L'effet est retiré dès que le joueur clique un bouton du dialogue, sinon dès qu'il tourne la caméra, se déplace ou ouvre un inventaire ; un joueur déjà aveugle pour une autre raison n'est pas touché. Option `aveugler-pendant-dialogues` (`true` par défaut).

## Dépendances

- Obligatoires : `SuperiorSkyblock2`, `Vault`
- Optionnelles : `PlaceholderAPI`, `ViaVersion`, `SHSkins` (skin des têtes de joueurs)

## Commandes

Commandes joueur : ce sont des sous-commandes de `/is` de SuperiorSkyblock2, interceptées par le plugin.

| Commande | Alias | Description | Permission |
|---|---|---|---|
| `/is warps [joueur]` | — | Liste des warps de tous les joueurs, ou ceux de l'île d'un joueur. | `shssbwarpsgui.use`, `shssbwarpsgui.warps.list.other` |
| `/is warp [nom]` | — | Warps de votre île, ou téléportation à l'un d'eux. | `shssbwarpsgui.warp.self`, `shssbwarpsgui.warp.teleport` |
| `/is editwarp <warp> confirmicon` | — | L'objet en main devient l'icône du warp. | `shssbwarpsgui.warp.edit` |
| `/is editwarp <warp> rename <nom>` | — | Renomme le warp. | `shssbwarpsgui.warp.edit` |
| `/is editwarp <warp> description <texte>` | — | Décrit le warp, `//` passe à la ligne. | `shssbwarpsgui.warp.edit` |
| `/is editwarp <warp> categorie <nom>` | — | Range le warp dans une catégorie. | `shssbwarpsgui.warp.edit` |

Administration :

| Commande | Alias | Description | Permission |
|---|---|---|---|
| `/shssbwarpsgui reload` | `/swgadmin`, `/shssbwarps` | Recharge `config.yml` et `messages.yml` ; si un fichier est illisible, l'ancienne configuration reste active. Ne touche ni aux favoris, ni aux visites, ni aux warps mis en avant. | `shssbwarpsgui.admin.reload` |
| `/shssbwarpsgui featured` | `/swgadmin`, `/shssbwarps` | Liste les warps mis en avant avec leur propriétaire et leur échéance. | `shssbwarpsgui.admin.featured` |

Les sous-commandes d'administration marchent aussi depuis la console. Le bouton retour des warps d'un joueur ouverts par `/is warp`, `/is warps <joueur>` ou un classement mène à la liste des warps de tous les joueurs.

## Permissions

| Permission | Description | Par défaut |
|---|---|---|
| `shssbwarpsgui.use` | Ouvrir la liste des warps de tous les joueurs avec `/is warps`. | `true` |
| `shssbwarpsgui.warps.list.other` | Voir les warps de l'île d'un autre joueur avec `/is warps <pseudo>`. | `true` |
| `shssbwarpsgui.warp.self` | Voir les warps de son île avec `/is warp`. | `true` |
| `shssbwarpsgui.warp.teleport` | Se téléporter à un warp de son île avec `/is warp <nom>`. | `true` |
| `shssbwarpsgui.warp.edit` | Changer l'icône, le nom, la description ou la catégorie d'un warp de son île avec `/is editwarp`. | `true` |
| `shssbwarpsgui.admin` | Toutes les sous-commandes de `/shssbwarpsgui` (parent de `admin.reload`, `admin.featured`). | `op` |
| `shssbwarpsgui.admin.reload` | `/shssbwarpsgui reload`. | `op` |
| `shssbwarpsgui.admin.featured` | `/shssbwarpsgui featured`. | `op` |
| `shssbwarpsgui.admin.editothers` | Voir et gérer les warps d'une autre île, warps privés compris (menu de gestion). | `op` |
| `shssbwarpsgui.admin.featureothers` | Mettre en avant ou retirer la mise en avant du warp d'un autre joueur. | `op` |

## Placeholders

| Placeholder | Valeur |
|---|---|
| `%shssbwarpsgui_absence%` | Îles en favori qui ont ouvert un nouveau warp depuis la dernière venue du joueur, en une ligne. Vide s'il n'y en a pas. |

## Configuration

Fichiers par défaut, avec des valeurs d'exemple. Cliquez sur un fichier pour l'ouvrir :

<pre>
plugins/SHSSBWarpsGUI/
├── <a href="src/main/resources/config.yml">config.yml</a>     résumé des commandes et des permissions, menus, recherche, hasard, catégories, mise en avant, favoris, compteur de visites, dialogues (réglages)
└── <a href="src/main/resources/messages.yml">messages.yml</a>   tous les textes : messages, gestion d'un warp, favoris, mise en avant, confirmations, textes des dialogues
</pre>

Données écrites par le plugin : `favorites.yml`, `warp_visits.yml`, `featured_warps.yml`, `warp_categories.yml` (catégories choisies) et `new_warps.yml` (heure du dernier nouveau warp annoncé de chaque île). Un de ces fichiers devenu illisible est gardé à côté sous le nom `xxx.illisible`, et la console dit comment le remettre.

Une option ou un texte qu'une version du plugin apporte est ajouté seul au `config.yml` ou au `messages.yml` du serveur, avec son commentaire, à côté des options voisines ; les valeurs, les commentaires et la mise en page du fichier du serveur ne changent pas (les objets d'exemple des menus et les catégories ne sont jamais recopiés dans une section qui existe déjà). Une clé qui manque encore est lue dans le fichier embarqué dans le jar.

## Compilation

Java 25 et Maven :

```bash
mvn clean package
```

Le pom parent et les classes communes viennent de [SHSocle](https://github.com/CryLegende/SHSocle) : `mvn install` dans son dossier avant la première compilation.

Le jar est généré dans `target/` ; `mvn clean package` lance aussi les tests unitaires (`src/test`).

Le plugin compile contre l'API de SHSkins : le jar de SHSkins doit d'abord être installé dans le dépôt Maven local (`mvn install` dans `SHSkins-Velocity`).

---

<div align="center">

<sub>Développé par <b>Cry_Legende</b> pour le serveur <b>SkyHand</b> · Tous droits réservés</sub>

</div>
