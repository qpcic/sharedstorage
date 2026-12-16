const MAX_BODY_BYTES = 1_200_000;
const MAX_CONTAINERS = 500;
const PAGE_SIZE = 40;
const UNUSED_COOP_MILLIS = 60 * 60 * 1000;

const UUID = /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/;
const NAME = /^\w{1,16}$/;
const KEY = /^[a-z0-9_:;,.-]{1,100}$/;
const BASE64 = /^[A-Za-z0-9+/]*={0,2}$/;
const SHARED_PREFIX = "chest:";

class HttpError extends Error {
    constructor(status, message) {
        super(message);
        this.status = status;
    }
}

export default {
    async fetch(request, env) {
        try {
            const route = `${request.method} ${new URL(request.url).pathname}`;
            switch (route) {
                case "POST /v1/coops":
                    return await createCoop(env);
                case "POST /v1/sync":
                    return await sync(request, env);
                case "POST /v1/leave":
                    return await leave(request, env);
                default:
                    throw new HttpError(404, "Not found");
            }
        } catch (error) {
            if (error instanceof HttpError) return json({ error: error.message }, error.status);
            console.error(error);
            return json({ error: "Internal error" }, 500);
        }
    },
};

async function createCoop(env) {
    const code = randomCode();
    const now = Date.now();
    // Codes that nobody used would count towards the limit forever.
    await env.DB.prepare(
        "DELETE FROM coops WHERE created < ?1 AND NOT EXISTS (SELECT 1 FROM members WHERE coop = coops.id)",
    ).bind(now - UNUSED_COOP_MILLIS).run();
    const result = await env.DB.prepare(
        "INSERT INTO coops (id, created) SELECT ?1, ?2 WHERE (SELECT count(*) FROM coops) < ?3",
    ).bind(await hash(code), now, Number(env.MAX_COOPS)).run();
    if (result.meta.changes === 0) throw new HttpError(403, "This server already has its maximum number of co-ops");
    return json({ code });
}

async function sync(request, env) {
    const { coop, member, body } = await authenticate(request, env);
    const now = Date.now();
    const since = integer(body.since, "since");
    const containers = checkContainers(body.containers ?? [], now);

    const joined = await env.DB.prepare(
        `INSERT INTO members (coop, uuid, name, last_seen)
         SELECT ?1, ?2, ?3, ?4
         WHERE EXISTS (SELECT 1 FROM members WHERE coop = ?1 AND uuid = ?2)
            OR (SELECT count(*) FROM members WHERE coop = ?1) < ?5
         ON CONFLICT DO UPDATE SET name = excluded.name, last_seen = excluded.last_seen`,
    ).bind(coop, member.uuid, member.name, now, Number(env.MAX_MEMBERS)).run();
    if (joined.meta.changes === 0) throw new HttpError(403, "This co-op is full");

    const statements = [];
    if (containers.length > 0) {
        // One statement for all containers, because D1 limits the number of queries per request.
        // Every container gets its own rev, so clients can page through changes.
        // Island chests need a strictly newer time. Personal storages have one writer, so equal times may overwrite.
        statements.push(
            env.DB.prepare(
                `INSERT INTO containers (coop, owner, key, time, player, data, rev)
                 SELECT ?1, j.value ->> 'owner', j.value ->> 'key', j.value ->> 'time', ?2, j.value ->> 'data',
                        (SELECT rev FROM coops WHERE id = ?1) + j.key + 1
                 FROM json_each(?3) AS j
                 WHERE true
                 ON CONFLICT DO UPDATE SET
                     time = excluded.time, player = excluded.player, data = excluded.data, rev = excluded.rev
                 WHERE excluded.time > containers.time
                    OR (excluded.owner <> '' AND excluded.time = containers.time)`,
            ).bind(
                coop,
                member.name,
                JSON.stringify(containers.map((it) => ({ ...it, owner: it.key.startsWith(SHARED_PREFIX) ? "" : member.uuid }))),
            ),
            env.DB.prepare("UPDATE coops SET rev = rev + ?2 WHERE id = ?1").bind(coop, containers.length),
        );
    }
    statements.push(
        env.DB.prepare("SELECT uuid, name, last_seen AS lastSeen FROM members WHERE coop = ?1 ORDER BY uuid").bind(coop),
        env.DB.prepare("SELECT rev FROM coops WHERE id = ?1").bind(coop),
        env.DB.prepare(
            `SELECT owner, key, time, player, data, rev FROM containers
             WHERE coop = ?1 AND rev > ?2 AND owner <> ?3 ORDER BY rev LIMIT ?4`,
        ).bind(coop, since, member.uuid, PAGE_SIZE),
    );

    const results = await env.DB.batch(statements);
    const [members, coopRow, changes] = results.slice(-3).map((it) => it.results);
    const more = changes.length === PAGE_SIZE;
    return json({
        members,
        rev: more ? changes.at(-1).rev : coopRow[0].rev,
        more,
        containers: changes.map(({ rev, ...container }) => container),
    });
}

