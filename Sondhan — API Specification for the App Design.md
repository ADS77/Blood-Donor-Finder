# Sondhan — API Specification for the App Design

Nov 20, 2026 · @shanta

## Overview and conventions

The 39 screens need about 115 REST endpoints across 9 services, plus one WebSocket channel and 20 Kafka events. They are grouped by the service that owns them, matching your Spring Boot microservices split (Auth/Users, Geo Search, Notifications, Trust/Organizations).

| Service | Owns | Base path |
| --- | --- | --- |
| auth-service | Accounts, OTP, tokens, sessions, passwords | `/api/v1/auth` |
| user-service | Profile, donor settings, availability, privacy, blocks | `/api/v1/users` |
| geo-search-service | Donor search, nearby counts, geocoding | `/api/v1/search`, `/api/v1/geo` |
| request-service | Blood requests, invitations, donor responses, timeline | `/api/v1/requests` |
| chat-service | Conversations, messages, sharing (REST + WebSocket) | `/api/v1/chats`, `/ws` |
| donation-service | Completion events, verification, disputes, history, stats | `/api/v1/donations` |
| notification-service | Inbox, push tokens, preferences | `/api/v1/notifications` |
| trust-service | Reports, verification badges, organisations, rate limits | `/api/v1/reports`, `/api/v1/orgs` |
| content-service | Community articles, events, campaigns, help/FAQ | `/api/v1/community`, `/api/v1/help` |

**Conventions every endpoint follows**

- **Gateway:** all calls go through the API gateway, which validates the JWT access token and forwards `X-User-Id` to services. Services still verify the token signature (this closes the JWT gap found in the Geo Search review).
- **Auth:** `Authorization: Bearer <access>`; access tokens last 15 min, refresh tokens 30 days and rotate on use.
- **Idempotency:** every create that sends notifications (`POST /requests`, `/invitations`, `/completions`, `/messages`) takes an `Idempotency-Key` header, so a retry on a weak connection never alerts donors twice.
- **Pagination:** cursor-based — `?limit=20&cursor=<opaque>` → `{ items, nextCursor }`.
- **Errors:** RFC 7807 problem JSON — `{ type, title, status, code, detail, fieldErrors[] }`. Stable `code` values drive the error screens (e.g. `SEARCH_UNAVAILABLE`, `RATE_LIMITED`, `REQUEST_EXPIRED`).
- **Rate limits:** `429` with `Retry-After` and `{ code: "RATE_LIMITED", resetAt }` — powers the "Request limit reached" state.
- **Times:** ISO-8601 UTC in the API; the app shows Asia/Dhaka time.
- **Blood groups:** `A_POS, A_NEG, B_POS, B_NEG, O_POS, O_NEG, AB_POS, AB_NEG` on the wire; the app renders A+, A−, etc.

**Privacy rules the API enforces (not the app)**

1. Search and public-profile responses never contain phone, email, address, date of birth or coordinates. Use separate public DTOs, never the entity.
2. Distance is rounded server-side (to 0.5 km under 5 km, to 1 km above) and returned as `approxDistanceKm`.
3. Contact details are released only through the chat `share-contact` endpoint, after a request is accepted, by the owner's explicit action.
4. `discoverable=false` or `available=false` removes a donor from the geo index within seconds (via event), not at next sync.

## 1. Auth & onboarding

These back screens 01–06 (Splash → Donor setup) and Flow A. Registration is two-step: create a pending account, then verify the phone by OTP before it can log in or be indexed as a donor.

