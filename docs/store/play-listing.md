# Google Play Store listing — Match Cut

Draft listing content for the Play launch (MCG-174, epic MCG-168). Voice and visuals
follow the Splice brand (vermilion palette, editorial/periodical aesthetic — MCG-178)
and reuse the [matchcutgame.app](https://matchcutgame.app) landing voice.

> **Name assumption:** the product is **Match Cut** (domain `matchcutgame.app`, Jira
> "Match Cut Game"); "Splice" is the visual brand/design identity, not the app name.
> Store title below is "Match Cut". Change here first if that's wrong — the title is
> hard to alter once published.

## Text copy

**App name** (≤30 chars)

```
Match Cut
```

**Short description** (≤80 chars) — 64

```
A new film quiz every week — and the reason behind every answer.
```

**Full description** (≤4000 chars) — Splice voice, no pricing language

```
Match Cut is a weekly film quiz for people who love how movies are made.

Every week, ten new questions. Hand-written, one at a time — no trivia dumped from a
database, no endless feed. You read, you choose, and the page turns.

What sets Match Cut apart is the why. Behind every answer is a short, written
explanation — the reason it's right, not just the fact that it is. Miss one and you
still walk away knowing something. Get it right and you'll often learn why anyway.

There's no buzzer and no timer breathing down your neck. Ten questions, taken at your
own pace, the way you'd read a good column. When you finish, your run is locked for the
week — one shot, like everyone else.

Keep your streak alive week after week, and see where you land on the standings against
everyone playing this week's set. Last week's placement carries over, so there's always
a number to beat.

The archive holds the weeks you've played, ready to revisit.

Match Cut is made by hand, by people who care about film — the questions are the
product. A new set lands every week. Android first.

Pull up a seat. The lights are going down.
```

## Categorisation & contacts

| Field | Value |
|---|---|
| App type | Game |
| Category | Trivia |
| Tags | film, movies, cinema, quiz, trivia, weekly |
| Contact email | _(owner — a monitored support address)_ |
| Website | https://matchcutgame.app |
| Privacy policy URL | https://matchcutgame.app/privacy — ✅ **live** (deployed 2026-06-26; source [`privacy-policy.md`](privacy-policy.md)) |

## Graphic assets

| Asset | Spec | Status |
|---|---|---|
| App icon | 512×512 PNG | ✅ `docs/store/playstore-icon-512.png` |
| Feature graphic | 1024×500 PNG/JPG | ✅ `docs/store/feature-graphic.png` (Splice wordmark + tagline, 24-bit, no alpha) |
| Phone screenshots | ≥2 | ✅ `docs/store/screenshots/01–04` (captured from the release build) |
| 7"/10" tablet shots | optional | ☐ skip for Android-first v1 |

Screenshots in `docs/store/screenshots/` — captured from the MCG-166 (Splice vermilion)
release build on a 1080×2400 phone emulator:

1. `01-home.png` — the "This Week" periodical masthead (wordmark + vermilion splice bar,
   issue line "NO. 26 · SCREEN-ADAPTATIONS", "Begin this week").
2. `02-play.png` — a question mid-run (`Q1 / 10`), lettered text options, an answer
   selected.
3. `03-reveal.png` — the "lit page": green `CORRECT` verdict plate cutting to the paper
   `Why it's …` page with the authored explanation + source.
4. `04-standings.png` — the weekly leaderboard: ranked players with scores, the
   player's own row highlighted (vermilion rule + "YOU"). Uses representative sample
   player names for the store shot, not live user data.

> **Ratio note:** these are 1080×2400 (20:9). Play's max screenshot ratio is 2:1, so if
> the Console rejects them, crop the status/navigation bars to 1080×2160. The captures
> are from the **unmerged MCG-166 branch** — once that design merges to `main`, the
> shipping build matches these shots (the current `main`/MCG-172 AAB is the older
> tungsten UI).

Original capture intent (for re-shoots):

1. **Home** — the "This Week" periodical masthead (wordmark, issue line, Begin).
2. **Play** — a question mid-run (`Q3 / 10`), text-only options.
3. **Reveal** — the "lit page": a `Why it's …` headline with the authored explanation,
   `CORRECT · STREAK n`.
4. **Standings** — the weekly leaderboard with handles + ranks.

## Data safety form (draft — verify against the live submit payload)

The app talks to the Match Cut backend (EU) only to score runs and power the weekly
standings. Identity is a pseudonymous, device-generated keypair plus a chosen handle —
**no account, email, phone, or sign-in.**

| Question | Answer |
|---|---|
| Does the app collect or share user data? | Yes (collects; see below) |
| **Name / handle** | Collected. A user-chosen display name (≤20 chars, server-moderated). **Shown to other users** in the standings. |
| **App activity (gameplay)** | Collected. Quiz answers and scores, submitted to compute rank. |
| **Device/other IDs** | Collected. A device-generated public key acts as the pseudonymous play identity. |
| Location / contacts / financial / messages / photos / files | None collected. |
| Advertising ID | Not used. |
| Data encrypted in transit | Yes (HTTPS). |
| Can users request deletion? | _(confirm — handle/scores tied to the device key; document the path or a contact route)_ |
| Purpose of collection | App functionality (leaderboard/standings) + integrity/anti-cheat (anomaly detection). Not for ads. |

## Content rating questionnaire (draft answers)

A text-only film quiz; no violence, sexual content, profanity, controlled substances,
or gambling.

- Violence / sexual / profanity / drugs / gambling: **None**.
- User-to-user interaction: **Yes, limited** — players see other players' chosen handles
  on the standings (handles are server-moderated). No chat, no shared media.
- User-generated content shared publicly: only the moderated handle.
- Digital purchases: **None**.

Expected outcome: **Everyone / PEGI 3** (confirm via the Console questionnaire).

## Pre-submit checklist

- [ ] Feature graphic produced (1024×500, Splice brand).
- [ ] 4 phone screenshots captured from the release build.
- [ ] Privacy policy live at the URL above.
- [ ] Monitored contact email set.
- [ ] Data safety answers confirmed against the actual submit payload + deletion path.
- [ ] Content rating questionnaire completed in the Console.
- [ ] Copy pasted into the Console listing (title / short / full).
