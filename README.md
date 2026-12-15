# QuoicouOrigins

## Setup

For setup instructions, please see the [Fabric Documentation page](https://docs.fabricmc.net/develop/getting-started/creating-a-project#setting-up) related to the IDE that you are using.

---

## License

This template is available under the CC0 license. Feel free to learn from it and incorporate it in your own projects.

---

## Documentation 

### Anuroclept

#### Pouvoir de pickpocket

La compétence pickpocket est représentée comme une `apoli:bientity_action`, le fichier JSON associé au pouvoir est [`pickpocket.json`](src/main/resources/data/quoicouorigins/powers/pickpocket.json)

##### Structure JSON

|**Champ** |**Type**|**Défaut**|**Description**|
|:-:|:-:|:-:|-|
|`hotbar_search_time`|`int`|`80`|Représente en ticks le temps mis pour rechercher une case de la barre d'outils d'un autre joueur |
|`inventory_search_time`|`int`|`80`|Représente en ticks le temps mis pour rechercher une case de l'inventaire d'un autre joueur |
|`steal_sound`|[Son minecraft](https://minecraft.wiki/w/Sounds.json#Sound_events)|`"minecraft:entity_item_pickup"`|Son joué lorsque le voleur récupère un objet de l'inventaire de sa victime                                                                                             |
|`steal_sound_volume`|`float`|`1.0f`|Volume de `steal_sound` |                                                                                                                                                                       |
|`steal_sound_pitch`|`float`|`0.8f`|Ton de `steal_sound`|

###### Exemple

```json
{
  "bientity_action": {
    "type": "quoicouorigins:open_pickpocket",
    "hotbar_search_time": 140,
    "inventory_search_time": 40,
    "steal_sound": "minecraft:item.armor.equip_leather",
    "steal_sound_volume": 0.9,
    "steal_sound_pitch": 0.8
  }
}
```

Cet exemple joue le son d'amure en cuir un peu moins fort que la normale (1.0), avec un ton plus petit que la normale (1.0).

#### Pouvoir grappin

Le grappin est représenté comme une `apoli:entity_action`, pour pouvoir avoir un cooldown, il a besoin d'un pouvoir JSON (`quoicouorigins:grapple_cooldown`). Il est donc nécéssaire que le joueur qui possède le pouvoir de la langue grappin possède également le pouvoir `grapple_cooldown`.

Il y a deux moyens d'ajouter des conditions sur l'attache du grappin :
- Les conditions de détachement sont évaluées à chaque tick du serveur, elles sont donc utiles afin de détacher le grappin s'il y a des changements possibles pour la cible.
- Les conditions d'attache sont uniquement évaluées lors du contact entre le grappin et une cible

##### Structure JSON

|**Champ** |**Type**|**Défaut**|**Description**|
|:-:|:-:|:-:|-|
|`max_length`|`float`|`32.0`|Distance maximale du grappin en blocks|
|`pull_speed`|`float`|`0.4`|Vitesse à laquelle le grappin tracte vers la cible en blocs par seconde|
|`max_pull_speed`|`float`|`1.5F`|Vitesse maximale à laquelle le joueur peut être attiré vers la cible en blocs par seconde|
|`stop_tolerance`|`float`|`1.5F`|Distance à partir de laquelle le joueur est considéré comme collé à la cible |
|`on_detach_action`|`apoli:entity_action`|*Optionel*|Action à effectuer lors du détachement du grappin|
|`detach_condition`|`apoli:entity_condition`|*Optionel*|Condition de détache (évaluée sur le joueur)|
|`block_detach_condition`|`apoli:entity_condition`|*Optionel*|Condition de détache d'un bloc (évaluée sur le bloc ciblé)|
|`entity_detach_condition`|`apoli:block_condition`|*Optionel*|Condition de détache d'une entité  (évaluée sur l'entitée ciblée)|
|`bientity_detach_condition`|`apoli:bientity_condition`|*Optionel*|Condition de détache d'une entité (évaluée sur l'acteur et sur la cible)|
|`attach_condition`|`apoli:entity_condition`|*Optionel*|Condition d'attache à une cible (évaluée sur le joueur au moment de l'attache)|
|`block_attach_condition`|`apoli:entity_condition`|*Optionel*|Condition d'attache à un bloc (évaluée sur le bloc ciblé au moment de l'attache)|
|`entity_attach_condition`|`apoli:block_condition`|*Optionel*|Condition d'attache à une entité  (évaluée sur l'entitée ciblée au moment de l'attache)|
|`bientity_attach_condition`|`apoli:bientity_condition`|*Optionel*|Condition d'attache à une entité (évaluée sur l'acteur et sur la cible au moment de l'attache)|
|`tongue_shoot_sound`|[Son minecraft](https://minecraft.wiki/w/Sounds.json#Sound_events)|`"minecraft:entity_frog_tongue"`|Son joué au moment du tir du grappin|
|`tongue_shoot_volume`|`float`|`1.0`|Volume de `tongue_shoot_sound`|
|`tongue_shoot_pitch`|`float`|`1.0`|Ton de `tongue_shoot_sound` |
|`tongue_size_scale`|`float`|`1.0`|Echelle visuelle de la langue |

##### Exemple

```json
"entity_action": {
  "type": "quoicouorigins:grapple",
  "max_length": 16.0,                             // Blocs
  "pull_speed": 0.4,                              // Blocs par seconde
  "tongue_size_scale": 0.5,                       // 2x plus petite que par défaut
  "on_detach_action": {                           // Lance un cooldown lors 
    "type": "apoli:trigger_cooldown",
    "power": "quoicouorigins:grapple_cooldown"
  },
  "block_attach_condition": {
    "type": "apoli:in_tag",
    "tag": "minecraft:ice",
    "inverted": true
  }
}
```