async function leave(request, env) {
    const { coop, member } = await authenticate(request, env);
    await env.DB.batch([
        env.DB.prepare("DELETE FROM containers WHERE coop = ?1 AND owner = ?2").bind(coop, member.uuid),
        env.DB.prepare("DELETE FROM members WHERE coop = ?1 AND uuid = ?2").bind(coop, member.uuid),
        // The last one out removes the co-op with its island chests.
        env.DB.prepare("DELETE FROM containers WHERE coop = ?1 AND NOT EXISTS (SELECT 1 FROM members WHERE coop = ?1)").bind(coop),
        env.DB.prepare("DELETE FROM coops WHERE id = ?1 AND NOT EXISTS (SELECT 1 FROM members WHERE coop = ?1)").bind(coop),
    ]);
    return json({});
}

async function authenticate(request, env) {
    const code = request.headers.get("Authorization")?.match(/^Bearer ([\w-]{20,100})$/)?.[1];
    if (!code) throw new HttpError(401, "Missing co-op code");
    const coop = await hash(code);
    const row = await env.DB.prepare("SELECT 1 FROM coops WHERE id = ?1").bind(coop).first();
    if (!row) throw new HttpError(401, "Unknown co-op code");

    if (Number(request.headers.get("Content-Length") ?? 0) > MAX_BODY_BYTES) throw new HttpError(413, "Too much data");
    const text = await request.text();
    if (text.length > MAX_BODY_BYTES) throw new HttpError(413, "Too much data");
    let body;
    try {
        body = JSON.parse(text);
    } catch {
        throw new HttpError(400, "Invalid JSON");
    }
    const member = body?.member;
    if (!UUID.test(member?.uuid) || !NAME.test(member?.name)) throw new HttpError(400, "Invalid member");
    return { coop, member, body };
}

function checkContainers(containers, now) {
    if (!Array.isArray(containers) || containers.length > MAX_CONTAINERS) throw new HttpError(400, "Invalid containers");
    return containers.map((it) => {
        if (!KEY.test(it?.key)) throw new HttpError(400, "Invalid container key");
        const data = it.data ?? null;
        if (data !== null && (typeof data !== "string" || !BASE64.test(data))) throw new HttpError(400, "Invalid container data");
        // A clock that runs ahead must not block everyone else's later updates.
        return { key: it.key, time: Math.min(integer(it.time, "time"), now), data };
    });
}

function integer(value, name) {
    if (!Number.isSafeInteger(value) || value < 0) throw new HttpError(400, `Invalid ${name}`);
    return value;
}

function randomCode() {
    const bytes = crypto.getRandomValues(new Uint8Array(24));
    return btoa(String.fromCharCode(...bytes)).replaceAll("+", "-").replaceAll("/", "_");
}

async function hash(code) {
    const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(code));
    return [...new Uint8Array(digest)].map((it) => it.toString(16).padStart(2, "0")).join("");
}

function json(value, status = 200) {
    return Response.json(value, { status, headers: { "Cache-Control": "no-store" } });
}
