# OtpRelay

Personal, local-only Android OTP forwarding app (`com.prince.otprelay`).

## What it does

Bank OTP messages arrive on your phone, but a family member you trust is the one
making the payment. OtpRelay reads each new bank OTP on your phone and sends it
by SMS to that one trusted number, so nobody has to call and read the code aloud.

Everything happens on the phone. The app has no internet permission, no account
and no server.

### Example: paying with a parent

A card's OTP messages come to **your** phone, and **Papa** uses that card to pay
online.

Without the app, Papa calls you every time and waits while you find the message
and read out the code. With OtpRelay installed on your phone:

1. Papa pays ₹1,507 on a shopping site.
2. The bank sends the OTP to your phone.
3. OtpRelay sends Papa a short SMS:
   `SBI : 482619 amount : 1507`
4. Papa types the code and the payment goes through. You did not have to touch
   your phone.

You can also set safety limits. Suppose you save a max amount of `5000` and a
limit of `10` automatic sends in 24 hours:

- An OTP for ₹1,507 is sent to Papa automatically.
- An OTP for ₹25,000 is **not** sent. Your phone shows a notification instead.
  You can check with Papa first, then tap **Send to Dad**, or ignore it and
  nothing is sent.
- After 10 automatic sends in 24 hours, every further OTP also waits for your tap.

(The code and amounts above are made-up examples.)

### How it works

```mermaid
flowchart TD
    Bank["Bank sends an OTP SMS to your phone"] --> Sender{"From a sender ID you approved?"}
    Sender -->|No| Ignored["Ignored, nothing is sent"]
    Sender -->|Yes| Code{"New message with one clear 6-digit OTP?"}
    Code -->|No| Ignored
    Code -->|Yes| Limits{"Within your safety limits?"}
    Limits -->|"Yes, or no limits set"| Auto["Sent automatically to the trusted number"]
    Limits -->|No| Held["Held: notification on your phone"]
    Held --> Tap{"You tap Send to Dad within 2 minutes?"}
    Tap -->|Yes| Manual["Sent to the trusted number"]
    Tap -->|No| Expired["Expires, nothing is sent"]
```

The SMS that is sent contains only the bank name, the code and the amount, for
example `SBI : 482619 amount : 1507`. The full bank message is never forwarded.

## Disclaimer

Read this before using the app.

- **Personal project.** OtpRelay is not made, approved or supported by any bank,
  card issuer, mobile carrier or Google.
- **Banks tell you never to share an OTP.** Whoever receives a forwarded OTP can
  approve that payment. Use this only for your own accounts, with one person you
  fully trust. Sharing OTPs may be against your bank's terms; check them yourself.
- **You are responsible.** Any payment approved with a forwarded OTP is your
  responsibility. The software is provided as is, with no warranty of any kind.
  Use it at your own risk.
- **Detection is best effort.** The app can miss an OTP, or fail to read the bank
  or amount. The max-amount limit works only on the amount the app could read.
- **Sender IDs can be faked.** An approved sender ID does not prove that a message
  really came from your bank.
- **The other phone matters too.** Forwarded codes are ordinary SMS. Anyone who can
  read the trusted person's phone or takes over that SIM can see them.
- **Protect your own phone.** The app has no PIN of its own. Anyone holding your
  unlocked phone can change the trusted number or the limits.
- **Install only a build you made yourself from this source.** A copy modified by
  someone else could send your OTPs to a different number.
- **Carrier SMS charges may apply** for every forwarded message.

## Automatic forwarding

When saved **Auto-forward OTPs** is enabled, each newly delivered eligible OTP is
sent directly to the configured trusted number. There is no review popup, Send
button, or per-message confirmation in this flow, unless a saved safety limit
(below) holds that OTP for manual review. Forwarding also runs when the
configuration screen is closed, provided Android delivers the SMS broadcast.

1. Enter the trusted recipient with its international country code.
2. Add the exact approved bank sender IDs or short codes, including prefixes and
   hyphens. Only messages from those saved senders are eligible.
3. Grant **Allow incoming SMS** and **Allow SMS sending** in the configuration
   screen. Set a default SMS SIM in Android settings on multi-SIM phones. If you
   use safety limits, also allow notifications so a held OTP can alert you.
4. Turn on **Auto-forward OTPs** and tap **Save forwarding settings**.
5. To stop future forwarding, turn the switch off and save. SMS already submitted
   to Android cannot be recalled.

The existing saved detection preference now controls automatic forwarding; an
installation with detection already enabled will auto-forward eligible new
arrivals after updating. Fresh installations default to disabled. Unsaved edits
have no effect. Permission grants do not replay earlier messages.

The outgoing SMS uses the existing compact format:
`Example Bank : 482619 amount : 899`. Bank/amount suggestions are best effort;
unknown values use `Bank unknown` and `not provided`. The complete incoming SMS
is not forwarded. Carrier SMS charges may apply.

Amounts are read only when a currency marker (`INR`, `Rs`, `₹`) follows wording
such as `for`, `amount`, `transaction of`, `txn of`, `Trxn. of` (SBI Card),
`payment of` or `purchase of`. A message with several different amounts, or
none, is sent as `not provided`.

## Auto-send safety limits

Card **03 Auto-send safety limits** on the configuration screen holds optional
limits. All are off by default and take effect only after **Save**; they can be
changed or cleared at any time. An empty field means no limit.

- **Max amount to auto-send.** A whole amount, for example `5000`. An OTP whose
  detected amount is above it is not auto-sent. An amount equal to the limit is
  still auto-sent.
