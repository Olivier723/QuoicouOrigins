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

**Champs JSON :**
- `hotbar_search_time`: un entier qui représente le temps mis en ticks pour rechercher un case de la hotbar et la main secondaire (défaut : `80`)
- `inventory_search_time`: Similaire à `hotbar_search_time` mais pour les autres cases de l'inventaire (défaut : `40`)
- `steal_sound`: Le son qui est joué lorsque le voleur récupère un objet de l'inventaire de sa victime (défaut : `minecraft:entity.item.pickup`)
- `steal_sound_volume`: Le volume de `steal_sound`, en type flottant (défaut : `1.0f`)
- `steal_sound_pitch`: La hauteur de `steal_sound`, en type flottant (défaut : `0.8f`)

#### Pouvoir grappin

Le grappin est représenté comme une `apoli:entity_action`, pour pouvoir avoir un cooldown, il a besoin d'un pouvoir JSON (`quoicouorigins:grapple_cooldown`). Il est donc nécéssaire que le joueur qui possède le pouvoir de la langue grappin possède également le pouvoir `grapple_cooldown`.

Il y a deux moyens d'ajouter des conditions sur l'attache du grappin :
- Les conditions de détachement sont évaluées à chaque tick du serveur, elles sont donc utiles afin de détacher le grappin s'il y a des changements possibles pour la cible.
- Les conditions d'attache sont uniquement évaluées lors du contact entre le grappin et une cible

**Champs JSON :**
- `max_length`: La portée maximale du grappin en blocks, représentée par un nombre flottant (défaut : `32.0f`)
- `pull_speed`: La vitesse d'attraction du joueur vers le point de contact (défaut : `0.4f`)
- `on_detach_action`: Une action de type `apoli:entity_action` à effectuer lors du détachement du grappin, doit au moins contenir le bloc de JSON ci-dessous si on veut avoir un cooldown.
```json
"on_detach_action": {
  "type": "apoli:trigger_cooldown",
  "power": "quoicouorigins:grapple_cooldown"
},
```
- `tongue_shoot_sound`: Le son joué lorsque le joueur tire sa langue (défaut : `minecraft:entity.frog.tongue`)
- `tongue_shoot_volume`: Le volume de `tongue_shoot_sound`, en type flottant (défaut : `1.0f`)
- `tongue_shoot_pitch`: La hauteur de `tongue_shoot_sound`, en type flottant (défaut : `1.0f`)

| Paramètre JSON   | Type Apoli | Évaluée sur |
|:-------------------------|:--------------------|:-------------------------------------------------|
| detach_condition| `apoli:entity_action`| le propriétaire (le joueur)|
| block_detach_condition| `apoli:block_action` | le bloc d'accroche (si accroché à un bloc)|
| entity_detach_condition| `apoli:entity_action` | l'entité accrochée (si accroché à une entité)|
| bientity_detach_condition| `apoli:bientity_action` | propriétaire (acteur) et entité accrochée (cible)|