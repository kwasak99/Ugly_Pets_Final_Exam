'use strict';
const fs = require('node:fs');
const path = require('node:path');
const Database = require('better-sqlite3');

// Opens (and if needed creates) the SQLite database. All data lives under dataDir,
// so it survives a server restart (B2).
function openDb(dataDir) {
  fs.mkdirSync(path.join(dataDir, 'uploads'), { recursive: true });
  const db = new Database(path.join(dataDir, 'uglypets.db'));
  db.pragma('journal_mode = WAL');
  db.pragma('foreign_keys = ON');

  db.exec(`
    CREATE TABLE IF NOT EXISTS users (
      id            INTEGER PRIMARY KEY AUTOINCREMENT,
      username      TEXT NOT NULL UNIQUE COLLATE NOCASE,
      password_hash TEXT NOT NULL,
      created_at    TEXT NOT NULL
    );

    CREATE TABLE IF NOT EXISTS pets (
      id         INTEGER PRIMARY KEY AUTOINCREMENT,
      name       TEXT NOT NULL,
      image_path TEXT NOT NULL,            -- path on disk relative to dataDir, e.g. uploads/ab12.jpg
      owner_id   INTEGER NOT NULL REFERENCES users(id),
      created_at TEXT NOT NULL
    );

    CREATE TABLE IF NOT EXISTS votes (
      id         INTEGER PRIMARY KEY AUTOINCREMENT,
      user_id    INTEGER NOT NULL REFERENCES users(id),
      pet_id     INTEGER NOT NULL REFERENCES pets(id),
      created_at TEXT NOT NULL,
      UNIQUE (user_id, pet_id)             -- B3: one vote per user per pet, enforced by the database
    );

    CREATE INDEX IF NOT EXISTS idx_votes_pet     ON votes(pet_id);
    CREATE INDEX IF NOT EXISTS idx_pets_created  ON pets(created_at);
  `);
  return db;
}

// Every query below is a fixed string with ? placeholders (B8).
const PET_SELECT = `
  SELECT p.id, p.name, p.image_path, p.created_at,
         u.id AS owner_id, u.username AS owner_username,
         (SELECT COUNT(*) FROM votes v WHERE v.pet_id = p.id) AS vote_count
  FROM pets p
  JOIN users u ON u.id = p.owner_id`;

function createRepo(db) {
  const q = {
    userByName: db.prepare('SELECT id, username, password_hash FROM users WHERE username = ?'),
    userById: db.prepare('SELECT id, username FROM users WHERE id = ?'),
    insertUser: db.prepare('INSERT INTO users (username, password_hash, created_at) VALUES (?, ?, ?)'),
    insertPet: db.prepare('INSERT INTO pets (name, image_path, owner_id, created_at) VALUES (?, ?, ?, ?)'),
    petById: db.prepare(`${PET_SELECT} WHERE p.id = ?`),
    feed: db.prepare(`${PET_SELECT} ORDER BY p.created_at DESC, p.id DESC`),
    leaderboard: db.prepare(
      `${PET_SELECT} ORDER BY vote_count DESC, p.created_at ASC, p.id ASC LIMIT 10`
    ),
    insertVote: db.prepare(
      'INSERT OR IGNORE INTO votes (user_id, pet_id, created_at) VALUES (?, ?, ?)'
    ),
  };

  const now = () => new Date().toISOString();

  return {
    findUserByName: (username) => q.userByName.get(username),
    findUserById: (id) => q.userById.get(id),
    createUser(username, passwordHash) {
      const info = q.insertUser.run(username, passwordHash, now());
      return { id: Number(info.lastInsertRowid), username };
    },
    createPet(name, imagePath, ownerId) {
      const info = q.insertPet.run(name, imagePath, ownerId, now());
      return q.petById.get(Number(info.lastInsertRowid));
    },
    getPet: (id) => q.petById.get(id),
    listPets: () => q.feed.all(),
    topPets: () => q.leaderboard.all(),
    // Repeating the call changes nothing: the UNIQUE constraint makes it a no-op.
    castVote: (userId, petId) => q.insertVote.run(userId, petId, now()),
  };
}

// Converts a database row to the pet shape from the API contract.
function toPet(row) {
  return {
    id: row.id,
    name: row.name,
    imageUrl: '/' + row.image_path,
    owner: { id: row.owner_id, username: row.owner_username },
    voteCount: row.vote_count,
    createdAt: row.created_at.replace(/\.\d{3}Z$/, 'Z'),
  };
}

module.exports = { openDb, createRepo, toPet };
