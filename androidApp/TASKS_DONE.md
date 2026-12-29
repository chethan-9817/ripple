# Ripple Android: tasks done

A record of the work finished in `androidApp`, in simple words.

- What we **plan** to do is in `DATA_AND_LOGIC_TASKS.md`.
- Technical choices and setup steps are in `NOTES.md`.
- What is **done** is in this file.

Last updated: 27 December 2026

## Where we are now

| Part | State |
|---|---|
| Phase 1: Setup and contracts | Done, built and tested on a PC |
| Phase 2: Database | Done, built and tested on a PC |
| Phase 3: Send, receive and resend | Done, built and tested on a PC |
| Phase 4: Groups | Done, built and tested on a PC |
| Phase 5: Login, permissions and nearby | Done, built and tested on a PC |
| Phase 6: Notifications, AI and settings | Done, built and tested on a PC |
| Login server (extra) | Written. 12 tests pass, according to `NOTES.md` |
| Screens from Figma | Done, in dark and light mode, and connected to the real logic |
| Test on a real phone | **Not done yet** |

The app was built for the first time on 27 December 2026. The debug and release apps build, and all 87 tests pass. **It has not run on a real phone yet.**

Phases 1 to 6 were committed on 26 December 2026. The screens were added on 27 December. Everything is in `main`.

---

## Phase 1: Setup and contracts

**Goal:** prepare the project and agree on the shape of everything before writing the real logic.

- **Added the libraries** for the database, encryption, settings, background work and tests. (`d4f0305`)
- **Wrote the basic models**: user, contact, message, group and so on. (`108695c`, `9941667`)
- **Wrote the seven message statuses**: pending, sent, delivered, read, unconfirmed, expired and failed. There are rules for which status can follow which. (`4bead9a`)
- **Wrote the contracts for other teams' work**: mesh, identity, backend and sign-in. A contract lists what a service must do, so we can write our code before theirs is ready. (`8b64b53`, `9cb7c10`, `d56547e`)
- **Wrote the contracts for saved data and settings.** (`9aefc54`, `313d358`)
- **Wrote the state of each screen**: what it shows and which buttons it has. Person 2 can build the design on top of this. (`887a4b9` to `b378952`)
- **Made fake services for testing**: a fake mesh, identity, backend and sign-in. They let us try the app without real devices or servers. They are only in debug builds. (`9526f97`, `b0b7ef9`, `3a18b56`)
- **Made release builds say "unavailable"** for services that do not exist yet. (`50b42d3`, `782e63e`)
- **Turned off Android backup.** A restored database could not be opened, because its key stays on the old phone. (`b3ec244`)

## Phase 2: Database

**Goal:** save everything on the phone safely.

- **Created the tables** for profile, contacts, conversations, messages, deliveries and groups. (`b861a48` to `48faa34`)
- **Added a table of received messages**, so the same message is never saved twice. (`564882a`)
- **Encrypted the database.** Its key is protected by Android Keystore, the phone's secure key storage. (`194f82b`, `8ae0342`)
- **Wrote the code that reads and saves data** for profile, contacts, chats, messages and groups. (`340a4ec`, `54117ff`)
- **Saved the settings** in DataStore. (`7a5f18c`)
- **Added a migration**, which updates an old database to the new version without losing data. (`315adac`)
- **Opened the database in the background**, so the app does not freeze at the start. (`1f6b691`)
- **Wrote tests** for saving, reading and migration. (`534e437`, `d17bbd7`)

## Phase 3: Send, receive and resend

**Goal:** messages arrive once, in order, even when people move in and out of range.

- **Defined the message format**, with a version number so it can change later. (`b12b7ff`)
- **Added secure sessions.** Two phones do a handshake before they exchange encrypted messages. If a session is lost, the app makes a new one. (`c257d1b`)
- **Built the outbox**, which sends waiting messages and tries again when the mesh is busy. (`449abc7`)
- **Built the receiver**, which checks each message, skips copies and saves it. (`b741d4f`)
- **Added resending.** If a person comes back within 24 hours, unsent messages are sent again. After that, the user can retry by hand. (`0595270`)
- **Added the chat actions**, such as send, retry and delete. (`d64ec0c`)
- **Wrote tests** for sending, resending and receiving. (`51b48ef`, `fc25838`, `28959bb`)

## Phase 4: Groups

**Goal:** group chats that work without a central server.

- **Added group actions**: create, rename, add a member, remove a member and leave. (`b9e78e2`, `78d8a70`)
- **Added safety checks.** Only the admin can change the group, and only members can write in it. (`dcac244`)
- **Kept a group in the list** after its chat is cleared. (`947cd13`)
- **Wrote tests** for the group rules. (`d3726a9`)

## Phase 5: Login, permissions and nearby

**Goal:** sign the user in and find people around them.

- **Added Google sign-in.** (`bd7f9b1`)
- **Added enrollment and renewal.** After sign-in, the user gets a certificate that proves who they are. It is renewed before it expires. (`bbbe9b2`)
- **Added permission checks**, and started the mesh only when the needed permissions are given. (`465b579`, `31b3517`)
- **Added the list of nearby people**, with who is in range and when they were last seen. (`d054d8c`)
- **Added contact actions and QR checks**, so users can confirm that a person is really who they say. (`b244ae9`)
- **Wrote tests** for accounts and people. (`277d848`)

