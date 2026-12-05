# Consnow Messaging — Step 1: Architecture & Implementation Plan (30 Nov 2026)

Status: **proposal, awaiting Ankit's approval. No code written.**
Builds on `claude/messaging-step0-discovery.md`.

## 0. Decisions

| # | Decision | Source |
|---|---|---|
| D1 | After **Disconnect**: history hidden and sending blocked for both people; both restored on reconnect (Undo, accepted request). | Ankit |
| D2 | **No Block** in this phase. Disconnect is the only way to stop chat. | Ankit |
| D3 | Layering: **clients → Consnow backend → (chat provider + Consnow Postgres)**. The backend is connected to both, so the provider can be replaced later. | Ankit |
| D4 | Mirror: user mapping, conversations, membership, messages (full text, type, timestamps, edit/delete state, client IDs), read cursors, webhook idempotency. Attachments, replies, reactions when those features ship (Phase 2). Never ephemeral events. | Ankit's mirroring spec |
| D5 | **Hybrid transport**: the apps use Stream's low-level SDK only for the live connection, behind Consnow interfaces. Every permission decision, conversation creation and membership change goes through the backend. | **Default — confirm.** Inferred from D3 + D4 (the spec mirrors *from* Stream via webhooks) |
| D6 | New-message push sent by **Consnow backend** (FCM/APNs) from mirrored `message.new`, after a friendship check. Stream push left off. | **Default — confirm** |
| D7 | App order after backend: **Android → Web → iOS** (iOS first needs connect/disconnect parity). | **Default — confirm** |
| D8 | Stream account: not created yet. Need **two Stream apps**: `consnow-dev` (tests, staging) and `consnow-prod`. Apply for Maker on prod. | Ankit / action |
| D9 | Railway production is healthy; local backend == GitHub `82a56ad`, clean tree. | Ankit / verified |

## 1. Architecture

```
 Android / Web / iOS
   │  REST (JWT)                          │ WebSocket (Stream user token, chat screens only)
   ▼                                      ▼
 Consnow backend (NestJS) ──server API──► Stream Chat (realtime transport + primary message store)
   │  owns: auth, friendship, chat permission,    │
   │  conversation creation, membership, tokens,  │ webhooks (signed) + before-send hook
   │  webhook intake, mirror, push                ▼
   ▼                                      Consnow backend /webhooks/stream
 Postgres (users, connections, chat_* tables)
```

Why hybrid (D5) and not fully proxied: a fully proxied design would make Consnow build realtime delivery, offline queueing, retries, ordering and read receipts itself, on a backend that can only run as one instance today. Stream would then add little beyond storage. Hybrid keeps Stream for what it is good at while the backend keeps every *decision*. Portability cost: on a provider switch, the backend adapter plus one data-source class per app change; UI and domain code do not.

### What the backend does NOT do (deliberate)
- It does not proxy message send/receive. Clients send through the SDK; the backend sees every message via the before-send hook and webhooks.
- It does not serve mirrored messages to clients in Phase 1. The mirror is an archive for migration/compliance. Not exposing it removes a whole class of authorization bugs.

## 2. Security model (most important section)

Stream's own docs say two things that shape this:
- Removing a member does **not** by itself revoke read access; read access depends on the channel type's permissions.
- The **user who created a channel can read it as its owner on any channel type**.

So enforcement is layered:

1. **Custom channel type `consnow_dm`** (configured by an idempotent backend script, task B8):
   - Read/send only for the `channel_member` role.
   - Remove from the `user` role every grant starting `create-channel`, `update-channel-members`, `add-own-channel-membership`, `remove-own-channel-membership` (incl. `-owner`, `-any-team` variants). Clients can neither create channels nor change members.
   - Channels created **server-side with `created_by = consnow-system`**, so neither friend is the owner.
   - Phase 1 config: uploads off, reactions off, replies off, typing off, URL enrichment off (Stream would fetch links users send), max length 2,000 chars, Stream push off.
2. **Membership mirrors friendship.** `active` connection ⇒ both are members. `revoked` ⇒ both removed (history hidden, D1). Reconnect ⇒ re-added with `hide_history: false` (history restored, D1).
3. **Before-message-send hook** (defense in depth): every send is checked against `hasActiveConnection(sender, peer)` in Postgres before Stream stores it. Covers the window where a Stream membership call failed and the reconciler hasn't fixed it yet.
4. **Tokens**: Stream user tokens are signed only by the backend, carry `exp` (default 1 h), and are fetched by the SDK's token provider. API secret only in Railway env (`STREAM_API_SECRET`), never in apps, logs or git. The public API key is returned by `/chat/token`.
5. **Webhooks**: HMAC-SHA256 over the raw body with the API secret, constant-time compare, reject before parsing. No signed timestamp ⇒ replay safety comes from idempotency (inbox keyed by webhook ID / provider message ID).
6. Socket.IO `connection_changed: disconnected` already reaches the peer; the app closes the open conversation and clears that channel from the SDK's local cache.