| # | Method & path | Purpose | Key request → response | Screens |
| --- | --- | --- | --- | --- |
| A1 | `GET /api/v1/app/config` | Min app version, feature flags, support links | → `{ minVersion, flags, emergencyNumber: "999" }` | Splash |
| A2 | `POST /auth/register` | Create pending account | `{ fullName, phone, email?, password, bloodGroup, dateOfBirth, gender?, district, city, area, address?, lat?, lng?, intent: DONOR\|REQUESTER, acceptedTermsVersion }` → `{ userId, otpSessionId }` | Sign up |
| A3 | `POST /auth/otp/send` | Send or resend OTP (rate-limited: 1/60 s, 5/day) | `{ phone, purpose: REGISTER\|LOGIN\|RESET\|PHONE_CHANGE }` → `{ otpSessionId, resendAfter }` | Sign up, Forgot password |
| A4 | `POST /auth/otp/verify` | Verify phone; activates account | `{ otpSessionId, code }` → `{ accessToken, refreshToken, user }` | Sign up |
| A5 | `POST /auth/login` | Phone-or-email + password | `{ identifier, password, device }` → tokens, or `{ otpRequired: true }` when 2-step is on | Login |
| A6 | `POST /auth/oauth/google` | Continue with Google | `{ idToken }` → tokens, or `{ needsProfile: true }` to finish sign-up | Login |
| A7 | `POST /auth/token/refresh` | Rotate tokens | `{ refreshToken }` → new pair | All |
| A8 | `POST /auth/logout` | Revoke this device's session + push token | — → `204` | Profile |
| A9 | `POST /auth/password/reset` | Reset with OTP | `{ otpSessionId, code, newPassword }` → `204` | Forgot password |
| A10 | `GET /auth/availability?phone=&email=` | Inline "already registered" check | → `{ phoneTaken, emailTaken }` | Sign up |
| G1 | `GET /api/v1/geo/reverse?lat=&lng=` | "Use my current location" → address | → `{ district, city, area, displayAddress, accuracyM }` | Sign up, Location, Edit profile |
| G2 | `GET /api/v1/geo/autocomplete?q=` | Area / hospital / address search | → `[{ placeId, label, type: AREA\|HOSPITAL\|ADDRESS, district, city }]` | Find donors, Create request |
| G3 | `GET /api/v1/geo/divisions` | District → city → area tree for dropdowns (cache 24 h) | → `[{ district, cities:[{ city, areas[] }] }]` | Sign up, Search, Request |

