# Soundsphere for desktop: plan

Date: 2027-01-01
Status: Stages 1, 3, 4 and 5 done. Stage 6 (beta installers) started, version 1.0.1.
Why: the owner chose to build the PC app from Metrolist 14.2.1 and move Android over later.

Changelog:
- 2026-12-31: first version.
- 2026-12-31: stage 1 done; name, logo, own data folder and update address in place; crash reporting and the donation pop-up removed. Added what is left of stage 2 and the mascot, at the owner's request.
- 2026-12-31: removed what the Android app had already dropped: Discord, donation buttons, and GitHub and license links. Listed them below.
- 2026-12-31: stage 3 built: the Soundsphere account beside the YouTube sign-in. Wrote down which Metrolist names stay in the code and why.
- 2026-12-31: stage 4 built: likes, playlists, followed artists and history sync with the Soundsphere account. The code is in a private GitHub project.
- 2026-12-31: stage 5, first half: Listen Together on our server with skip votes, Blend, and our invite links.
- 2026-12-31: stage 5 finished: playlists made with AI, and new releases of followed artists on Home.
- 2026-12-31: the phone's Earthy colors and Hanken Grotesk font are now the default look.
- 2026-12-31: version 1.0.0. Added `.github/workflows/soundsphere-beta.yml`, which builds the Windows installer and the Linux AppImage. It is started by hand.
- 2027-01-01: the phone's mascot stands on the player bar and dances to the beat.
- 2027-01-01: made ready to be public, with the owner's approval. Removed Metrolist's donation file and the seven workflows that start by themselves (they need its paid runners and secrets, or react to strangers). Issue forms and security reports now point to us.
- 2027-01-01: version 1.0.1. Animated welcome at every start and beside an optional sign-in on the first one; Blend notifications. Took eight fixes from Metrolist's main branch early, because beta users need them. Metrolist's fix for lost sign-ins on Windows (`db179b83b`) waits for its next release: it changes how passwords are stored and needs a Windows PC to test.

## The idea

This project holds the PC app. The current Android app stays in its own project and gets important fixes only. When the PC app is stable, Android moves here too and the old project is retired. No iPhone app. Premium stays off.

Accounts, playlists and likes live on the Soundsphere server, so both apps share them from the start.

## Stages

Each stage ends with something that can be tried.

| Stage | What | Done when |
| --- | --- | --- |
| 1. Build and play | Build Metrolist's PC app unchanged | It opens and plays a song on Linux |
| 2. Our name and look | Name, icon, colors, font, app ID, data folder, update address, invite links; remove Metrolist's crash reporting | No Metrolist name in the app except the credits, and it can be installed next to Metrolist |
| 3. Account | Sign up, confirm code, sign in, reset password, stay signed in | The same account works on phone and PC |
| 4. Sync | Likes, playlists, followed artists, history | A change on one device shows on the other, also after being offline |
| 5. Together | Listen Together on our server, Blend, share links, AI Curator, new releases | A phone and a PC share a room and a Blend |
| 6. First beta | Windows and Linux installers built on GitHub, beta note, update check | People can download it |
| 7. Android moves here | Bring the phone app over with its data | An update keeps downloads, playlists, history and sign-in |

**Look:** our colors are in `shared/.../com/soundsphere/shared/ui/EarthyColors.kt` and the font is in `desktopApp/src/jvmMain/resources/fonts`. On Windows, the system's accent color is used instead while Material You is on.

**Accounts:** the app already signs in to YouTube accounts and switches between channels. The Soundsphere account in stage 3 is a second, separate sign-in beside it, as on the phone.

**How stage 3 works:** the code is in `shared/.../com/soundsphere/shared/account` and `desktopApp/.../com/soundsphere/desktop/account`. It uses the same server and backup address as the phone. The sign-in is kept in the system's password store and is left out of backups. It is checked at start and every 6 hours, and renewed when it is a day old. Only a clear refusal from the server signs someone out; being offline does not. To test against another server, start the app with `JAVA_TOOL_OPTIONS=-Dsoundsphere.apiUrl=http://...`.

**How stage 4 works:** the code is in `shared/.../com/soundsphere/shared/sync`. After each sync the PC remembers what it and the server agreed on, in `soundsphere-sync.json` beside the music database. Something agreed on that is missing on one side was removed there; anything else that is on one side only is new. This also covers changes made offline. It syncs at start, a few seconds after a change here, and every 15 minutes to pick up changes from the phone.

- The first sync after signing in only adds; it never removes. The same goes for the first one after a backup is restored.
- If a list with more than 10 items is suddenly empty, that is treated as a fault and nothing is removed.
- YouTube's own sync also changes likes and followed artists. Only what someone does in the app is sent, so YouTube can't change the Soundsphere account.
- Not synced: song order inside playlists, playlist covers made here, files on this computer, uploads, and playlists that live on YouTube.
- The server allows 300 changes an hour, so a large first upload of likes takes several hours. It continues by itself.
- Signing in with a different Soundsphere account adds the music on this computer to that account.

**How Listen Together works:** it uses `wss://listen.soundsphere.name.ng/ws`, like the phone. Metrolist's server stays as a second choice and has no skip votes. Our two extra messages are in `listenTogetherProto/src/main/proto`, because `metroproto` belongs to Metrolist. When the PC hosts, it skips once enough guests voted.