Known residual windows (documented, tested):
- Read access after disconnect lasts until the Stream remove-member call succeeds (normally < 1 s; retried; reconciler bound).
- Before-send hook behaviour when Consnow is down or slow (fail-open vs fail-closed) must be **verified against Stream live** in B11 before relying on it.

Not E2EE. Stream encrypts in transit and at rest; Consnow and Stream can read messages. The app and privacy policy must not claim otherwise.

## 3. Backend design

New module `src/messaging/` (follows existing per-feature module pattern):

| File | Responsibility |
|---|---|
| `messaging-provider.ts` | Provider-neutral interface + types. **Only these methods**: `upsertUser`, `deleteUser`, `revokeUserTokens`, `createUserToken(userId, ttl)`, `ensureDirectChannel(channelId, memberIds)`, `setMembers(channelId, add[], remove[])`, `verifyAndParseWebhook(rawBody, signature) → ProviderEvent`. |
| `stream/stream-messaging.provider.ts` | The **only** file importing `@stream-io/node-sdk` (Stream's current server SDK; `stream-chat` v10 is client-only). Maps Stream ↔ `ProviderEvent`. |
| `stream/configure-stream-app.ts` | Idempotent script: channel type, permissions, webhook URLs, push off. |
| `chat-policy.service.ts` | `canChat(a, b)` = `ConnectionsService.hasActiveConnection` + both users exist. One place for the rule. |
| `conversations.service.ts` | Sorted-pair conversation, idempotent + race-safe create, provider channel ensure. |
| `membership-sync.service.ts` | Subscribes to `ConnectionsService.onEvent`; applies desired membership; reconciler (startup, every 5 min, and per-user on `/chat/token`). |
| `chat-token.controller.ts` | `POST /chat/token` |
| `conversations.controller.ts` | `POST /chat/conversations {peerId}` |
| `webhooks/stream-webhook.controller.ts` | `POST /webhooks/stream`, `POST /webhooks/stream/before-send` (no JWT; signature; `@SkipThrottle`) |
| `webhooks/inbox-processor.service.ts` | Drains the inbox with `FOR UPDATE SKIP LOCKED` (safe if the backend is ever scaled out). |
| `mirror.service.ts` | Idempotent upserts of messages / read state. |
| `message-push.service.ts` | Push for `message.new` (Phase 1 task B12). |

`main.ts`: `NestFactory.create(AppModule, { rawBody: true })`. Feature flag `MESSAGING_ENABLED`: when off, routes 404 and nothing touches Stream (safe deploy before Stream is set up). Config validated at boot only when enabled.

Provider interface deviates from the brief's list (no `sendMessage/getMessages/updateMessage/deleteMessage/addMember/removeMember/revokeAccess`): with D5 the backend never sends or reads messages through the provider, and add/remove/revoke collapse into `setMembers`. Smaller interface = smaller migration surface.

### API

| Method | Path | Auth | Behaviour |
|---|---|---|---|
| POST | `/chat/token` | JWT | Upsert provider user (lazy, idempotent), reconcile this user's memberships, return `{ provider: 'stream', apiKey, userId, token, expiresAt }`. 20/min/user. |
| POST | `/chat/conversations` | JWT | Body `{ peerId: uuid }`. 403 unless active connection. Returns `{ conversationId, provider: { type, channelId } }`. Idempotent. 30/min/user. |
| POST | `/webhooks/stream` | HMAC | Verify → insert into inbox (dup ⇒ no-op) → 200 within ~6 s budget → process async. |
| POST | `/webhooks/stream/before-send` | HMAC | Allow / reject (`message.type=error`) by `canChat`. |

Conversation list and unread counts come from the Stream SDK, which only returns channels the user is a member of (= active friends).

### Data flows
- **Open chat**: app `POST /chat/conversations {peerId}` → policy check → `INSERT … ON CONFLICT (user_low_id, user_high_id) DO NOTHING` → ensure Stream channel `consnow_dm:<conversationId>` with both members → app watches that channel via SDK.
- **Send**: app SDK sends (client-generated message ID = idempotency key) → Stream calls before-send hook → stored → realtime to peer → `message.new` webhook → inbox → mirror → push to peer's devices.
- **Disconnect**: existing `disconnect()` commits → event → membership-sync removes both from channel → (retry/reconcile on failure). Undo / accept → re-add without hiding history.
- **Delete account**: existing transaction + delete `chat_*` rows for the user + provider `deleteUser` (hard) + revoke tokens; provider call retried via an outbox row if Stream is down.

### Schema (migration in task B2; Phase 1 tables only)

```sql
chat_provider_users (
  user_id uuid PK, provider varchar(16), provider_user_id varchar(64) UNIQUE,
  synced_at timestamptz, deleted_at timestamptz NULL)

chat_conversations (
  id uuid PK, user_low_id uuid, user_high_id uuid,
  provider varchar(16), provider_channel_type varchar(32), provider_channel_id varchar(64) UNIQUE,
  created_at, updated_at,
  UNIQUE (user_low_id, user_high_id), CHECK (user_low_id < user_high_id))

chat_conversation_members (
  conversation_id uuid, user_id uuid, PK (conversation_id, user_id),
  desired_status varchar(16),   -- active | removed (derived from connections.status)
  synced_status  varchar(16),   -- what the provider last confirmed
  synced_at timestamptz, last_error text NULL)

chat_messages (
  id uuid PK, provider_message_id varchar(255) UNIQUE, conversation_id uuid, sender_id uuid,
  type varchar(16), text text, client_message_id varchar(255) NULL, parent_message_id uuid NULL,
  created_at timestamptz, provider_updated_at timestamptz, edited_at timestamptz NULL,
  deleted_at timestamptz NULL,
  INDEX (conversation_id, created_at))

chat_read_state (
  conversation_id uuid, user_id uuid, PK (conversation_id, user_id),
  last_read_message_id varchar(255) NULL, last_read_at timestamptz, provider_event_at timestamptz)

chat_webhook_inbox (
  id varchar(128) PK,            -- X-Webhook-Id, else sha256(body)
  event_type varchar(64), payload jsonb, received_at timestamptz,
  status varchar(16), attempts int, next_attempt_at timestamptz, last_error text NULL, processed_at timestamptz NULL)
```

Attachments, reactions and edit history tables come with their Phase 2 features. `device_push_tokens` (multi-device) comes with B12.

Ordering & idempotency rules: upsert by `provider_message_id`; apply an update only if `provider_updated_at` is newer; `deleted_at` once set is never cleared by an older event; `message.updated` arriving before `message.new` creates the row; read cursor only moves forward. Failed inbox rows retry with backoff (max 8), then `dead` + error log. Processed rows purged after 7 days.

### Privacy
Full message text in Railway Postgres = new sensitive data. Before launch: privacy policy update (what is stored, where — Stream (US/EU region choice) and Railway — retention, deletion), account deletion covers both stores, logs never contain message text or tokens. Disconnected conversations are kept (hidden), because D1 restores them on reconnect.

## 4. Client design

### Android (after toolchain upgrade A1)
```
features/chat/
  domain/   ChatRepository, ConversationSummary, ChatMessage(id, clientId, conversationId,
            senderId, text, createdAt, status: Pending|Sent|Failed, deleted), ChatConnectionState
  data/     ChatApi (Retrofit: /chat/token, /chat/conversations)
            StreamChatDataSource  ← only package importing io.getstream.*
            ChatConnectionManager ← connects when a chat screen is visible, disconnects 30 s after
                                    the app leaves the foreground; never from StepCounterService
            mappers (Stream ⇄ domain)
  presentation/ ChatListViewModel, ConversationViewModel, Compose screens (Consnow design)
```
- Uses Stream's built-in offline storage (its own DB, so our Room DB and its destructive-migration fallback are untouched). Sign-out: disconnect with local persistence flushed.
- Pending/failed/retry UI driven by SDK sync state mapped to `ChatMessage.status`.
- Entry: "Message" on PeerStepsScreen (connected friends only) + chats list from Home.
- FCM `chat_message` type → notification → deep link `conversation/{conversationId}`.

### Web (plain JS)
`src/chat/` mirrors Android: `chatRepository.js` interface, `streamDataSource.js` (only file importing `stream-chat` v10 client), hooks, components. Stream token in memory only. Adds **vitest** for chat logic (justified: no test runner exists).

### iOS
Prerequisite **I0**: D1 connect/disconnect parity + B6/B7 consent bugs + Socket.IO. Then `StreamChat` (low-level, not `StreamChatUI`) via SPM behind a `ChatService` protocol.

## 5. Testing strategy

| Level | What | Mocked? | Runs where |
|---|---|---|---|
| Backend unit | policy, pairing, token TTL, webhook signature (valid/invalid/missing/tampered/oversized), inbox dedupe, mirror ordering/deletion, membership desired-vs-synced, push gating | Fake repos (existing `fakeRepo` pattern), **fake provider** | `npm test` here |
| Backend integration | Real Postgres (existing embedded-postgres harness) + real HTTP + real migrations; signed webhook payloads; concurrent conversation creation; restart mid-inbox | **Fake provider** (labelled) | here |
| Provider contract (live) | `StreamMessagingProvider` against **`consnow-dev` Stream app**: channel type lockdown (non-member can't read, member can't add members or create channels, removed member loses read, re-add restores history), token expiry, before-send hook reject + timeout behaviour | **None — real Stream** | here, opt-in via `STREAM_TEST_*` env |
| E2E | Two users: register → connect → tokens → two `stream-chat` Node clients send/receive/read/unread/reconnect; disconnect revokes; undo restores; webhook mirror lands in DB | None | backend deployed to a **Railway staging env** with `consnow-dev` (webhooks need a public URL) |
| Android | ViewModel/mapper/connection-manager JVM tests with fake repository; instrumentation + manual device QA | Fakes (labelled) | **Your Android Studio** — I can't build Android here |
| Web | vitest units; manual browser QA | Fakes | here |

Tooling fixes proposed in B1: add `typecheck` script; fix the broken `lint` script (either add ESLint + config or remove the script — your call).

## 6. Phased plan (each task = one RED→GREEN→REFACTOR→VERIFY cycle, report, interview, then stop)

**Prerequisites (you):** create Stream account + `consnow-dev` app (free Build plan is fine for dev); apply for Maker for prod; create a Railway **staging** environment; commit the Android onboarding WIP; delete the stale lock (see report).

**Phase 1 — Backend**
- **B1** Messaging module skeleton, `MESSAGING_ENABLED` flag, config validation, `typecheck` script. *(no Stream needed)*
- **B2** Migration for Phase-1 chat tables + entities.
- **B3** `ChatPolicyService` + `ConversationsService` (sorted pair, idempotent, race-safe).
- **B4** Provider interface + fake provider + `StreamMessagingProvider` (users, tokens, channels, members) + live contract tests.
- **B5** `POST /chat/token`.
- **B6** `POST /chat/conversations`.
- **B7** Membership sync on disconnect / undo / reconnect + reconciler.
- **B8** Stream app configuration script + live permission-lockdown tests (**security gate**: B9+ blocked until green).
- **B9** Raw body, webhook endpoint, signature verification, inbox.
- **B10** Inbox processor + message/read-state mirror.
- **B11** Before-send hook (+ verify Stream's timeout behaviour live).
- **B12** `device_push_tokens` (multi-device) + message push (FCM; APNs alert).
- **B13** Account deletion + token revocation for chat.
- **B14** E2E suite on staging.

**Phase 1 — Android**: A1 Kotlin 2.2 / Compose plugin / KSP / Room upgrade only (regression of steps, lock, socket, push on a device) → A2 domain + repository contract → A3 Stream data source + connection manager → A4 conversation screen (pending/failed/retry) → A5 chat list + unread → A6 push + deep link → A7 disconnect + sign-out cleanup.

**Phase 1 — Web**: W1 vitest + chat repository → W2 data source → W3 UI → W4 disconnect/sign-out.

**Phase 1 — iOS**: I0 parity prerequisites → I1–I4 same shape as Android.

Phase 2 (typing, presence, images, replies, reactions, edit/delete, attachment portability) and Phase 3 (abuse reporting, monitoring, perf) unchanged from the brief. Exception: basic rate limits on the new endpoints ship in Phase 1.

## 7. Risks

1. Stream permission semantics are subtle → B8 live tests are a release gate.
2. Before-send hook failure mode unknown until tested live (fail-open would weaken layer 3; layers 1–2 still hold).
3. Webhooks need a public URL → staging env needed for E2E.
4. Kotlin 2.2 upgrade can break the step-tracking build → isolated task A1, device regression by you.
5. Free plans cap concurrent connections at 100 → connection manager must stay foreground-only.
6. Single backend instance: inbox/reconciler are DB-driven so restarts don't lose work.
7. Privacy policy must be updated before chat ships.
8. I cannot build or run Android/iOS; those verifications are yours, and reports will say so.

## 8. Still to confirm
1. D5 hybrid transport. 2. D6 Consnow-sent push. 3. D7 app order. 4. Stream token TTL 1 h. 5. Lint: add ESLint or drop the script. 6. Max message length 2,000.