- Store the exact coordinates only in user-service; geo-search-service gets them through the `donor.location.updated` event.
- `A2` validation errors return `fieldErrors` keyed by field, which the form shows inline (e.g. *Passwords don't match*).
- Donor setup (screen 06) reuses the user-service endpoints in the next section (`U4`, `U6`).

## 2. Profile, donor settings, privacy & security

user-service owns everything the user edits about themselves; auth-service owns passwords, 2-step and sessions. Any change to availability, location, blood group or discoverability emits an event so geo-search re-indexes immediately.

| # | Method & path | Purpose | Key request → response | Screens |
| --- | --- | --- | --- | --- |
| U1 | `GET /users/me` | Full private profile | → `{ id, fullName, displayName, displayMode, phone, email, bloodGroup, bloodGroupStatus, dob, gender, location{district,city,area,address}, verification{phone,id}, memberSince }` | Profile, Edit profile |
| U2 | `PATCH /users/me` | Edit profile fields | partial of U1 (not phone) → updated profile | Edit profile |
| U3 | `POST /users/me/phone-change` | Change phone (needs A3 OTP with `PHONE_CHANGE`) | `{ otpSessionId, code, newPhone }` → `204` | Edit profile |
| U4 | `PUT /users/me/location` | Set location from GPS or manual pick | `{ lat?, lng?, district, city, area, address?, source: GPS\|MANUAL }` → location | Sign up, Location, Availability, Edit profile |
| U5 | `POST /users/me/avatar` | Upload photo (multipart, ≤ 2 MB, stripped EXIF) | file → `{ avatarUrl }` | Edit profile |
| U6 | `GET` / `PUT /users/me/donor-profile` | Donor settings | `{ available, lastDonationDate, radiusKm, contactPreference: CHAT_ONLY\|CHAT_THEN_PHONE, schedule{ days[], from, until, allowEmergencyOutside } }` | Donor setup, Availability |
| U7 | `PUT /users/me/availability` | Quick toggle or pause | `{ available, pauseUntil?: date\|null }` → donor-profile | Home banner, Availability, Profile |
| U8 | `GET /users/me/eligibility` | Informational days-since-last-donation | → `{ lastDonationDate, daysSince, guidanceMinDays: 90, guidanceMaxDays: 120, disclaimer }` | Donor setup, Availability, Incoming request |
| U9 | `POST /users/me/past-donations` | Self-reported past donation (always unverified) | `{ date, place, note? }` → record | Donor setup, Donation history (+) |
| U10 | `GET` / `PUT /users/me/privacy` | Discoverability and display rules | `{ discoverable, showShortName, showDonationCount, showLastActive, useLocationForMatching, requestsFrom: ANYONE\|VERIFIED_ONLY }` | Privacy |
| U11 | `GET /users/me/blocks` | Blocked users | → `[{ userId, displayName, blockedAt, reason }]` | Privacy |
| U12 | `POST /users/{id}/block` / `DELETE /users/{id}/block` | Block / unblock (blocks also close shared chats and hide both sides from each other's search) | `{ reason? }` → `204` | Donor profile, Chat, Privacy |
| U13 | `POST /users/me/data-export` | Request data download (async, link by notification) | → `202 { exportId }` | Privacy |
| U14 | `DELETE /users/me` | Delete account (OTP-confirmed; outbox removes donor from every geo set and ES) | `{ otpSessionId, code }` → `202` | Privacy |
| S1 | `POST /auth/password/change` | Change password | `{ currentPassword, newPassword }` → `204` | Security |
| S2 | `GET` / `PUT /auth/security-settings` | 2-step, login alerts (app lock is device-only) | `{ twoStepEnabled, loginAlerts }` | Security |
| S3 | `GET /auth/sessions` | Signed-in devices | → `[{ sessionId, deviceName, city, lastActiveAt, current }]` | Security |
| S4 | `DELETE /auth/sessions/{sessionId}` | Sign out another device | → `204` | Security |

- `U14` is where your outbox pattern matters most: write the deletion and a `user.deleted` outbox row in one transaction, then geo-search removes the donor from all Redis geo sets and Elasticsearch.
- `bloodGroupStatus` is `SELF_REPORTED` until a verified donation exists; changing it in `U2` resets it, matching the warning on Edit profile.

## 3. Donor search & public profiles

geo-search-service answers every "find" screen and must hit your sub-100 ms target, so it reads only from Redis geo sets / Elasticsearch, never from user-service at query time. All responses use the public DTO below.

| # | Method & path | Purpose | Key request → response | Screens |
| --- | --- | --- | --- | --- |
| D1 | `POST /search/donors` | Search with filters | `{ bloodGroup, units, origin: { lat, lng } \| { placeId } \| { district, city, area }, radiusKm, filters{ availableNow, likelyEligible, verifiedOnly, includeCompatible, preferredDate?, hospitalPlaceId?, lastActive: ANY\|WEEK\|TODAY }, sort: DISTANCE\|AVAILABILITY\|VERIFIED, cursor? }` → `{ total, items: [PublicDonorCard], nextCursor, suggestions? }` | Find donors, Filters, Results |
| D2 | `POST /search/donors/count` | Live "Show 9 donors" count while filters change (no list) | same body as D1 → `{ total }` | Filters sheet |
| D3 | `POST /search/donors/map` | Map view: clustered areas, never pins | D1 body → `[{ areaCentroid (rounded to ~500 m), count }]` | Results (map) |
| D4 | `GET /search/nearby-summary?radiusKm=10` | Per-group counts near me | → `{ A_POS: 42, …, O_NEG: { count: 2, low: true } }` | Home |
| D5 | `GET /search/nearby-donors?limit=3` | Home preview of available donors | → `[PublicDonorCard]` | Home |
| D6 | `GET /donors/{donorId}` | Public donor profile | → `PublicDonorProfile` | Donor profile |
| D7 | `GET /search/recent` / `DELETE /search/recent` | Saved last search (offline retry keeps filters) | → last D1 body | Find donors, Error state |

**`PublicDonorCard`** — `{ donorId (opaque, not userId), displayName ("Tanvir A." or "Donor #3107"), avatarUrl?, bloodGroup, availability: AVAILABLE_NOW\|AVAILABLE_LATER\|BUSY, availabilityNote?, approxDistanceKm, area, district, verified, verifiedDonationCount?, lastActive?: TODAY\|THIS_WEEK\|null, invitationStatus?: SENT\|null }`

**`PublicDonorProfile`** — the card plus `{ memberSinceYear, responseRate, typicalReplyMinutes, badges[] }`. No phone, email, address, DOB, coordinates or last-donation date.

- `suggestions` on an empty D1 result powers the "No donors found" state: `{ widerRadius: { radiusKm: 25, count: 3 }, nearbyOrgs: [orgId] }`.
- `includeCompatible` uses a fixed red-cell compatibility table, and the UI tells the user to confirm with the hospital.
- Blocked users, the caller themself and `discoverable=false` donors are always excluded.
- Use `GEOSEARCH` (not the deprecated `GEORADIUS`) and guard the ranking formula against zero distance, as flagged in your Phase 2 review.

## 4. Blood requests & donor responses

request-service owns the request lifecycle (Draft → Expired) and every donor's response to it. The requester sees requests they created; the donor sees invitations they received. Both views come from the same `invitation` table.

**Requester side**

| # | Method & path | Purpose | Key request → response | Screens |
| --- | --- | --- | --- | --- |
| R1 | `POST /requests/drafts` / `PUT /requests/drafts/{id}` | Save or update a draft (all fields optional) | partial request → `{ draftId, savedAt }` | Create request (Save draft) |
| R2 | `GET /requests/drafts` / `DELETE /requests/drafts/{id}` | List / discard drafts | → `[DraftSummary]` | My requests (Drafts) |
| R3 | `POST /requests/preview` | Validate + estimate reach before submit | full request → `{ valid, fieldErrors[], donorsToNotify: 14 }` | Review request |
| R4 | `POST /requests` | Submit and start matching | `{ draftId?, bloodGroup, units, urgency: EMERGENCY\|WITHIN_24H\|SCHEDULED, neededAt, patientName?, hospital{ placeId?, name, address, lat, lng, district, city, area }, wardInstructions?, message?, visibility: NEARBY\|SELECTED_ONLY, contactPreference }` → `{ requestId: "SDN-24-01874", status: SEARCHING, donorsNotified }` | Review, Success |
| R5 | `GET /requests/mine?tab=ACTIVE\|PAST` | My requests list | → `[RequestSummary{ requestId, bloodGroup, units, unitsCovered, hospitalName, urgency, neededAt, status, responseCounts }]` | My requests, Home, Activity |
| R6 | `GET /requests/{id}` | Full details + responses + timeline | → `{ …request, status, unitsCovered, responses: [{ donor: PublicDonorCard, response, note?, question?, chatId? }], pendingCount, timeline: [{ status, at, note }] }` | Request details |
| R7 | `PATCH /requests/{id}` | Edit (allowed until a donor accepts; time/ward/message after) | partial → request | Request details (Edit) |
| R8 | `POST /requests/{id}/cancel` | Cancel with reason; notifies donors, archives chats | `{ reason }` → `{ status: CANCELLED }` | Request details |
| R9 | `POST /requests/{id}/renotify` | Resend alerts to non-responders (1 per 30 min) | → `{ notified: 11, nextAllowedAt }` or `429` | Request details |
| R10 | `POST /requests/{id}/invitations` | Invite specific donors from search | `{ donorIds[] }` → `[{ donorId, status: SENT }]` (rate limit: 10/hour) | Results, Donor profile |
| R11 | `DELETE /requests/{id}/invitations/{donorId}` | Withdraw request for one donor | → `204` | Donor response |
| R12 | `POST /requests/{id}/schedule` | Record agreed donation time with an accepted donor | `{ donorId, scheduledAt }` → timeline entry | Chat, Request details |

**Donor side**

| # | Method & path | Purpose | Key request → response | Screens |
| --- | --- | --- | --- | --- |
| R13 | `GET /invitations/incoming?status=PENDING\|ACCEPTED\|DECLINED` | Requests sent to me | → `[IncomingSummary{ invitationId, requestId, bloodGroup, units, hospitalName, approxDistanceKm, urgency, neededAt, expiresAt, requester{ displayName } }]` | Activity, Home, Dashboard |
| R14 | `GET /invitations/{invitationId}` | Incoming request details | → `{ …summary, message, requester{ displayName, memberSinceYear, pastRequests, completedRequests }, myEligibility }` | Incoming request |
| R15 | `POST /invitations/{invitationId}/accept` | Accept → opens chat | → `{ status: ACCEPTED, chatId }` | Incoming request |
| R16 | `POST /invitations/{invitationId}/decline` | Decline, optional reason (not shown unless chosen) | `{ reason?: NOT_AVAILABLE\|RECENTLY_DONATED\|TOO_FAR, shareReason }` → `204` | Incoming request |
| R17 | `POST /invitations/{invitationId}/question` | Ask for more info before deciding (pre-acceptance thread, no contact data) | `{ text }` → `{ threadMessageId }` | Incoming request, Donor response |
| R18 | `POST /invitations/{invitationId}/question/reply` | Requester answers a question | `{ text }` → message | Donor response |
| R19 | `GET /requests/nearby` | Open public requests near me that match my group | → `[IncomingSummary]` | Home (Active requests near you) |

- Matching after `R4` runs async: request-service emits `request.created`; geo-search returns eligible donor ids; notification-service sends pushes and writes `invitation` rows back.
- A scheduled job sets `EXPIRED` 24 h after `neededAt` and emits `request.expired`.
- Every write that moves status appends to the timeline, so `R6` never has to compute it.

## 5. Private chat

chat-service creates a conversation only when it consumes `invitation.accepted`, so no API can open a chat before mutual acceptance. Each chat is tied to one request and becomes read-only (archived) when that request completes, is cancelled or expires.

| # | Method & path | Purpose | Key request → response | Screens |
| --- | --- | --- | --- | --- |
| C1 | `GET /chats?archived=false` | Chat list | → `[{ chatId, requestId, bloodGroup, hospitalName, myRole: DONOR\|REQUESTER, other{ displayName, avatarUrl, online? }, lastMessage, unreadCount, archived }]` | Chat list, Activity badge |
| C2 | `GET /chats/{chatId}` | Header + pinned request | → `{ chatId, request: RequestSummary, other, myRole, status: OPEN\|ARCHIVED, canMarkComplete }` | Chat |
| C3 | `GET /chats/{chatId}/messages?before=&limit=30` | Message history | → `[Message{ id, senderId, type: TEXT\|SYSTEM\|LOCATION\|LIVE_LOCATION\|HOSPITAL\|CONTACT, body, payload?, sentAt, readAt? }]` | Chat |
| C4 | `POST /chats/{chatId}/messages` | Send text or a quick template | `{ clientMessageId, text }` → Message | Chat |
| C5 | `POST /chats/{chatId}/read` | Read receipts up to a message | `{ lastReadMessageId }` → `204` | Chat |
| C6 | `POST /chats/{chatId}/share/location` | Share a pin or live location (opt-in, auto-stops) | `{ mode: PIN\|LIVE, lat, lng, durationMin?: 60 }` → Message | Share sheet |
| C7 | `DELETE /chats/{chatId}/share/live-location` | Stop live location early | → `204` | Chat |
| C8 | `POST /chats/{chatId}/share/hospital` | Post the request's hospital + ward card | — → Message | Share sheet |
| C9 | `POST /chats/{chatId}/share/contact` | Reveal my phone to this person only (confirmed in UI, irreversible) | `{ confirm: true }` → Message (CONTACT) | Share sheet |
| C10 | `GET /chats/quick-templates?role=` | Localised quick messages | → `[{ id, text }]` | Chat |
| C11 | `POST /chats/{chatId}/report` | Report a conversation (attaches last 50 messages to the case) | `{ reason, note? }` → `{ caseId }` | Chat menu |

**WebSocket** — `wss://…/ws` (STOMP over WebSocket, JWT in the CONNECT frame). The client subscribes to `/user/queue/events` and receives:

- `message.new`, `message.read`, `typing` (optional), `presence` (optional)
- `live_location.updated`, `chat.archived`
- `request.status_changed`, `completion.status_changed` — these refresh the pinned request card and the timelines without polling.

On reconnect the client calls `C3` with the last seen id to catch up; push notifications cover the app-closed case.

## 6. Donation completion, verification & history

donation-service owns the completion event (Submitted by donor → Awaiting requester confirmation → Confirmed → Verified, or Disputed → Verified / Rejected). Only `VERIFIED` events count toward any "verified" number anywhere in the app.

| # | Method & path | Purpose | Key request → response | Screens |
| --- | --- | --- | --- | --- |
| V1 | `POST /donations/completions` | Donor marks donation complete (only for an accepted invitation; one per donor per request) | `{ requestId, donatedAt, hospitalName, note?, evidenceUploadId? }` → `{ completionId, status: AWAITING_REQUESTER }` | Mark complete, Completion submitted |
| V2 | `POST /donations/evidence` | Upload slip/receipt photo (≤ 5 MB, visible to the requester only) | multipart → `{ uploadId }` | Mark complete, Dispute |
| V3 | `GET /donations/completions/{id}` | Completion details + timeline | → `{ completionId, request, donor: PublicDonorCard, donatedAt, hospitalName, note, evidenceUrl? (signed, 10 min), status, timeline[] }` | Completion submitted, Confirm donation |
| V4 | `GET /donations/completions?role=REQUESTER&status=AWAITING_REQUESTER` | Completions waiting for me | → `[CompletionSummary]` | Dashboard (Pending actions), Activity |
| V5 | `POST /donations/completions/{id}/confirm` | Requester confirms → `VERIFIED` | `{ thankYouMessage? }` → `{ status: VERIFIED }` | Confirm donation |
| V6 | `POST /donations/completions/{id}/dispute` | Requester reports a problem → `DISPUTED` | `{ reason: NO_SHOW\|HOSPITAL_DID_NOT_ACCEPT\|FEWER_UNITS\|OTHER, details?, evidenceUploadId? }` → `{ status: DISPUTED, disputeId }` | Dispute |
| V7 | `POST /donations/disputes/{disputeId}/clarifications` | Either party adds their side (48 h window) | `{ text, evidenceUploadId? }` → clarification | Dispute, Notification |
| V8 | `GET /donations/disputes/{disputeId}` | Dispute thread + status | → `{ status, reason, clarifications[], dueAt, resolution? }` | Dispute |
| V9 | `POST /admin/donations/disputes/{disputeId}/resolve` | Support resolves → `VERIFIED` or `REJECTED` (admin role) | `{ outcome, note }` → `204` | Support tool |
| V10 | `GET /donations/history?status=ALL\|VERIFIED\|PENDING\|DISPUTED` | My donation history (platform + self-reported) | → `{ totals{ total, verified, pending }, items: [{ date, bloodGroup, hospital, requestId?, status, requesterConfirmation, donorNote, source: PLATFORM\|SELF_REPORTED }] }` | Donation history |
| V11 | `GET /donations/stats/me` | Impact numbers | → `{ totalDonations, verifiedDonations, estimatedPatientsHelpedMax, requestsSupported, perYear: [{ year, verified }], badges[], nextBadge }` | Home (Your impact), Dashboard |

- `V5` writes `VERIFIED` and an outbox row in one transaction; the `donation.verified` event then updates the donor's history and badges, closes the request's unit count, archives the chat and adds to community stats.
- Auto-reminders go to the requester at 12 h and 36 h. An unconfirmed completion stays `AWAITING_REQUESTER` and is never auto-verified, because "verified" must mean both sides agreed.
- `estimatedPatientsHelpedMax` = verified × 3, always labelled as an estimate in the UI.

## 7. Notifications, dashboard, community, organisations & safety

These are the supporting services. Home and Dashboard use one aggregation endpoint each (a BFF in the gateway), so the app makes a single call per screen instead of six.

| # | Method & path | Purpose | Key request → response | Screens |
| --- | --- | --- | --- | --- |
| N1 | `GET /notifications?category=ALL\|REQUESTS\|CHATS\|DONATIONS\|REMINDERS&cursor=` | Inbox, grouped Today / Earlier by the app | → `[{ id, type, title, body, bloodGroup?, createdAt, read, deepLink: { screen, id } }]` | Notification center |
| N2 | `GET /notifications/unread-count` | Bell badge | → `{ total, chats }` | Home, Find, Profile headers |
| N3 | `POST /notifications/{id}/read` / `POST /notifications/read-all` | Mark one / all read | → `204` | Notification center |
| N4 | `PUT /devices/push-token` / `DELETE /devices/push-token` | Register FCM/APNs token per device | `{ token, platform, deviceId, locale }` | Login, Logout |
| N5 | `GET` / `PUT /notifications/preferences` | Per-type push on/off, quiet hours | `{ types: { NEW_REQUEST: true, … }, quietHours? }` | Profile › Notifications |
| H1 | `GET /bff/home` | Home screen in one call | → `{ user{ firstName, area, avatar }, unreadCount, availability, groupCounts (D4), nearbyDonors (D5), activeRequests (R5 + R19, max 2), impact (V11 subset) }` | Home |
| H2 | `GET /bff/dashboard` | Dashboard widgets + pending actions + activity | → `{ widgets{ donationsCompleted, verified, pendingRequests, acceptedInvitations, awaitingConfirmation, requestsCompleted, donorStatus }, pendingActions[], recentActivity[], perYear[], badges[], communitySummary }` | Dashboard |
| H3 | `GET /bff/activity?role=DONOR\|REQUESTER&filter=` | Merged activity feed with status badges | → `[{ kind, bloodGroup, title, subtitle, status, at, deepLink }]` | Activity |
| CM1 | `GET /community/articles?topic=` / `GET /community/articles/{slug}` | Donation guides and awareness | → article list / body | Community (Learn) |
| CM2 | `GET /community/events?near=` / `POST` / `DELETE /community/events/{id}/rsvp` | Events and RSVP | → `[{ id, title, startsAt, place, organiser{ name, verified }, goingCount, myRsvp }]` | Community (Events) |
| CM3 | `GET /community/campaigns` / `POST /community/campaigns/{id}/pledge` | Campaigns and pledges | → `[{ id, title, endsAt, pledged, target, myPledge }]` | Community (Campaigns) |
| CM4 | `GET /community/stats?area=` | Area-level verified donations (aggregate only) | → `{ verifiedThisMonth, activeDonors }` | Dashboard |
| O1 | `GET /orgs/{orgId}` | Organisation profile | → `{ name, type: HOSPITAL\|BLOOD_BANK\|NGO, verified, area, approxDistanceKm, hours, stockStatus{ group: OK\|LOW\|URGENT, updatedAt }, openRequests[], events[] }` | Hospital profile |
| O2 | `POST` / `DELETE /orgs/{orgId}/follow` | Follow for alerts | → `204` | Hospital profile |
| O3 | `GET /orgs/nearby?bloodGroup=` | Fallback blood banks | → `[OrgSummary]` | No-donors empty state |
| O4 | `PUT /orgs/{orgId}/stock` *(future, org role)* | Organisation updates stock status | `{ group: status }` | Org dashboard (future) |
| T1 | `POST /reports` | Report a user, request or message | `{ targetType: USER\|REQUEST\|CHAT, targetId, reason: ASKED_FOR_MONEY\|FAKE\|HARASSMENT\|OTHER, note?, alsoBlock }` → `{ caseId }` | Donor profile, Chat, Rate-limit state |
| T2 | `GET /trust/limits/me` | Remaining direct requests / renotifies this hour | → `{ invitationsRemaining, resetAt }` | Results, Request details |
| HP1 | `GET /help/faqs?q=` | Help articles and search | → `[{ id, question, answer }]` | Help |
| HP2 | `POST /help/tickets` | Contact support | `{ topic, message, attachments? }` → `{ ticketId }` | Help |
| HP3 | `GET /legal/{doc}` | Terms, privacy policy (versioned) | → `{ version, html }` | Sign up, Help |

## 8. Status lifecycles, events & screen map

The status badges in the design map one-to-one to these enums. Every transition is made by exactly one API, so the timelines stay trustworthy.

**Request status** (`request-service`)

| Status | Badge in design | Set by |
| --- | --- | --- |
| `DRAFT` | Draft | R1 |
| `SUBMITTED` → `SEARCHING` | Submitted, Searching for donors | R4, then matching job |
| `DONOR_CONTACTED` | Donor contacted | first invitation delivered / R10 |
| `DONOR_ACCEPTED` | Donor accepted | R15 |
| `DONATION_SCHEDULED` | Donation scheduled | R12 |
| `DONATION_COMPLETED` → `AWAITING_CONFIRMATION` | Awaiting requester confirmation | V1 |
| `VERIFIED_COMPLETED` | Verified completed | V5 (when units covered) |
| `CANCELLED` | Cancelled | R8 |
| `EXPIRED` | Expired | scheduler, 24 h after `neededAt` |

**Invitation status:** `SENT`, `SEEN`, `QUESTION`, `ACCEPTED`, `DECLINED`, `WITHDRAWN`, `EXPIRED`.

**Completion status** (`donation-service`): `SUBMITTED_BY_DONOR` → `AWAITING_REQUESTER` → `CONFIRMED_BY_REQUESTER` → `VERIFIED`, or `AWAITING_REQUESTER` → `DISPUTED` → `VERIFIED` | `REJECTED` (V9).

**Kafka events** (published through the transactional outbox and the `sondhan-events-commons` library)

| Event | Producer | Main consumers |
| --- | --- | --- |
| `user.registered`, `user.verified` | auth-service | user-service, notification-service |
| `donor.profile.updated` (availability, discoverable, blood group, radius) | user-service | geo-search-service |
| `donor.location.updated` | user-service | geo-search-service |
| `user.deleted` | user-service | geo-search, request, chat, notification |
| `user.blocked` | user-service | geo-search, chat |
| `request.created`, `request.updated` | request-service | geo-search (matching), notification |
| `request.cancelled`, `request.expired` | request-service | chat (archive), notification |
| `invitation.sent`, `invitation.accepted`, `invitation.declined`, `invitation.question_asked` | request-service | notification; chat (on accept) |
| `chat.message.sent` | chat-service | notification (push when offline) |
| `donation.completion.submitted` | donation-service | notification, request-service |
| `donation.verified`, `donation.disputed`, `donation.rejected` | donation-service | request, user (badges, last donation date), chat, notification, content (community stats) |
| `report.created` | trust-service | user-service (auto-restrict on repeat), support |

**Screen → API map**

| Screen | Endpoints |
| --- | --- |
| 01–03 Splash, Welcome, Login | A1, A5, A6, A7, N4 |
| 04–06 Sign up, Location, Donor setup | A2, A3, A4, A10, G1, G3, U4, U6, U8, U9, HP3 |
| 07 Home · 08 Dashboard | H1 · H2, CM4 |
| 09–12 Search, Filters, Results, Donor profile | G2, G3, D1–D3, D6, D7, R10, U12, T1, T2 |
| 13–14 Create, Review, Success | R1, R3, R4, G2 |
| 15–19 My requests, Details, Response, Incoming, Activity | R2, R5–R9, R11, R13–R18, H3 |
| 20–22 Chat list, Chat, Share sheet | C1–C11, R12, WebSocket |
| 23–27 Mark complete → History | V1–V8, V10 |
| 28–33 Profile, Edit, Availability, Notifications, Privacy, Security | U1–U14, S1–S4, N1–N3, N5, V11 |
| 34–36 Community, Hospital, Help | CM1–CM3, O1–O3, HP1–HP3 |
| 37–39 States | error `code`s, D1 `suggestions`, O3, T2, `429` |
