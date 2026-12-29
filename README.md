# SkillBridge

Students trade skills directly instead of paying for courses: one teaches Python, the other teaches UI/UX design. SkillBridge finds complementary peers, books sessions without calendar clashes, opens a live chat for each confirmed session and collects a rating afterwards.

**Stack:** Java 17, Spring Boot 3.5, MySQL 8 (H2 for development and tests), STOMP over WebSocket, React 19, Vite 8.

## Quick start

You need JDK 17+ and Node 22.12+. Maven is not required because the wrapper downloads it.

```bash
# Terminal 1: API on http://localhost:8080, in-memory H2, demo data
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev

# Terminal 2: UI on http://localhost:5173
cd frontend
npm ci
npm run dev
```

In Windows PowerShell, use `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"` for the first terminal.

With `make`, run `make install` once and then `make dev`.

### Demo accounts

The password for all of them is `Demo@1234`.

| Email | Teaches | Wants | Try this |
|---|---|---|---|
| `aisha@skillbridge.dev` | Python, SQL | UI/UX Design, Docker | Has an open chat with Rohan, and can rate Neha |
| `rohan@skillbridge.dev` | UI/UX Design, Figma | Python | Sign in from a private window and chat with Aisha |
| `meera@skillbridge.dev` | Java, Spring Boot | Docker | Has a pending request from Arjun to accept |
| `arjun@skillbridge.dev` | Docker, Linux | Java | Waiting for Meera's answer |
| `kabir@skillbridge.dev` | DSA, C++ | React | Session with Sana has started: mark it complete, then rate |
| `sana@skillbridge.dev` | React, JavaScript | DSA | The other side of Kabir's session |
| `neha@skillbridge.dev` | SQL | Python, Figma | Has a completed session with Aisha |
| `dev@skillbridge.dev` | Git | Python, Java | Has a cancelled session |

The seed loader runs in one transaction and does nothing if the accounts already exist. Session times are relative to the first start.

### With your own MySQL 8

```sql
CREATE DATABASE skillbridge;
CREATE USER 'skillbridge'@'localhost' IDENTIFIED BY 'choose-a-password';
GRANT ALL ON skillbridge.* TO 'skillbridge'@'localhost';
```

```bash
cd backend
DB_PASSWORD=choose-a-password SEED_ENABLED=true ./mvnw spring-boot:run
```

Flyway creates the tables on first start.

### With Docker

```bash
docker compose up --build   # MySQL 8, API and UI on http://localhost:3000
make docker-h2              # the same without MySQL
```

Copy `.env.example` to `.env` to change passwords, the port or seeding.

### Configuration

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | local MySQL, `skillbridge`, empty | Database (ignored by the `dev` profile) |
| `JWT_SECRET` | random at each start | Signing key, at least 32 bytes. Set it to keep logins valid across restarts |
| `JWT_TTL` | `12h` | Token lifetime |
| `ALLOWED_ORIGINS` | localhost 5173 and 3000 | Origins allowed for CORS and WebSocket |
| `SEED_ENABLED` | `false` (`true` in `dev` and Compose) | Load the demo accounts. Keep it off in public deployments |
| `BACKEND_URL` | `http://localhost:8080` | Where the Vite dev server proxies `/api` and `/ws` |

## Architecture

```
React (Vite) ── REST /api ──────► Spring MVC ──► services ──► MySQL 8 / H2
      │                               │              ▲
      └──── STOMP over /ws ──► handshake JWT check   │
                               frame allow-list ─────┘──► in-memory broker ──► subscribers
```

```
backend/src/main/java/com/skillbridge/
  auth/      registration, login, JWT issuing
  user/      profiles and the per-user lock
  skill/     tag normalization, Teach and Learn lists
  match/     the matching SQL
  session/   booking, lifecycle rules, overlap checks
  chat/      handshake auth, frame authorization, rate limit, history
  review/    ratings
  seed/      demo data
frontend/src/
  pages/     Auth, Explore, Sessions, Profile
  components/  dialogs, chat drawer, skill editor
  lib/       API client, auth state, chat hook, timezone conversion
```

### Matching

One SQL query unions two indexed joins, "they teach what I want" and "they want what I teach", and groups by peer. A peer found on both sides is reciprocal. Results are ordered by reciprocal first, then number of shared skills, then average rating. Both joins go through `user_skills (skill_id, kind, user_id)`, so cost depends on overlapping skills and not on the total number of users.

Tags are normalized, so `ReactJS`, `react` and ` React ` are one skill while `C`, `C++` and `C#` stay separate.

### Concurrency guarantees

**No participant ever holds two overlapping active sessions.** `PENDING` and `CONFIRMED` sessions both hold their slot.

