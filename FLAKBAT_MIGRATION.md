# Wickedgram → FLAKBAT migration (modify source, not from zero)

Source: https://github.com/W1ckeddamn/Wickedgram_mobile.git
- Fork of exteraGram / Telegram Android, GPL-3.0 + exteraGram additional terms
  (attribution "based on exteraGram" required, no exteraGram name/logo as app name).
- Repo size ~676 MB; sparse checkout used for inspection:
  `~/workspace/wickedgram-flakbat/Wickedgram_mobile` @ 130801e.
- Build needs JDK17, Android SDK36, NDK29, CMake, Python3.11, API_KEYS
  (APP_ID/APP_HASH) and a signing keystore — none supplied here.

## Honest core fact
Telegram UI/controllers call MTProto TL objects through
`ConnectionsManager`/`tgnet` (native). Supabase speaks HTTPS REST +
Realtime websockets + Storage. There is no config swap: removing Telegram
servers breaks every request until a translation layer replaces tgnet calls
feature by feature. This overlay is phase 1 of that layer, not a working app.

## Phase 1 (this overlay)
1. `flakbat/FlakbatConfig.java` — Supabase hoka-chat URL + anon key slot
   (inject from existing FLAKBAT app config at build time; never service_role).
2. `flakbat/SupabaseClient.java` — minimal REST/Auth/Realtime-URL client
   (OkHttp-free, HttpURLConnection) for profiles/messages/channels.
3. `flakbat/TelegramTransportGate.java` — single kill-switch: when
   `FLAKBAT_BACKEND=true`, MTProto connection attempts are refused and
   routed to Supabase adapter; prevents silent Telegram-server use.
4. Rebrand checklist below.

## Phase 2..n mapping (each = separate verified batch)
| Telegram concept | Supabase hoka-chat |
|---|---|
| auth.sendCode/signIn | Auth email OTP / Google |
| users.getFullUser | profiles (+unique numeric id sequence) |
| messages.getDialogs | direct_messages + groups + server_channels |
| messages.sendMessage | insert direct/group/channel_messages |
| updates (long poll) | Realtime publication (schema_v45) |
| upload.saveFilePart | Storage buckets avatars/covers/posts/reels |
| channels.createChannel | servers + server_channels + members |
| messages.setTyping | Realtime broadcast / presence |
| premium/stars | premium_subscriptions / stars_wallets (manual) |
| secret chats E2E | NOT equivalent; keep local-only or drop |
| calls VoIP | WebRTC signaling table + native plugin (Gradle build) |

## Rebrand checklist
- applicationId: com.flakbat.messenger (flavors full/lite; drop stealth
  Telegram disguise — trademark + honesty).
- App label FLAKBAT, own icon, remove Telegram/exteraGram/Wickedgram
  names/logos from UI; keep "based on exteraGram" attribution in About.
- Remove APP_ID/APP_HASH requirement, MAPS key optional.
- Deep links: flakbat:// + https://flakbat.app (own domain TBD).

## Build attempt
Not attempted: execution-risk check on the downloaded source blocks
running/building it in this environment without explicit user go-ahead,
and full clone+submodules+NDK toolchain were not fetched.
