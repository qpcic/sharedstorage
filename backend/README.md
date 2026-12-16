# SharedStorage sync server

A Cloudflare Worker with a D1 database that passes storages between co-op members.

Run it on this computer:

    npm install
    npm run dev

It then listens on `http://127.0.0.1:8787`; enter that address under "Co-op sync server" in `/sharedstorage config`.

With the server running:

- `npm test` tests the server with made-up players.
- `SHAREDSTORAGE_SYNC_SERVER=http://127.0.0.1:8787 ./gradlew :26.3:runClientGameTest` in the main folder tests the mod against it.

Anyone with a co-op's code can read and change its data, and names are not checked against Minecraft accounts.
The database only stores a hash of the code. `MAX_COOPS` and `MAX_MEMBERS` in `wrangler.jsonc` limit who can use the server.

## Running your own

1. Run `npx wrangler login`, then `npx wrangler d1 create chests41`.
2. Put the `database_id` it prints in `wrangler.jsonc`.
3. Run `npx wrangler d1 migrations apply chests41 --remote`, then `npx wrangler deploy`.

The last command prints the address to enter in the mod's settings.

## The author's server

It runs at `https://chests41-sync.kupcic-jan.workers.dev` (`DEFAULT_SERVER` in `CoopClient.kt`).
To update it, run `npx wrangler d1 migrations apply chests41 --remote` and then `npx wrangler deploy`.