1. Each booking or status change opens a transaction and runs `SELECT ... FOR UPDATE` on both participants' user rows, in ascending id order. Bookings that share a person are serialized. Bookings between unrelated people do not wait for each other. The fixed order rules out deadlocks between crossed bookings.
2. The overlap check (`start < otherEnd AND end > otherStart`) runs while the locks are held. Back-to-back sessions are allowed.
3. The loser gets `409 Conflict` with code `SLOT_TAKEN`.
4. Connections use `READ COMMITTED`. Under MySQL's default `REPEATABLE READ`, a transaction that waited for a lock could still read a snapshot from before the winner committed.
5. Sessions also carry an `@Version` column. Version clashes, lock timeouts and deadlocks are reported as `409 CONCURRENT_UPDATE`.

Because pending requests hold a slot, an unanswered request blocks that time until it is declined, withdrawn or past.

Ratings take the same locks. A unique index on `(session_id, reviewer_id)` backs up the one-rating rule, and rating totals are incremented in SQL so that none are lost.

### Session lifecycle

| From | To | Who | Condition |
|---|---|---|---|
| `PENDING` | `CONFIRMED` | invited peer | start time is in the future |
| `PENDING` | `DECLINED` | invited peer | |
| `PENDING` | `CANCELLED` | requester | |
| `CONFIRMED` | `CANCELLED` | either | |
| `CONFIRMED` | `COMPLETED` | either | session has started |

## REST API

Every endpoint except register, login and `/actuator/health` needs `Authorization: Bearer <jwt>`. Errors are problem JSON with a stable `code` and a readable `detail`.

| Method and path | Purpose |
|---|---|
| `POST /api/auth/register` | `{email, password, displayName, timezone?}` → token and profile |
| `POST /api/auth/login` | `{email, password}` → token and profile |
| `GET /api/me`, `PUT /api/me` | Own profile: `{displayName, bio, timezone}` |
| `POST /api/me/skills` | `{name, kind: TEACH\|LEARN, proficiency?}` |
| `DELETE /api/me/skills/{id}` | Remove a skill |
| `GET /api/skills?q=` | Tag suggestions |
| `GET /api/users/{id}` | Public profile |
| `GET /api/users/{id}/reviews` | Latest 20 reviews |
| `GET /api/matches?type=&q=&page=&size=` | Matches; `type` is `RECIPROCAL` or `PARTIAL` |
| `POST /api/sessions` | `{partnerId, teachSkillId?, learnSkillId?, startAt, durationMinutes, note?}` |
| `GET /api/sessions?status=&page=&size=` | Own sessions; `status` accepts a comma-separated list |
| `GET /api/sessions/counts` | Number of sessions per status |
| `GET /api/sessions/{id}` | One session |
| `POST /api/sessions/{id}/accept`, `/decline`, `/cancel`, `/complete` | Change status |
| `POST /api/sessions/{id}/review` | `{rating: 1-5, comment?}` |
| `GET /api/sessions/{id}/messages?before=&limit=` | Chat history, oldest first |

## WebSocket API

Connect to `/ws` with STOMP. The HTTP handshake returns 401 without a valid JWT, supplied in one of two ways:

- `Authorization: Bearer <jwt>`, for clients that can set headers
- `Sec-WebSocket-Protocol: v12.stomp, bearer.<jwt>`, for browsers. This keeps the token out of URLs and access logs

| Frame | Destination | |
|---|---|---|
| `SUBSCRIBE` | `/topic/sessions/{id}/chat` | Participants only, once the session is confirmed or completed |
| `SUBSCRIBE` | `/user/queue/errors` | Rejected messages for this connection: `{code, message}` |
| `SEND` | `/app/sessions/{id}/chat` | `{body}`, 1 to 1000 characters |

All other destinations are refused with a STOMP `ERROR`, including wildcards and direct publishing to `/topic`. Each user can send 10 messages in a burst and then one per second. Messages are broadcast only after the database commit and are ordered by `(sentAt, id)`.

## Tests

```bash
make test                      # or: cd backend && ./mvnw test
cd frontend && npm run build
```

| Class | Covers |
|---|---|
| `ConcurrentBookingTest` | Racing threads: one 201 and one 409, 12-way contention, crossed bookings, accept against cancel |
| `ChatWebSocketTest` | Handshake 401, outsider and wildcard rejection, spoofed publishing, persistence and order, rate and length limits |
| `MatchingTest` | Ranking, direction of skills, filters, pagination |
| `SessionLifecycleTest` | Transitions, participant-only access, overlap edges |
| `ReviewTest` | Completed sessions only, one rating per participant, averages |
| `AuthTest` | BCrypt, protected endpoints, tampered and expired tokens, profile, tags |
| `DemoSeederTest` | Seed data loads once and works |

To run the same suite on MySQL, point it at a throwaway database. **The tests delete every row in it.**

```bash
TEST_DB_URL='jdbc:mysql://localhost:3306/skillbridge_test?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true' \
TEST_DB_USER=... TEST_DB_PASSWORD=... make test-mysql
```

## Known limits

- The message broker and the chat rate limiter live in memory, so run one backend instance. Scaling out needs a broker relay such as RabbitMQ and a shared limiter.
- Token expiry is checked at the handshake and on every frame a client sends. A connection that only listens stays open until it disconnects.
- Login attempts are not rate limited, and there is no email verification or password reset.

## License

[MIT](LICENSE) © 2026 Ronak Soni