**How Blend works:** the code is in `shared/.../com/soundsphere/shared/sync/Blends.kt` and `desktopApp/.../com/soundsphere/desktop/blend`. A Blend is a synced playlist with members. Who added which song is kept in the sync file, not in the music database.

- While a Blend is open, it syncs every minute. Otherwise it follows the normal 15 minutes.
- Deleting someone else's Blend leaves it. Deleting your own removes it for everyone, as on the phone.
- Only the owner can invite, because the server gives the link to the owner only.
- `https` links open the website, which opens the app through `soundsphere://`. The installed launcher must list `x-scheme-handler/soundsphere`. Links can also be pasted in the search box.

**How the welcome works:** the code is in `desktopApp/.../com/soundsphere/desktop/welcome`. `StartSplash` covers the window until Home has loaded, for 1.5 to 4 seconds; a click takes it away. It doesn't show when the window opens from the tray. `FirstStart` puts the same animation beside the sign-in and Metrolist's setup steps.

**How notifications work:** the code is in `desktopApp/.../com/soundsphere/desktop/notifications`. They load at start and every 15 minutes, and opening the list marks them as read on the server, so the phone's dot goes too.

## Removed, to match the Android app

| Removed | Note |
| --- | --- |
| Sentry crash reporting | Crash logs stay on the computer |
| Discord status and sign-in | Dropped from Android in August 2026. Shared Discord code is still in `shared/` because Metrolist's phone apps in this project use it; the PC app never opens or starts it. It goes in stage 7 |
| Donation pop-up and sponsor buttons | They paid Metrolist's developers |
| GitHub, license, Discord and Telegram links in About | Replaced by our WhatsApp feedback group. The license text and the credits stay |

The source must still be offered where the app is downloaded (GPL-3.0). The app announces new beta releases, but on Windows it installs only stable ones by itself; betas are downloaded by hand.

## The mascot (done 2027-01-01)

Same drawing and beat finder as on the phone, in `com.soundsphere.shared.mascot`. `AudioRenderer` hands its sound to
`SongBeat`, which works only while the mascot is on screen. It can be turned off in Settings, Appearance.

On a PC every new picture redraws the whole window, so it draws about 20 times a second while dancing and 6 while
asleep. Measured without a graphics card: 29% of one core dancing, 8% with the mascot off.

## What moves from the Android app

| Part | Lines | Work |
| --- | --- | --- |
| Accounts: `AuthService`, `AuthRepository`, `AuthViewModel` | 773 | Swap Android storage for safe storage on the PC |
| Server address and backup: `BackendEndpoint` | 55 | Nearly as is |
| Sync calls: `SyncService` | 861 | Nearly as is |
| Sync logic: `SyncRepository` | 1,342 | Connect to this project's database; the biggest piece |
| Blend: service, repository, create and invite screens | 809 | Logic nearly as is; screens adapted to a wide window |
| Release matching: `ReleaseMatcher` | 52 | Nearly as is |

Shared logic goes in `shared/src/commonMain`, so stage 7 can use it on Android as well.

## Where it plugs in

- Name and packaging: `desktopApp/build.gradle.kts`, `desktopApp/packaging-launchers.gradle.kts`
- Colors: `desktopApp/.../desktop/ui/theme/Theme.kt` and `shared/.../ui/theme`
- Listen Together server: `ListenTogetherManager.DEFAULT_SERVER_URL`, now a Metrolist server; ours is `listen.soundsphere.name.ng`
- Invite and share links: `shared/.../utils/ShareUrls.kt`, `ListenTogetherInvitation.kt`, `YouTubeUrlParsing.kt`
- Updates: `DesktopUpdateManager.kt` and `shared/.../update/LatestRelease.kt`, now ours (`Hud-sonn/soundsphere-desktop`, which must exist before stage 6)

## Metrolist names that stay

- Package names (`com.metrolist.*`, about 1,550 files) and names such as `MetrolistIcons`. Renaming them would make every new Metrolist version clash in nearly every file. Users never see them. Our own new code goes in `com.soundsphere.*`.
- The database file `metrolist.db` and hidden labels used in saved data and between devices. Changing them would lose data or break connections.
- `metrolist.cc` links, which the app still opens.
- The credits and license lines, which the GPL-3.0 license requires.

They can be renamed in one go if the project ever stops taking Metrolist's updates.

## Rules

- Soundsphere's sign-in token goes only to the Soundsphere server, never straight to Supabase.
- Limits are enforced by the server, not the app.
- Keep the GPL-3.0 license and credit Metrolist. The source must be public when the app is given to people.
- Take new Metrolist versions as whole releases, not day by day.

## Risks

- **Listen Together:** check that Metrolist's newer message format works with our server before stage 5.
- **Windows:** this computer runs Linux, so Windows is built on GitHub and needs a person with a Windows PC to try it.
- **Moving Android (stage 7):** the phone database has a different layout. Test on copies of real data first.
- **YouTube changes:** the PC app already has SABR, the newer way YouTube sends music; the Android app doesn't until stage 7.