## Phase 6: Notifications, AI and settings

**Goal:** finish the features around the chat.

- **Added message notifications.** Tapping one opens the right chat. (`b147d63`, `e0449af`)
- **Added the AI chat logic.** The AI computer's address is not decided yet. (`434c9e1`)
- **Added "wipe all data"**, and made sure nearby people are not saved again after a wipe. (`aa82359`, `926a06f`)
- **Wrote tests** for the AI chat, notifications and wipe. (`9e2358c`, `4032d1f`)

## Connecting logic to the screens

- **Wrote the ViewModels** for all the screens. A ViewModel sits between a screen and the logic: it gives the screen its data and handles button taps. (`ff8b0fa` to `78a20df`)
- **Made plain debug screens** with simulated people, to try the features before the real design is ready. (`03197a8`, `21e35e5`, `03c9fe6`)
- **Fixed two group problems**: a wrong ID for a new group, and a form that kept its old text. (`4920ef1`, `f2cf041`)
- **Wrote ViewModel tests.** (`cda0a34`)

## Login server (extra work)

**Goal:** a small server that checks the Google sign-in and gives out certificates. Messages never pass through it.

- **Built the server**, in `androidApp/backend/`. It checks Google sign-ins, signs certificates and renews them. (`f07da2a` to `3c53803`)
- **Connected the app to it** for release builds. (`4f2d507`, `9f8eafc`)
- **Wrote tests** for the server and the connection. The 12 server tests used made-up Google sign-ins, not real accounts. (`65a4094`, `9cafdc2`)
- **Wrote a setup guide.** (`c84075f`)
- **Added the Google web client ID**, a debug switch to try real Google sign-in, and logs that show why a sign-in failed. (`0c542cf`, `2b9a885`, `93fc6f1`)

---

## Pull requests

### PR #1: Add initial Ripple Android UI integration

- **By:** Anagha (Person 2's screens), opened 26 December 2026
- **From / to:** `feature/person2-ui` into `main`
- **State:** merged into `main` on 27 December 2026 (`3840175`)
- **What it adds:** the theme, navigation, shared parts and the first screens
- **Link:** https://github.com/shammazhere/ripple/pull/1

What happened next:

- Its screens did not match Figma and showed only sample data, so they were made again from the Figma design.
- It changed `MainActivity.kt` in the same place as our branch. We kept our version, because it opens the right chat from a notification.

---

## Still to do

- [ ] Try the app on a real phone: camera, permissions, notifications and renaming.
- [ ] Test real Google sign-in on a phone. The steps are in `NOTES.md`.
- [ ] Put the login server online and add its address to the app.
- [ ] Agree on the certificate format with the Security team.
- [ ] Replace the fake mesh and identity when the other teams are ready.
- [ ] Set the AI computer's address.

---

## How to add a new entry

Copy this to the end of the log below:

```
### Date: short title
- **What:** what was done, in one or two simple sentences.
- **Why:** the reason.
- **Checked:** how it was tested, or "not tested yet".
- **Commit:** the commit ID
```

## Log

### 27 December 2026: started this file
- **What:** wrote down all the work done so far, and looked at PR #1.
- **Why:** so anyone on the team can see what is finished and what is left.
- **Checked:** compared with the commit history and `NOTES.md`. The app itself was not built.
- **Commit:** `add task files`

### 27 December 2026: accepted PR #1
- **What:** merged Anagha's first screens into `main`.
- **Why:** so the whole team works from the same code.
- **Checked:** GitHub shows it as merged. It changed only `androidApp`.
- **Commit:** `3840175`

### 27 December 2026: made the screens match Figma
- **What:** made all 42 Figma screens again with the same colours, font, icons, sizes and spacing. Settings has a Dark / Light button, and the app remembers the choice.
- **Why:** the first screens did not look like the design.
- **Checked:** made a picture of each screen in both modes and compared it with Figma. On average 0.26% of the pixels differ, mostly by half a pixel.
- **Commit:** `f68c632`

### 27 December 2026: built the app for the first time
- **What:** fixed two errors that stopped the build. One was in the code that deletes a chat, the other in a test.
- **Why:** the code had never been compiled before.
- **Checked:** the debug and release apps build, and all tests pass.
- **Commit:** `1869192`

### 27 December 2026: connected the screens to the real logic
- **What:** every screen now shows real data and every button does its job: sign-in, permissions, nearby people, chats, message requests, groups, AI chat, contacts, QR code, camera scanner, settings and "Delete all data".
- **Why:** before this, the screens showed only sample people.
- **Checked:** 87 tests pass. The real app was also used from start to end on the PC with simulated people. That found one bug, "Delete everything" did nothing, which is fixed.
- **Not checked:** a real phone.
- **Commit:** `8ed3374`, `f68c632`, merged into `main` in `c2924e6`
