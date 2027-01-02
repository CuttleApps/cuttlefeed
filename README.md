<a href="https://cuttleapps.github.io/"><picture>
  <source media="(prefers-color-scheme: dark)" srcset="https://raw.githubusercontent.com/CuttleApps/cuttleapps.github.io/main/assets/readme/cuttlefeed-dark.svg">
  <img src="https://raw.githubusercontent.com/CuttleApps/cuttleapps.github.io/main/assets/readme/cuttlefeed.svg" alt="CuttleFeed" width="100%">
</picture></a>

CuttleFeed is an Android app for Bluesky, Twitter (X), RSS feeds, podcasts and Lemmy. It's one of the
[Cuttle Apps](https://cuttleapps.github.io), and it used to be called Butterflyfish, and Blobfish before that.

<p>
  <img src="https://raw.githubusercontent.com/CuttleApps/cuttleapps.github.io/main/shots/butterflyfish-feeds.webp" alt="Bluesky feeds to pin" width="32%">
  <img src="https://raw.githubusercontent.com/CuttleApps/cuttleapps.github.io/main/shots/butterflyfish-article.webp" alt="An article from an RSS feed" width="32%">
  <img src="https://raw.githubusercontent.com/CuttleApps/cuttleapps.github.io/main/shots/butterflyfish-rss.webp" alt="A list of articles in the dark theme" width="32%">
</p>

## Install

Download `CuttleFeed.apk` from the [latest release](../../releases/latest) and open it on your phone. You need Android 8 or newer.

You can also get it through [Obtainium](https://obtainium.imranr.dev):

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.shoalapps.blobfish%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FCuttleApps%2Fcuttlefeed%22%2C%22author%22%3A%22Cuttle%20Apps%22%2C%22name%22%3A%22CuttleFeed%22%2C%22additionalSettings%22%3A%22%7B%5C%22verifyLatestTag%5C%22%3Atrue%2C%5C%22fallbackToOlderReleases%5C%22%3Atrue%2C%5C%22filterReleaseTitlesByRegEx%5C%22%3A%5C%22build%20%5C%5C%5C%5Cd%2B%24%5C%22%2C%5C%22apkFilterRegEx%5C%22%3A%5C%22%5ECuttleFeed%5C%5C%5C%5C.apk%24%5C%22%2C%5C%22autoApkFilterByArch%5C%22%3Afalse%2C%5C%22versionExtractionRegEx%5C%22%3A%5C%22build-%28%5C%5C%5C%5Cd%2B%29%5C%22%2C%5C%22matchGroupToUse%5C%22%3A%5C%220.1.%241%5C%22%7D%22%7D"><img src="https://raw.githubusercontent.com/CuttleApps/cuttleapps.github.io/main/assets/readme/obtainium.png" alt="Get CuttleFeed on Obtainium" height="48"></a>

The app checks for a new version once a day. [Cuttle Apps](https://github.com/CuttleApps/cuttleapps) can install updates for you.

## What it does

Home can show everything together, newest first, or one source at a time.

### Bluesky

- Sign in on Bluesky's own page, or look at Discover, profiles and threads without an account
- Post threads, up to 10 pictures with alt text, videos and link previews, and share into the app from others
- Drafts are kept for each account and reply
- See what an edited post said before
- Starter packs: see who is in one and follow everyone in one go
- Direct messages, lists, saved posts, pinned feeds, search filters, and blocking and muting
- Hidden follows let you read someone's public posts without following them. The list stays on your phone

### RSS and podcasts

- Add a website and the app looks for its RSS, Atom or JSON feed. Lists can be imported and exported as OPML
- It can fetch the whole article when a feed only gives the start, and search saved articles offline
- Podcasts play with the screen off, with a queue, speeds, a sleep timer and downloads

### Lemmy

- Browse any server without an account, or sign in to post, vote, save, reply and report
- Replies to you show in Notifications

### Twitter (X)

- For you and Following on Home, search, notifications, profiles and threads, in the same screens as Bluesky's
- Like, repost, follow and write posts. Replies, pictures and polls have to be sent on Twitter itself for now
- Several accounts, signed in on Twitter's own page

X has no public API for this, so the app reads what X's website sends it. It can break when X changes something.

### Everything else

- Videos play at the sharpest size your screen can show, and the next one loads ahead
- Videos also play on a Google Cast or AirPlay TV on the same Wi-Fi
- Several accounts, a pitch black theme, a post text size, and code blocks with syntax highlighting
- A moderation setting to show only posts labelled NSFW, which keeps your other moderation rules

## Privacy

The app has no servers of its own. It connects to Bluesky and your data server, X if you sign in there, the sites
whose feeds you add, websites you link to while writing a post, the Lemmy server you choose, and Apple's podcast directory if you search for a podcast. It also asks GitHub for updates once a day.
Your sign-ins, feeds and articles stay on your phone.

## Keeping up with Bluesky and X

A workflow checks Bluesky's published schemas every six hours, tests the app against changes and takes them if they pass. New screens
still have to be built by hand. Posts with something the app doesn't know stay readable and get an "Open on Bluesky" link. What's covered is in the
[feature tracker](compat/FEATURES.md) and the [schema report](compat/bluesky/REPORT.md). A daily check looks for changes to X and
lists them in one issue.

## Releases

Every push to `main` builds a signed release. Put changes people would notice in `app/src/main/assets/whats-new.json`.
`ci/release_notes.py` copies them to GitHub, or lists the commits if the file hasn't changed.

## Languages

The app follows Android's language, or you can pick one in Settings. Most translations were done by machine and some
are incomplete, so missing phrases show in British English. Corrections are welcome: see [tools/README.md](tools/README.md).

## AI disclosure

This app was mostly made by AI. Claude, from Anthropic, wrote most of the code, the tests, the release notes and
this README, and drew the icon. By 28 December 2026 it was credited on 34 of the 34 changes in this repository, not
counting automatic updates. Many of the translations are by machine too.

[calamityCocoa](https://github.com/calamityCocoa) decides what the app should do. Each release is tested
automatically on an emulator first, but nobody has read every line of the code, and some features haven't been
tried on a real phone. If something looks wrong, please [open an issue](../../issues).
The app has no AI features and doesn't send anything to an AI company.

## Privacy, licence and support

There are no ads and no tracking. Error reports are off unless you agree to send them. The
[privacy policy](https://cuttleapps.github.io/privacy.html) lists everything the app connects to.

CuttleFeed is free software under the GNU General Public License, version 3 or later. See [LICENSE](LICENSE).
The Android package keeps its first name so that updates still install.

CuttleFeed is not affiliated with, endorsed by or sponsored by Bluesky Social PBC.

If you'd like to give something, there's a [Liberapay page](https://liberapay.com/CuttleApps). It doesn't unlock anything.
