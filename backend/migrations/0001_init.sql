CREATE TABLE coops (
    id TEXT PRIMARY KEY,          -- SHA-256 of the secret code; the code itself is never stored
    rev INTEGER NOT NULL DEFAULT 0,
    created INTEGER NOT NULL
);

CREATE TABLE members (
    coop TEXT NOT NULL,
    uuid TEXT NOT NULL,
    name TEXT NOT NULL,
    last_seen INTEGER NOT NULL,
    PRIMARY KEY (coop, uuid)
) WITHOUT ROWID;

-- owner is a member's uuid, or '' for island chests, which everyone shares.
-- data is NULL when the storage no longer exists.
CREATE TABLE containers (
    coop TEXT NOT NULL,
    owner TEXT NOT NULL,
    key TEXT NOT NULL,
    time INTEGER NOT NULL,
    player TEXT NOT NULL,
    data TEXT,
    rev INTEGER NOT NULL,
    PRIMARY KEY (coop, owner, key)
);

CREATE INDEX containers_by_rev ON containers (coop, rev);
