// Runs against a local server: start it with `npm run dev`, then run `npm test`.
import assert from "node:assert/strict";
import { test } from "node:test";

const URL = process.env.SYNC_URL ?? "http://127.0.0.1:8787";
const members = ["jan", "friend_one", "friend_two", "stranger"].map((name, i) => ({
    uuid: `00000000-0000-4000-8000-00000000000${i}`,
    name,
}));
const [jan, one, two, stranger] = members;

async function post(path, code, body) {
    const response = await fetch(URL + path, {
        method: "POST",
        headers: code ? { Authorization: `Bearer ${code}` } : {},
        body: body && JSON.stringify(body),
    });
    return { status: response.status, body: await response.json() };
}

async function sync(code, member, containers = [], since = 0) {
    const { status, body } = await post("/v1/sync", code, { member, since, containers });
    assert.equal(status, 200, body.error);
    return body;
}

async function withCoop(run) {
    const { body } = await post("/v1/coops");
    assert.match(body.code, /^[\w-]{32}$/);
    try {
        await run(body.code);
    } finally {
        for (const member of members) await post("/v1/leave", body.code, { member });
    }
    assert.equal((await post("/v1/sync", body.code, { member: jan, since: 0 })).status, 401, "empty co-op is deleted");
}

test("personal storages reach the others but not their owner", () => withCoop(async (code) => {
    const mine = await sync(code, jan, [{ key: "backpack:1", time: 1000, data: "QUJD" }]);
    assert.deepEqual(mine.containers, []);
    const seen = await sync(code, one);
    assert.deepEqual(seen.containers, [{ owner: jan.uuid, key: "backpack:1", time: 1000, player: "jan", data: "QUJD" }]);
    assert.deepEqual(seen.members.map((it) => it.name), ["jan", "friend_one"]);
    assert.deepEqual((await sync(code, one, [], seen.rev)).containers, [], "nothing new after the last rev");
}));

test("the newest island chest wins", () => withCoop(async (code) => {
    await sync(code, jan, [{ key: "chest:1,2,-3", time: 2000, data: "bmV3" }]);
    await sync(code, one, [{ key: "chest:1,2,-3", time: 1000, data: "b2xk" }]);
    await sync(code, one, [{ key: "chest:1,2,-3", time: 2000, data: "c2FtZQ==" }]);
    let [chest] = (await sync(code, two)).containers;
    assert.deepEqual([chest.owner, chest.player, chest.data], ["", "jan", "bmV3"]);
    await sync(code, one, [{ key: "chest:1,2,-3", time: 3000, data: null }]);
    [chest] = (await sync(code, two)).containers;
    assert.deepEqual([chest.player, chest.data], ["friend_one", null], "removed chests are passed on");
}));

test("a clock that runs ahead does not block later updates", () => withCoop(async (code) => {
    await sync(code, jan, [{ key: "chest:0,0,0", time: Date.now() + 1e9, data: "QQ==" }]);
    await new Promise((resolve) => setTimeout(resolve, 20));
    await sync(code, one, [{ key: "chest:0,0,0", time: Date.now(), data: "Qg==" }]);
    assert.equal((await sync(code, two)).containers[0].data, "Qg==");
}));

test("many changes arrive in pages without gaps", () => withCoop(async (code) => {
    const keys = Array.from({ length: 130 }, (_, i) => `chest:${i},0,0`);
    await sync(code, jan, keys.map((key) => ({ key, time: 1, data: "QQ==" })));
    const received = [];
    let page = { rev: 0, more: true };
    while (page.more) {
        page = await sync(code, one, [], page.rev);
        received.push(...page.containers.map((it) => it.key));
    }
    assert.deepEqual(received, keys);
}));

test("only three members with the right code get in", () => withCoop(async (code) => {
    for (const member of [jan, one, two]) await sync(code, member);
    assert.equal((await post("/v1/sync", code, { member: stranger, since: 0 })).status, 403);
    assert.equal((await post("/v1/sync", "x".repeat(32), { member: jan, since: 0 })).status, 401);
    assert.equal((await post("/v1/sync", null, { member: jan, since: 0 })).status, 401);
    await post("/v1/leave", code, { member: two });
    assert.deepEqual((await sync(code, jan)).members.map((it) => it.name), ["jan", "friend_one"]);
}));

test("bad input is rejected", () => withCoop(async (code) => {
    const bad = (containers) => post("/v1/sync", code, { member: jan, since: 0, containers }).then((it) => it.status);
    assert.equal(await bad([{ key: "a b", time: 1, data: "QQ==" }]), 400);
    assert.equal(await bad([{ key: "vault", time: -1, data: "QQ==" }]), 400);
    assert.equal(await bad([{ key: "vault", time: 1, data: "<script>" }]), 400);
    assert.equal(await bad([{ key: "vault", time: 1, data: "A".repeat(1_300_000) }]), 413);
}));
