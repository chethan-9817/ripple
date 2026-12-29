import { randomBytes } from 'node:crypto'
import { DatabaseSync } from 'node:sqlite'

/** Remembers who is enrolled. Names, emails and messages are never stored. */
export class Store {
  constructor(path) {
    this.db = new DatabaseSync(path)
    this.db.exec(`
      CREATE TABLE IF NOT EXISTS user (
        googleId TEXT NOT NULL PRIMARY KEY,
        userId TEXT NOT NULL UNIQUE
      );
      CREATE TABLE IF NOT EXISTS identity (
        peerId TEXT NOT NULL PRIMARY KEY,
        userId TEXT NOT NULL,
        ed25519 BLOB NOT NULL,
        x25519 BLOB NOT NULL,
        issuedAt INTEGER NOT NULL
      );
    `)
  }

  /** A random ID, so that peers never see the Google account ID. */
  userIdFor(googleId) {
    this.db.prepare('INSERT OR IGNORE INTO user(googleId, userId) VALUES (?, ?)')
      .run(googleId, randomBytes(16).toString('hex'))
    return this.db.prepare('SELECT userId FROM user WHERE googleId = ?').get(googleId).userId
  }

  findIdentity(peerId) {
    return this.db.prepare('SELECT * FROM identity WHERE peerId = ?').get(peerId)
  }

  saveIdentity({ peerId, userId, ed25519, x25519, issuedAt }) {
    this.db.prepare('INSERT OR REPLACE INTO identity(peerId, userId, ed25519, x25519, issuedAt) VALUES (?, ?, ?, ?, ?)')
      .run(peerId, userId, ed25519, x25519, issuedAt)
  }

  close() {
    this.db.close()
  }
}