- **Ask me when the amount is not detected.** Applies only while a max amount is
  saved. On: an OTP with no readable amount is held. Off: it is auto-sent as
  `amount : not provided`, so the max amount cannot protect against a message
  whose wording the detector does not recognise.
- **Max auto-sends in 24 hours.** For example `10` or `20` (1 to 1000). Once that
  many OTPs have been auto-sent in the last 24 hours, further OTPs are held until
  earlier sends are more than 24 hours old. The window is rolling, not a calendar
  day. The card shows the current count.

A **held** OTP is never sent automatically. It becomes a review candidate:

- A generic notification (no code, amount, sender or recipient) is posted. Tap it,
  unlock if needed, check the dialog and tap **Send to Dad**. If the OtpRelay
  screen is open and unlocked, the dialog opens directly. Android does not let an
  app open a screen from the background, so the notification permission is needed
  to be alerted while another app is in front.
- The held OTP expires two minutes after arrival and exists only in memory. If
  Android stops the app process first, it is lost and must be read from the SMS app.
- Only one OTP is held at a time; a newer held OTP replaces the previous one.
  Automatic sends do not replace a held OTP, and an automatic send still waiting
  for its result does not block the manual send.
- The detection status states why the last OTP was held.

The 24-hour count includes each automatic SMS handed to Android, whether or not
the carrier later reports failure. Attempts blocked before submission (missing
permission, no SIM) and manual **Send to Dad** sends are not counted. If the count
cannot be read while a 24-hour limit is saved, the OTP is held rather than sent.

## Repeated messages and send results

- A newly accepted candidate receives one automatic attempt. Duplicate broadcasts
  are suppressed by a process-local keyed fingerprint of sender, timestamp and
  body. Fingerprints are bounded to 64 entries and ten minutes; they are not
  persisted across process restarts. This is not a cross-restart exactly-once
  guarantee.
- Preparation is serialized so concurrent broadcasts cannot replace a candidate
  before its submission. Distinct OTPs may be submitted while earlier SMS result
  callbacks are pending. At most 64 pending attempts are tracked; pending results
  are never evicted to admit another attempt.
- Missing permission, unavailable/default SIM problems, and platform send failures
  are reported without automatic retries. No queue or persistent backlog is used.
  Result callbacks and permission callbacks never initiate sending.
- The settings screen shows the latest attempt's state. **Sent** means Android's
  SMS sent callback succeeded; recipient delivery is not confirmed. After 60
  seconds without a callback the state becomes **Result unknown**, with no retry.
  Process death loses in-memory status; it cannot establish whether a submitted
  SMS succeeded. Late callbacks may update an unknown result while the process
  retains that attempt.
- No review notification or review activity is launched by an automatic send.
  The review notification and dialog are used only for an OTP held by a saved
  safety limit.

## Detection and privacy

Incoming messages are handled only through system `SMS_RECEIVED` broadcasts.
Both saved detection and `RECEIVE_SMS` permission are required before decoding.
Malformed/mixed-sender multipart messages are rejected. Each source timestamp must
be no more than two minutes old and no more than 30 seconds ahead of device time.
The detector requires an unambiguous standalone six-digit ASCII code grammatically
linked to OTP, one-time password, or verification-code wording. Other lengths and
unusual wording may not match. An approved sender ID is not proof of authenticity.

Detection status distinguishes unapproved senders, unmatched wording, stale
messages, malformed broadcasts, and unavailable processing without storing SMS
content. Android may withhold or delay SMS delivery. This app cannot forward a
message it does not receive and does not read the inbox or scrape notifications.

Codes and incoming message bodies are transient. No payload is logged, saved to
DataStore, or copied to the clipboard. Preferences contain only the trusted
recipient, approved sender list, enable switch and the optional safety limits. A
separate local file holds only the times of automatic sends in the last 24 hours
(at most 1000), used for the 24-hour limit; it never contains a code, amount,
sender or recipient. Backup/device transfer are disabled. There is no network permission, analytics, SMS-history access, background
polling, persistent work queue, or external server. Android/carriers handle the
outgoing SMS and Android may retain it in the system sent-message store.

**Manual verification history** remains a separate local notes feature. Receiving
or forwarding an OTP never adds a record. Notes are not proof of payment or SMS
delivery.

## Build and verification

Kotlin/Compose, Material 3, min SDK 26, compile SDK 37.2, target SDK 37.
The pinned toolchain uses JDK 17, Gradle 9.6.0 and Android Gradle Plugin 9.4.1.
Open the repository root in Android Studio; `local.properties` must point to your
Android SDK. This workspace has an ignored toolchain under `.tooling/`.

```powershell
$env:JAVA_HOME = "$PWD\.tooling\java\jdk-17.0.20.1+1"
$env:GRADLE_USER_HOME = "$PWD\.tooling\gradle-home"
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --console=plain
```

APK: `app/build/outputs/apk/debug/app-debug.apk`.
Lint: `app/build/reports/lint-results-debug.html`.

Host tests cover configuration, parsing, freshness, duplicate suppression, send
results, automatic-forward authorization, consecutive OTPs with pending callbacks,
capacity without evicting pending results, the safety-limit decision, the 24-hour
ledger, and the separate held/automatic candidate slots. The wiring between the
SMS receiver, the limits and the review notification runs only on a device and is
not covered by host tests. Real device receiving/sending and
visual layout still require device verification; use synthetic messages and a
recipient you control.

See [device checks](docs/PHYSICAL_DEVICE_TESTS.md) and the
[debug APK guide](docs/DEBUG_APK.md). The older [audit](docs/AUDIT.md) describes the
previous manual-review flow and is not an audit of automatic forwarding.
