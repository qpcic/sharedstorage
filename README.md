# SharedStorage

Search every item across your whole Hypixel SkyBlock co-op, from ender chests and backpacks to sacks and shared island chests, all in one place.

![The search window, showing which member has an item and where](docs/search.png)

## Features

- **One search for everything:** inventory, ender chest, backpacks, sacks, island chests, wardrobe, accessory bag, museum, vault, forge and Rift storage.
- **Co-op sharing:** up to three members see each other's storages. Each member has a tab, and the tooltip says who has an item and where.
- **Shared island chests:** everyone sees the newest version of each chest, no matter who opened it last.
- **Last updated:** the tooltip shows when a storage was last seen, and by whom.
- **Find it in game:** click an item to open the storage it is in, or to highlight its island chest.
- **Sorting and value:** sort by amount, price or rarity, and see the total value of the results.

## Installing

You need Minecraft 26.3 with:

- [Fabric Loader](https://fabricmc.net/use/installer/) 0.20.1 or newer
- [Fabric API](https://modrinth.com/mod/fabric-api) 0.160.4 or newer
- [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) 1.14.4 or newer

Put these and the SharedStorage jar in your `mods` folder. If you still have the old 41chests jar, delete it. Your settings and storages are copied over.

## Using it

Press <kbd>O</kbd> on SkyBlock to open the search. You can change the key in the Minecraft controls.

The mod only knows storages you have opened since installing it, so open each of them once.

| Command | What it does |
| --- | --- |
| `/sharedstorage` | Opens the search |
| `/sharedstorage search <text>` | Opens the search with that text |
| `/sharedstorage config` | Opens the settings |
| `/sharedstorage reset` | Forgets all saved island chests |

## Sharing with your co-op

1. One member joins SkyBlock on the co-op profile and runs `/sharedstorage coop create`. This copies a secret code.
2. They send the code privately to the others.
3. The others join SkyBlock on the same profile and run `/sharedstorage coop join <code>`.

The mod syncs shortly after you join SkyBlock and then every 5 minutes. Members who are offline show what they last shared.

| Command | What it does |
| --- | --- |
| `/sharedstorage coop` | Shows the members and the last sync |
| `/sharedstorage coop sync` | Syncs right away |
| `/sharedstorage coop code` | Copies the code again |
| `/sharedstorage coop leave` | Stops sharing and deletes your own storages from the server |

**Keep the code secret.** Anyone who has it can see and change what your co-op shares.

### What is sent

Nothing is sent until you create or join a co-op. After that, the mod sends your Minecraft name and UUID and the contents of your storages to the sync server. The server stores only a hash of the co-op code.

### The sync server

The default server is small and meant for the author's own co-op, so it only accepts a few co-ops. To run your own on Cloudflare's free plan, see [backend/README.md](backend/README.md), then enter its address under "Co-op sync server" in `/sharedstorage config`. All members need the same address.

## Building

You need JDK 25.

```
./gradlew build
```

On Windows, use `.\gradlew build`. The jar is written to `versions/26.3/build/libs`; use the one without `-sources` in its name.

The project uses [Stonecutter](https://stonecutter.kikugie.dev/), so more Minecraft versions can be added in `settings.gradle.kts` with a matching version file in `gradle/`.

## Credits

SharedStorage is based on the item search in [SkyOcean](https://github.com/meowdding/SkyOcean) by meowdding and its contributors, whose code is available under the MIT License. It also uses their [SkyBlock API](https://github.com/SkyblockAPI/SkyblockAPI) and meowdding-lib.

SharedStorage is available under the [MIT License](LICENSE). It is not affiliated with meowdding, Hypixel or Mojang.
