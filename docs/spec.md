# Android Glider Logbook: Specification

Oct 18, 2026 · @Peter

## Purpose and scope

This is a personal glider flight log for Android that records what was flown, where, when and for how long. Data lives on the device, is exportable in open formats, and must stay responsive with 10,000 flights.

**In scope**

- Form-based flight entry, manual or pre-filled from an IGC file.
- User-maintained airfield, glider and club records, and a pilot profile (name and licence or membership numbers).
- Flexible filtering, personal totals by role, and an aircraft-logbook calculator.
- CSV export and import, and full backup and restore as one zip file (a JSON file and the images).
- Optional witness sign-off: a witness confirms flights with a name, an optional number and a photo, and later edits to a signed field show (added 2026-10-23).
- Logbook endorsements: a free-text type, a date and an optional picture of the paper page, which a witness can sign (added 2026-11-04; design in `docs/Endorsements.md`).

**Out of scope**

- Computed aircraft airframe hours or launch counts. A personal log can't know them for club, loaned or syndicate gliders. The glider record holds only the last total the pilot wrote in the aircraft logbook, as a calculator default.
- iOS, SQLite-file backups, and any Auto Backup configuration (left at the Android default).
- Required launch and landing times. A flight records its date and duration. Launch and landing times, the landing place and the release height are optional fields behind three Settings that are off by default.

## Platform and stack

The app is Android-only: native Kotlin with Jetpack Compose and a Room (SQLite) database. A full Kotlin Multiplatform project is rejected because of its extra build and learning cost.

- **Port-friendly choices that cost nothing:** Room, which is itself multiplatform-capable since 2.7.0, and Compose, which Compose Multiplatform builds on.
- **Core logic in its own package:** The IGC parser, duration arithmetic and CSV and JSON handling use no `android.*` imports, so they are testable on a plain JVM.
- **HTTP behind one interface:** There are only a few calls (WeGlide, later OGN), so use whichever client is familiar.
- **Performance:** Indexes on date, airfield, glider and `log_no`, with filtering, sorting and totals done in SQL, and a paged list. 10,000 rows is small for SQLite.
- **Data portability:** A documented, versioned JSON schema is the main aid to anyone porting to iOS later.

## Data model

The model is normalised: flights refer to gliders, airfields and clubs by ID, and every record has a UUID and an `updated_at`.

| Table | Fields | Rules |
| --- | --- | --- |
| Flight | log\_no, date, duration\_minutes, glider, airfield, club, launch\_type, role, pic\_name, p2\_name, notes, source, import\_batch\_id, plus optional launch\_time, landing\_time, landing\_airfield, landing\_place and release\_height | `log_no` is required, unique and positive. `date` is the local flight date. Duration is whole minutes. Role is one of PIC, STUDENT, INSTRUCTOR, COACH, MUTUAL\_PIC, MUTUAL. Launch type is mandatory. Club is stored whenever the airfield has at least one club. The optional fields appear in the form only when their Settings are on. Times are local 24-hour HH:MM, and a landing time must be after the launch time. A landing airfield and a landing place are never both set, and neither set means the same place as departure. The release height is a whole number, 0 to 99999, with no unit. The pic\_name is required, non-blank text. The p2\_name is optional text, kept only for the roles where the pilot commands with someone else aboard (see Names on a flight). |
| Glider | registration, type, weglide\_aircraft\_id, logbook\_total\_minutes, logbook\_total\_flights, logbook\_total\_date, incomplete, archived | Registration is required and unique, stored as written; matching ignores case, spaces and hyphens, and no format is enforced (`?` and `B4` exist). Type is free text, as the paper logbook shows it. The WeGlide aircraft ID is set per glider by the pilot from WeGlide's aircraft list, and WeGlide upload is blocked until it is set. Choosing an entry also replaces the type with WeGlide's name; with no pick, the original type stays. No make or class. The logbook total fields hold only the last total the pilot wrote in the aircraft logbook, as a default for the calculator, never a computed airframe total. |
| Airfield | name, code, latitude, longitude, match radius, default club, default launch type, incomplete, archived | Name is required and unique ignoring case. Code is optional, usually the ICAO code, and unique ignoring case when given (added 2026-11-10 for OGN import). Coordinates are optional but needed for IGC matching. The match radius has a default and can be set per airfield. The default club, if set, is one of the airfield's own clubs, and both defaults only pre-fill the flight form. |
| Club, airfield-club link | club name; airfield and club IDs | Many-to-many, because an airfield can host several clubs and a pilot can fly with several at one field. |
| Launch type | name | Seeded with Aero, Winch, Self and Auto, and extendable. CSV values must match a name. |
| Opening balance | role bucket, as-of date, minutes, flights | One per role, entered once from the last paper page. |
| Witness sign-off | witness name, optional number, signing time, photo, photo hash, seal version, consent; and on each witnessed flight the sign-off and its seal | One sign-off covers a batch of flights, or one endorsement, each with its own seal. The name and photo are required when signing; the photo can be removed later and its hash kept. See Witness sign-off. |
| Endorsement | type, date, image, image hash, and the sign-off and seal when witnessed | Type is required free text; date is the date on the page. The image is optional, a JPEG of at most 1 MB kept in its own table. See Logbook endorsements. |

Deleted records are kept as tombstones so a Merge respects deletions, and the unique index on `log_no` ignores them. Non-secret settings are part of the backup. WeGlide credentials live in encrypted storage and are never exported.

## Flight entry, roles and log numbers

The flight form has dropdowns for glider, airfield and launch type, a role choice, a duration and notes. Every flight lands in exactly one role bucket, so Combined is the sum of all six.

- **Role:** PIC, or Dual with a second choice of Student, Instructor, Coach, Mutual-PIC or Mutual-P2 (Mutual until 2026-12-29).
- **Duration:** typed as digits on a numeric keyboard, the last two being minutes, so 51 is 0:51 and 324 is 3:24. H:MM with a colon is also accepted. Overflow is accepted (175, or 1:75, becomes 2:15), the field shows the result as it is typed (for example "= 3:24"), and the value is stored as whole minutes.
- **Club:** the dropdown appears only when the chosen airfield has more than one club, starting at the airfield's default club if one is set. With exactly one, it is set silently.
- **Launch type:** choosing an airfield fills the launch type with the airfield's default launch type, unless the pilot has already picked one. Editing an existing flight never changes its launch type this way.
- **Dropdowns:** glider rows read like `FQM, Hornet`, because several types repeat and only the registration tells them apart.
- **Adding from the form:** the glider and airfield dropdowns start with New glider and New airfield. New glider asks for the registration and type, and New airfield for the name only. The record is saved and selected without leaving the form, and an airfield created this way is incomplete until its coordinates are added.
- **Default glider (added 2026-10-25, built, no automated tests, checked on the phone 2026-10-27):** a "Default for new flights" check box on the glider screen. At most one glider is the default: ticking it on one glider clears it from any other, and archiving or deleting that glider clears it too. A new flight entered by hand starts with the default glider, which the pilot can change. An IGC import keeps its own glider matching, and when nothing matches it leaves the glider for the pilot to choose rather than using the default, because the logger may have flown in another glider. CSV import and editing an existing flight never use it. The Gliders list shows a Default badge on that glider. Stored as the setting `default_glider_id` and backed up. From TestNotes, 2026-10-25.
- **Default airfield (added 2026-10-25, built, no automated tests, checked on the phone 2026-10-27):** the same check box on the airfield screen, with the same rules: one airfield at most, cleared by archiving, a Default badge in the Airfields list, and used only for a new flight entered by hand, never by IGC or CSV import. The airfield then brings its own default club (or its only club) and default launch type, so a new flight opens with glider, airfield, club and launch type filled in. Stored as the setting `default_airfield_id` and backed up.
**Names on a flight (pilot in command and P2)**

Every flight records who was pilot in command, as required text, and, when the logbook's owner commands with someone else aboard, that person as P2 (P2 and the split of Mutual added 2026-12-29, pilot's decision; built on the `P2` branch, not yet tried on the phone). The owner is always aboard, so is never the P2 the app asks for.

| Choice | Stored role | Pilot in command | P2 |
| --- | --- | --- | --- |
| PIC | PIC | the owner | none |
| Student | STUDENT | picked (the instructor) | none |
| Instructor | INSTRUCTOR | the owner | picked (the student) |
| Coach | COACH | the owner, never the coachee | picked (the coachee) |
| Mutual-PIC | MUTUAL\_PIC (new) | the owner | picked |
| Mutual-P2 | MUTUAL (the name kept from before) | picked | none |

- **The owner commands** (PIC, Instructor, Coach, Mutual-PIC): the pilot in command is the name from the pilot profile, filled in and read-only. It can be typed when the profile has no name, or when an older flight holds another name.
- **Someone else commands** (Student, Mutual-P2): the field starts blank, and another person's name must be entered before the flight can be saved. The owner's own name is refused.
- **P2:** the field shows only for Instructor, Coach and Mutual-PIC. A blank P2, or the owner's own name, gives a warning that does not stop the flight being saved.
- **Picking a name:** both fields take typed text or a pick from the names used before as pilot in command or P2 on live flights, leaving out the owner. Names on flights dated in the past 90 days come first, then a thin divider and all the others, each group in alphabetical order. Typing narrows both groups. Spellings that differ only in capitals or spaces are listed once, as last used.
- **Matching the owner:** names are compared with the profile name ignoring case and extra spaces. With no profile name nothing is compared.
- **Changing the role:** moving between a role the owner commands and one that someone else commands clears the picked name, and fills the profile name when the owner now commands. Moving between two roles of the same kind keeps the names. P2 is cleared when the new role has none.
- **No profile name yet:** the field is blank and the name is typed on each flight. The app never offers to save it to the profile.
- **Older flights:** flights logged as Mutual before 2026-12-29 all count as Mutual-P2. The pilot changes by hand those they commanded, and splits the Mutual opening balance.
- **History:** the name is copied onto the flight when it is saved, so later changes to the profile do not alter past flights.

**Optional fields**

Three Settings, all off by default, add optional fields to the flight form. Turning one off hides its fields and keeps any data already entered, and no Setting makes its fields required.

- **Record landing place:** a Landing place choice that defaults to Same as departure, with an airfield dropdown and an Other place text box for outlandings. Regulators such as EASA and the FAA expect a pilot's logbook to show where each flight ended.
- **Record launch and landing times:** two local 24-hour time fields, typed as three or four digits on a numeric keyboard (905 is 09:05, 1305 is 13:05) or as H:MM, and stored as HH:MM. When both are entered, the duration is pre-filled from them and can still be edited, and the form warns if the two disagree by more than a minute.
- **Record release height (added 2026-12-04 as launch height in feet; renamed and made unitless 2026-12-07, pilot's decisions):** one Release height field, the height at which the glider released (the tow release for an aerotow, the top of the climb for a winch launch). It has no unit and no reference: the pilot picks one unit (feet or metres) and one reference (AGL or AMSL) and keeps to them, and the app never converts or labels the number. The Setting's hint says "Adds release height to records. Use one unit and one reference (AGL or AMSL) throughout." Typed as digits on a numeric keyboard, for example 1000, 2000 or 2500; a sixth digit is not accepted, so the range is 0 to 99999, and 0 is allowed (an aborted launch, for example). There are no warnings. Shown for every launch type, and kept when the launch type changes. Stored as typed. IGC and OGN imports leave it blank. It is a filter field (Release height, at least / at most, while the Setting is on), it is printed after the launch type in the logbook PDF, and it is not signed by a witness.

**Log numbers**

- `log_no` is one continuous sequence matching the paper logbook, required and never blank.
- The form pre-fills the highest existing number plus one, read with an indexed `MAX` query, never from a stored counter. The first ever flight pre-fills 1 and the pilot types the real number once.
- Duplicates are blocked with a message naming the flight that holds the number. Deleting the highest-numbered flight frees its number.
- To swap or correct numbers, give one flight the next free higher number, fix the other, then renumber the first.

## Pilot profile

The pilot's name and identifying numbers are recorded once, in Settings, and are saved in the JSON backup. The name is the default pilot in command on new flights. The profile changes only when the pilot edits it deliberately in Settings. No flight entry, import, Merge, upload or other process alters it, and only a Restore into an empty install loads it from a backup.

- **Name:** free text.
- **Date of birth (added 2026-12-08, pilot's decision; built on the `pilot-dob` branch, not yet tried on the phone):** optional, picked with the date picker and cleared with ✕, because GFA requires a pilot logbook to show it. It is stored with the profile, backed up and restored with it, and printed in the PDF header's pilot line after the name, as "DOB 2 Jan 1960" (the medium date style, so day and month cannot be confused). It is also the starting value when the WeGlide account is entered for the first time (see Kept apart from WeGlide).
- **Identifiers:** any number of label and value pairs, for example Licence number, Membership number or ARN. Labels are free text with a few suggestions, so the app is not tied to one country's scheme.
- **Kept apart from WeGlide:** the WeGlide ID and date of birth stay in encrypted storage, are not part of the profile, and are never exported. When no WeGlide account is saved yet, the form starts with the profile's date of birth, which the pilot can change, for example to give WeGlide a different date for privacy. After that the two are never linked: changing one does not change the other, and an account already saved keeps its own date (pilot's decision, 2026-12-08).
- **Privacy:** the profile stays on the device and is written only to the pilot's own backups. It is not sent anywhere.

## Screens, filters and totals

The home screen offers New flight, From IGC, From logger, Upload to WeGlide and the aircraft logbook calculator immediately, and navigation covers Flights, Totals, Airfields and Gliders, with Settings behind a top-bar icon. Every screen is a scrolling list or a form, apart from the Totals grid, and the aircraft logbook calculator is a pop-up sheet over the Flights list, the Home screen or a glider's detail.

- **Home:** New flight, From IGC, From logger, From OGN, Upload to WeGlide and Aircraft logbook buttons, a compact totals card, and a "last backed up" line that nudges when stale. IGC files shared from other apps open the same import flow. **From IGC (changed 2026-11-29, pilot's decision):** the button opens a short screen instead of the file picker: Choose file (the picker, as before), then the Received IGC files with their logbook and WeGlide statuses, each with Remove from phone. Tapping a received file opens it in the IGC import, so a file already on the phone, such as a logger download whose flight form was closed, is logged without picking or downloading it again. A file shared from another app still opens the import directly. The logger list does not check for files already on the phone, and tapping a flight there always downloads it. A By aircraft type card (added 2026-10-23) was removed on 2026-11-18 at the pilot's decision, because with the From OGN button it no longer fitted on the screen.
- **Flights:** newest first by date then `log_no`. Each flight row keeps its key items in fixed places: log number, date and role on the left of the first line with the duration at its right edge (320 · 1/9/26 · PIC … 1:26), then glider and type, airfield and launch type (FQM Hornet · YMBT · Winch), then the start of the notes on a third line when there are any, with a Witnessed, Changed or Cannot verify mark at the end of the second line while Witness sign-off is on. Each line is cut short rather than wrapped (changed 2026-10-23). Tapping a row opens the flight to edit, including notes, and the list is paged. Active filters show as chips above the list, and the filter button opens the filter sheet (see Flight filter, below; until 2026-11-30 it was a fixed sheet with glider, airfield and club lists, date range, roles, a log-number range, a launch time range and a Witness choice). While Witness sign-off is on, each day header also has a Witness button.
- **Flight filter (changed 2026-11-30, pilot's decision; built 2026-11-30 in `FlightFilter.kt` and `FilterBar.kt`, not yet tried on the phone):** one filter, shared as before by Flights, Totals and the logbook PDF, and kept until the app closes.
  - **Rows:** the sheet shows one row per field in use, or one empty row when there is no filter. **Add filter** offers the fields not yet in use; picking one adds its row beneath. Each field appears at most once, and each row has a ✕ that removes it, as tapping its chip does.
  - **Meaning:** rows combine with AND; the choices inside one row combine with OR. A range row has a From and a To, either one optional, and From may not be later than To. There are no per-row operators, no OR between rows and no saved filters.
  - **Fields and their inputs:** Date (From / To); Glider (several); Glider type (several, from the type text of the pilot's gliders, matched ignoring case and surrounding spaces); Airfield (several); Club (several); Launch type (several); Role (any number, as before); Pilot (several, from the pilot-in-command and P2 names used in live flights, and matching a flight where any of them is either; it was Pilot in command, matching that name only, until 2026-12-29); Duration (at least / at most, H:MM); Release height (at least / at most, with the Release height setting; a range leaves out flights without one; added 2026-12-07); Launch time and Landing time (From / To, with the Times setting); Landing airfield (several) and Landing place (contains this text, with the Place setting); Notes (contains this text); Witness (as before, with Witness sign-off). A field whose setting is off is not offered and, if in use, is dropped.
  - **Text search:** "contains" ignores case for plain letters only, as SQLite's `LIKE` does, so "Ö" does not match "ö".
  - **Removed:** the log-number range (pilot's decision, 2026-11-30).
  - **Chips:** one per row, for example "Date: 1/9/26 – 30/9/26", "Launch type: Aero, Winch" or "Notes: ridge".
- **Totals:** a small grid, the one table-like screen, with a row each for PIC, Student, Instructor, Coach, Mutual-PIC, Mutual-P2 and Combined and columns for hours and flights. With no filter active, each figure equals the opening balance plus the flights. With any filter active, opening balances are left out and only matching flights count, so "my hours in this glider at this airfield" is one query. They are the pilot's own time, never aircraft time (the on-screen note saying so was removed at the pilot's request, 2026-11-04). The Flights list and Totals share one filter, shown as chips on both screens, and it resets when the app is closed. Mutual-PIC always counts in the PIC row as well as its own, flights and opening balance alike, whatever the Settings say (pilot's decision, 2026-12-29), and a note under the grid says so. When Instructor and Coach count toward PIC, their opening balances do too. Combined counts each flight once. The Home totals card shows PIC and Combined, always unfiltered and including opening balances. Below the grid the screen scrolls into the Endorsements section, which the filter does not apply to (added 2026-11-04; see Logbook endorsements).
- **Airfields and Gliders:** plain lists. A glider row shows the registration and type, a glider's detail also shows its logbook total as last entered, and an airfield row shows its name and club names. A plus button creates a record, tapping a row edits or archives it, and an "incomplete" badge marks records created by CSV import.
- **Settings:** pilot name and identifying numbers, Record landing place, Record launch and landing times, Record release height, Witness sign-off, hours display (H:MM or decimal), whether Instructor and Coach flights also count toward PIC in Totals, opening balances, backup folder, the automatic backup schedule, Include images (witness photos and endorsement pictures), Back up now, Restore and Merge, Spreadsheets (CSV export, import and undo last import), the WeGlide aircraft list with its Update button, whether WeGlide credentials are saved (with Remove), and the Clubs and Launch types lists.

## Aircraft logbook calculator

The calculator adds a day's flying to the aircraft logbook total, for the legal aircraft logbook. It never touches the database totals. The glider record keeps the last logbook total the pilot wrote, as a default only, because others may fly the aircraft and the figure can drift from the real logbook.

1. The pilot confirms the day's flights.
2. In the Flights list, each day has a header row with an "Aircraft logbook" button. Flights stay in date and log number order, because a day's gliders often alternate. With one glider flown that day the calculator opens straight away; with several, the pilot picks the glider first. The calculator includes all that glider's live flights for the day, even ones the active filter hides, and the pilot can untick any.
3. The calculator opens with the day's total hours as H:MM and the number of flights, both prefilled and editable, with a checklist of the included flights that updates both figures. The figures form a small table, like the sum on paper, with columns Hours and Flights (optional) and rows Day, Other pilots, Last entry and Total (changed 2026-10-23). Hours come before Flights, as in a GFA logbook, and the Total row has a line above and below it (changed 2026-11-29).
4. The logbook total fields are prefilled from the glider's stored values, with the date they apply to shown beside them. The pilot overwrites them when they differ from the aircraft logbook, for example after someone else flew the glider, and the calculator shows the new total.
5. For flying the app doesn't know about, such as other pilots' flights, the pilot fills in the Other pilots row. The same calculator opens from the Gliders screen with the stored total and no flights, for fully manual use.
6. The Home screen's Aircraft logbook button asks for the glider (those flown today first) and opens the calculator for today with that glider's flights, or the manual calculator if it did not fly today, so a pilot can do the day's paperwork for gliders they did not fly (added 2026-10-23).

**Saving the total**

- **Save new total:** this button writes the result back to the glider record, with the date of the flying day just added. In manual use the pilot picks the date, defaulting to today. Closing the calculator without saving changes nothing.
- **Double-add warning:** if the stored date is on or after the day being added, the calculator warns that the day may already have been added, because adding the same day twice is the easiest way to corrupt the figure.
- **Gliders screen:** a glider's detail shows the stored figures, for example "Logbook total as last entered: 1234:56, 5678 flights, 18/10/26", and lets the pilot edit or clear them by hand. The flights count is optional and may be removed later.

The count is labelled "Flights", as everywhere in the app, because a flight is one landing. Role does not matter here, since airframe time counts for every role. Hours can be shown as H:MM or decimal, selectable in Settings. H:MM is exact to the minute, and decimal hours are shown to one place, for example 4.5. The calculator's hours fields accept digits with the last two as minutes (123456 is 1234:56), H:MM, or decimal hours (1234.9), so airframe totals past 10,000 hours fit, and results follow the Settings choice. When the glider has no stored flight count, the new total's count stays blank unless a before count is entered.

## IGC import

An IGC file pre-fills the flight form. It is read from the file picker, a share action or a logger download, and kept for a while in the list of received files (see WeGlide upload) so the same bytes can be uploaded to WeGlide later. The logbook is not an archive of IGC files, and no flight is linked to its file.

**Extraction**

- **Flying detection:** ground speed is derived from consecutive fixes, and flying begins when it stays above 50 km/h for a few seconds, the threshold Flightbook is reported to use. A height gain above the starting altitude is also required, so a logger left in a car is not a flight.
- **Several segments:** a file with more than one flying segment lists them, and each can be imported as its own flight.
- **Preview:** launch and landing are shown as read-only text for a sanity check, and are stored only when the Times setting is on.
- **Fields produced:** flight date, duration, airfield, glider, and the next log number, plus launch and landing times when the Times setting is on and the landing place when the Place setting is on. Launch type and role are left to the pilot, since both are mandatory. The release height is not read from the file and stays blank.

**Airfield matching**

1. Take the launch fix and compute its distance to every airfield that has coordinates.
2. Pick the nearest within that airfield's match radius.
3. If several are in range, preselect the nearest and list the others with distances.
4. If none match, prompt "No airfield found near this launch point. Create one?" with the form pre-filled with the fix's coordinates and elevation. Cancelling leaves the field blank, and the form can't be saved until an existing airfield is chosen.

**Glider matching:** the registration in the header is matched against glider records, ignoring case, spaces and hyphens, and then without its nationality prefix (Appendix D). The type text is free text and is not used.

The threshold and default radius should be tuned against a handful of the pilot's own IGC files.

## Timezones and the flight date

Times are stored as local clock times, so the only use for a timezone is converting an IGC file's UTC times into the correct local flight date and, when the Times setting is on, local launch and landing times. In Sydney, a flight launching before 11:00 in summer carries the previous UTC date.

Confirmed: drop the zone from airfields and flights entirely, and use the device's timezone for that one conversion. The form shows the date for the pilot to confirm or edit. The only failure case is importing a trip flight from another zone near midnight UTC, which is a one-tap date edit.

This also removes the scroll-and-search zone picker, the LatLongToTimezone dependency, and the country and zone data.

## LXNAV flight download

**Status:** the protocol is proven on an S100 (firmware 9.27, serial 33418, advertising as `LXNAV-S33418`) from a Linux PC, using a Python script over a raw RFCOMM socket. Nothing has been tried from Android, and the Nano, Nano3 and Nano4 are untested. The script, `lxnav_dl.py`, is kept in the repository under `tools/` and is the executable reference for everything below.

**Goal:** download an IGC flight log from an LXNAV logger over Bluetooth, feed it into the IGC import flow, and optionally upload it to WeGlide, so the pilot needs neither a cable nor a separate app to move the file. The app analyses the file itself to pre-fill the form, and WeGlide receives the same bytes for its own analysis.

1. The pilot pairs the logger in Android's Bluetooth settings and chooses From logger on the Home screen.
2. The app lists the paired devices, then reads the chosen logger's logbook: for each IGC file, its name, date, start time and size.
3. The pilot picks a flight. The app downloads it line by line into a resumable partial file in app-private storage, rebuilds the file byte for byte, and checks its size against the logbook.
4. The file goes into the normal IGC import flow, and the optional WeGlide upload uses the same bytes.
5. The finished file joins the received IGC files (see WeGlide upload), which keep it for a week; the partial download is deleted.

### Protocol as observed on the S100

The source is the LXNAV Data Port Specification 1.04 (2022-07-19, marked Draft and Internal, so only unofficially available). It covers Nano and Nano3 only, and the S100 follows it with the differences noted here. Where the two disagree, this section is what was observed on the device.

**Transport**

- Bluetooth Classic serial port profile. The S100's SDP record lists a Serial Port service (0x1101) on RFCOMM channel 6, plus a separate PnP record.
- Opening the socket is enough to connect. The logger does not hold a connection open while idle, so the OS showing it as disconnected before the app connects is normal.
- All testing was done with no other device connected. Assume the logger serves one client at a time.
- `PLXVC,BT_INFO,R` returned 1, the BM77 module. The specification says to keep blocks small on this module because it has no flow control and can freeze on large transfers.

**Framing**

- A sentence is `$<body>*<CS>` followed by CR LF. The checksum `<CS>` is two hexadecimal digits, the XOR of every character between `$` and `*`. There are no spaces anywhere, and a sentence has at most 256 characters.
- The logger streams NMEA at about 1 Hz (GPRMC, GPGGA, LXWP0 and others), and replies arrive interleaved with it. Ignore anything that is not a valid `PLXV*` sentence, and validate every checksum.
- Replies use query type `A`. The specification's examples sometimes show `R`.

**Commands used**

| Purpose | Send | Reply |
| --- | --- | --- |
| Reset a transfer | `$PLXVC,FILE_CANCEL,R*5C` | None. Send at the start and end of every session. |
| Device info | `$PLXVC,INFO,R*0D` and `$PLXVC,BT_INFO,R*44` | `PLXVC,INFO,A,NINC,9.27,...` and `PLXVC,BT_INFO,A,1`. |
| File count | `$PLXVC,LOGBOOKSIZE,R*4B` | `PLXVC,LOGBOOKSIZE,A,<n>` |
| Logbook | `$PLXVC,LOGBOOK,R,1,<n+1>*<CS>` (the end index is exclusive) | One `PLXVC,LOGBOOK,A,<i>,<n>,<name>,<DD.MM.YYYY>,<HH:MM:SS>,<end>,<bytes>` per file. |
| File lines | `$PLXVC,FLIGHT,R,<name>,<start>,<end>*<CS>` | One `PLXVC,FLIGHT,A,,<line>,<total>,<content>` per line from `start` to `end-1`. |

The checksums shown were computed and confirmed on the device.

**Differences from the specification**

- A `FLIGHT` reply has an extra empty field after `A`. Parse by position, and because the content can itself contain commas (for example `HFFTYFRTYPE:LXNAV,S100`), rejoin everything after the total-lines field.
- Line numbers are 1-based, `total` is the file's line count, and a range that runs past the end returns only the lines that exist.
- Lines arrive without line endings. The original file has CRLF after every line, including the last, and adding it back reproduced the logbook size exactly.
- In the logbook, the start time is UTC and the end time is always `00:00:00`. The file name is not parsed for the date.
- The 1 Hz stream continues during a transfer, so a reply may be preceded by a few stream sentences. A 7-line block arrives in one burst, 60 to 170 ms after the request.

### Download method: FLIGHT line ranges

1. Send `FILE_CANCEL` and discard any pending input.
2. Read the logbook and show it to the pilot.
3. For the chosen file, request lines 1 to 8 in 7-line blocks. The first reply gives the total line count, and the blocks continue to the end.
4. A block is complete when every line number in its range has arrived with a valid checksum. Replies outside the requested range are stale and ignored. Wait up to 4 seconds. On failure, send `FILE_CANCEL`, back off, and ask again. After two failures switch to single-line requests, after three reconnect (waiting about 3 seconds), and give up after eight.
5. Save each completed block as it arrives, so an interrupted download resumes where it stopped.
6. Join the lines, each followed by CRLF, and compare the size with the logbook. A mismatch fails the download.
7. Send `FILE_CANCEL` when the session ends, however it ends.

Requests can be repeated safely, and the device returns identical lines each time. This is why `FLIGHT` is used and the `FILE_INFO` method is not.

**Timing and reliability**

- Throughput is about 0.2 seconds per 7-line block, roughly 2.6 KB/s. A 52 KB file took 22 seconds and an 812 KB file took 311 seconds. A 1.3 MB file would take about 9 minutes, and all ten files on the test unit (5.5 MB) about 40 minutes. These two figures are extrapolated. A large file therefore needs visible progress and a download that survives the screen turning off.
- In the first runs, two stalls happened in roughly 3,000 blocks. At line 7,302 of one file, six retries all failed and the pilot reported that the Bluetooth connection had dropped. This was before reconnecting was added. At line 2,297 of the same file, a block came back one line short and the link then went silent (no bytes at all, not even the NMEA stream). The reconnect step then recovered, which is inferred from the run continuing to line 5,658 afterwards. Later runs had no failures. The cause is unknown.
- The reconnect step and the resume file exist for this: a dropped link costs a few seconds, and no completed block is lost.

**Not used: FILE_INFO block download**

It is strictly sequential, so there is no skip and no jump. A repeated `FILE_OK` and `FILE_DATA_LOST` at block size 1 were both ignored, and cancelling and starting again restarts at line 0. The largest file would need about 13,000 messages. Each message carries a running CRC32 per line whose algorithm could not be identified, so the data cannot be validated. `FILE_CNT` and `FILE_LIST` gave no reply, and the logbook is enough.

### Verified, and not yet verified

**Verified on the S100:** the logbook listing (10 files, matching the earlier phone capture); `FLIGHT` block downloads from the start, middle and end of a file, identical across repeat runs; the downloaded size matched the logbook on every file completed so far, including the 52 KB and 812 KB files; three downloaded files opened cleanly in a web IGC viewer; an interrupted download resuming from the saved line. Automatic reconnect appears to work (see Timing and reliability) but was not seen in isolation.

**Not yet verified:**

- ~~Byte-for-byte equality with a copy from another route.~~ Done on 2026-10-28: two phone downloads matched the S100's SD-card copies exactly (see Stalls on the phone).
- The whole-file `FILE_CRC32`, and whether it is a standard CRC-32.
- An uninterrupted download of the 1.3 MB file.
- Any Nano, Nano3 or Nano4. XCSoar 7.44 reports support for protocol 1.05, and the specification in hand is 1.04.
- Whether Nano4 IGC files are signed, so that any change would invalidate them. This is reported but not verified.
- Android: whether a connection by the standard serial UUID works with this module. That connection performs an SDP lookup, and one manual `sdptool browse` dropped the link during testing, so connecting directly to channel 6 may be needed. Treat this as the first thing to test on a device. Earlier testing with the Serial Bluetooth Terminal app on Android, which connects by the standard serial UUID, worked, so the app uses only that documented connection and no direct-channel fallback (2026-10-22).

### Design constraints

- **Paired devices only:** the pilot pairs the logger in Android's Bluetooth settings, and the app lists the already-paired devices without scanning. Android's documentation says an app that communicates with paired devices needs the `BLUETOOTH_CONNECT` permission, a runtime permission on Android 12 and later, and that scanning for devices additionally needs `BLUETOOTH_SCAN`. The legacy Bluetooth permissions apply only up to Android 11. The permission is requested the first time the pilot uses From logger.
- **Layering:** the protocol code (sentence framing, checksums, line reassembly, retries, resume) sits in the `core` package behind a transport interface. The Android Bluetooth transport sits in `data`. A fake transport must be able to reproduce the behaviours above: interleaved NMEA sentences, the extra empty field, commas inside lines, a lost line, a lost reply, a silent stall, and a dropped connection.
- **Files:** an IGC file is stored byte for byte and is never re-encoded, trimmed or converted. It is checked against the logbook size, then kept with the other received IGC files (see WeGlide upload) until it expires.
- **Read-only:** the app must not delete files on the logger, upload files to it, or change its settings or declarations, although the specification describes all three.
- **No long waits for the user:** the download runs with a progress display and can be cancelled, which sends `FILE_CANCEL`.

### UI considerations
- Downloads of large files can take many minutes over BT. A progress indicator is needed to reassure users that the DL is still progressing.
- An estimate of the selected file DL time would be a nice-to-have.
- Files should be shown recent first. Probably only the most recent 3 files is sufficient for a daily flight log. Maybe a "More" button could be helpful for eg instructors who do many short flights in a day.

### As built (2026-10-22, not yet tried on the S100)

- **Downloads:** the screen stays on while a download runs. It shows a progress bar, the line count, the elapsed time and an estimate of the time left. The estimate comes from the logbook size at 2.6 KB/s until the download has run a few seconds, and from the measured rate after that. Before a download, each file shows its estimated download time.
- **File list:** the three newest files are shown first, and More shows the rest. Since item 8 (2026-11-18), the logger is asked only for its newest 8 entries; once those are all shown, More reads the next 8 older ones, and its number counts the flights still on the logger.
- **Resume:** one partial download is kept in app-private storage that Auto Backup leaves out. A retry of the same file resumes from it, even after the app restarts. Cancel or a completed download deletes it, and so does age over two days. A resumed download asks again for the last saved line, to learn the total and check the partial belongs to this file.
- **The finished file:** once the size check passes, it joins the received IGC files, kept for a week so a crash or flat battery after a long download loses nothing, and the partial is deleted.
- **Retries and resume:** `LxnavParameters` holds the retry values, and the code follows `lxnav_dl.py`. A dropped link reconnects immediately instead of waiting for the third failure.
- **Device list:** all paired devices are listed, LXNAV ones first.

### Stalls on the phone, and the reliability plan (2026-10-27)

**Observed:** two downloads from the S100 on the pilot's phone both finished, but each stalled several times and needed reconnects. Retrying on the same link did not recover; switching the S100 off and on did, and resume then worked. The S100 keeps showing download progress for about 30 seconds after the phone stops, then gives up itself. LXNAV told XCSoar's users that the S100's Bluetooth buffer is very short (XCSoar issue #3229).

**From XCSoar (read 2026-10-27; GPL, used as a protocol reference only, not copied):**

- Current XCSoar downloads rows over classic Bluetooth: the first request is 1 line with a 20-second timeout, then 50 lines per request with a 2-second timeout. The retry counter is reset after every accepted line. After a bad read the input is flushed. B and K row lengths are checked against the file's I and J records.
- XCSoar silences the periodic NMEA sentences during a download with `PLXV0,NMEARATE,W,0,0,0,0,0,0,0` (source cited: LXNAV Data Port Specification 1.05), because the 10 Hz `PLXVF` sentence can be written into the middle of a row. GPS sentences are not part of NMEARATE and keep flowing. XCSoar restores its own rates afterwards (`PLXV0,NMEARATE,W,10,5,1,60,5,5,0`), which would change the pilot's logger settings, so this app may only use silencing if it can read the current rates first and write exactly those back. Not yet verified.
- PR #3255 (merged October 2026) adds a CRC-checked block transfer: `FILE_INFO,R,/<file>,<window>,140`, `FILE_DATA` blocks of 140 bytes in base64, `FILE_OK`, `FILE_DATA_LOST`, then `FILE_CRC32` and `FILE_CRC_OK`. The CRC is a reflected CRC-32 (polynomial 0xEDB88320, start 0xFFFFFFFF) whose right shifts copy the sign bit, chained over each block's base64 text, with a whole-file CRC over the decoded bytes. The window is 2 blocks for S-series varios and 20 for a Nano. Current XCSoar uses it only over BLE and keeps rows on classic Bluetooth. This identifies the CRC the "Not used: FILE_INFO" note above could not; the block transfer is not planned for now.

**XCSoar's current LX driver compared with items 2 to 6 (read 2026-10-27 from master: `NanoLogger.cpp` in full, `NanoFileTransfer.cpp` and `.hpp`, `Logger.cpp`, `LXNAVVario.hpp`, `Parser.cpp`, `Settings.cpp`, and commits 1923336 and 5152c3b; not read: `IGCRecordLength`, the NMEA reader, `Internal.hpp`, issues #3296 and #3309, the LXNAV spec PDFs):**

- **Which path classic Bluetooth uses:** rows. Commit 5152c3b (15 October 2026) limited the block transfer to BLE, "the path that already works on those links", without citing a classic-Bluetooth failure. A maintainer had reported the block transfer working on an S80 over a classic Bluetooth stick, at about half the speed. For S-series varios the block window is 2, because with 20 an S10 wrote its GPS sentences into the middle of blocks.
- **Block size (item 2):** XCSoar asks for 1 row first, with a 20-second timeout, then 50 rows at a time with a 2-second timeout on classic links, and 7 on BLE ("a 50-line answer overruns the short BLE buffer and can splice a row that still has a valid checksum"). This app's adaptive size starts at 10 with a 4-second wait; during the trial a fixed 50 choice reproduced XCSoar's classic setting for the S100 test.
- **Retries (item 3):** 3 sends of a range with no line accepted end the download ("retrying on this lvl has little to no effect"); the count resets after each accepted row, as here. There is no reconnect.
- **Stale and wrong rows (item 4):** a reply is kept only if it is exactly the next expected row, and a reply whose total row count differs from the first one seen is rejected ("don't allow changes in file size"). The input is cleared without waiting before each request, and after every rejected or missing line it is flushed by waiting for 200 ms of quiet, for at most 2 seconds, "e.g. buffered inside a bluetooth dongle". This app does the same except for the total-count check.
- **Line checks (item 5):** only B and K lengths against the I and J records (35 and 7 without extensions); every other record passes. A row that fails is asked for again, and kept if the identical row comes back: "A splice does not happen twice the same way. The logger stored this row like that." An S10 really did write a 4-digit wind direction into a 3-digit K field. This app checks more of each B record and keeps a failing line after 3 identical copies rather than 2.
- **Stalls (item 6):** XCSoar never closes, reopens, waits out or warms up the link during a download; this app's recovery comes from the pilot's own S100 tests, not from XCSoar.
- **Splices:** XCSoar's source says "an LXNAV S100 has been seen to splice the head of one row onto the tail of another and checksum the result (#3229)", and that `PLXVF` at 10 Hz "can be written into the middle of a line". Length checks catch a spliced B or K row, but a spliced H, L or G row can pass both the checksum and every check here, which is why the SD-card comparison matters.
- **Reading the NMEA rates (item 7):** XCSoar never reads them. It silences with `PLXV0,NMEARATE,W,0,0,0,0,0,0,0` and always restores its own `10,5,1,60,5,5,0` (PLXVF 10 Hz, PLXVS every 5 s, LXWP0 1 s, LXWP1 60 s, LXWP2 and LXWP3 5 s, LXWP5 off, the field order inferred from its comment). Other vario settings are read with `PLXV0,<name>,R`, for example `ELEVATION`, so `PLXV0,NMEARATE,R` may work, but its reply has not been seen and XCSoar's parser keeps only type-W `PLXV0` sentences. Item 7 stays blocked until that read is tried on the S100 and its reply recorded. For that, the trial build had a test button, Read NMEA rates (test), that sent `PLXV0,NMEARATE,R` (a read; the app sent no `,W` query) and showed every `PLXV0` sentence that came back within 3 seconds; its result is recorded below. The button was removed before `LXLog` was merged (2026-11-18).
- **Logbook size on older firmware:** some firmware answers `LOGBOOKSIZE,R` with `PLXVC,LOGBOOK,A,<n>` instead of `LOGBOOKSIZE,A,<n>`. The S100 (9.27) sends `LOGBOOKSIZE`; worth accepting both when item 8 is built.

**First test of items 1 to 6 on the phone (2026-10-28, `LXLog` build, Adaptive block size, communication log on):**

- **NMEA rates read:** the S100 answers `$PLXV0,NMEARATE,R` with a single `PLXV0,NMEARATE,W,<7 values>` (typed W, not A). At 14:35 it was `10,5,1,60,5,5,0`; at 15:23 it was `0,0,1,60,30,30,30`. The sentences seen in between confirm the order: PLXVF, PLXVS, LXWP0, LXWP1, LXWP2, LXWP3, LXWP5. The app only reads, so something else changed the rates between those times. Item 7 can now read the rates and write back exactly what it read.
  - **Likely cause (inferred, to confirm):** `10,5,1,60,5,5,0` is exactly what XCSoar writes when it connects (`SetupNMEA`, sent from `EnableNMEA` and on vario detection), and XCSoar sends nothing on disconnect and never writes `0,0,1,60,30,30,30` (XCSoar master, read 2026-10-28). The 14:35 query came straight after a flight with XCSoar connected; the S100 was switched off before the 15:14 session. So the S100 most likely keeps XCSoar's rates until it is switched off and then returns to its own stored rates, `0,0,1,60,30,30,30`. Nothing found says whether an NMEARATE write is saved. To confirm: query after switching the S100 on, again after XCSoar has connected and been turned off, and again after another power cycle.
  - **LXWP5:** XCSoar does not parse it and no source read describes its fields. A sample from the S100: `LXWP5,0,5,7,300,500,1000,30,20,2,2,10,,,`. The app ignores it.
- **Download 1 (14:37, 838 KB, 11,339 lines):** 131 seconds, no failures of any kind, about 6.4 KB/s of file data (9.7 KB/s with the NMEA stream, which then included PLXVF at about 7 Hz and FLARM sentences). Received mostly in 666-byte chunks. Connected in 0.75 seconds.
- **Download 2 (15:14, 528 KB, 7,214 lines):** 487 seconds, about 1.1 KB/s, with less NMEA traffic than download 1 (no PLXVF). Connected in 3.9 seconds and received in many 54 to 148-byte chunks, which points to a poorer radio link rather than the logger's output. 13 block timeouts, one real stall, size matched, no rejected or doubled lines and no bad checksums.
  - **Link pauses, not lost requests:** most timeouts were the link pausing completely (no GPS sentences either) for 4 to 5 seconds, after which the delayed reply arrived in one burst just after the 4-second wait had expired, and the back-off's drain threw it away. At the start, GPS sentences arrived about 8 seconds after their own timestamps.
  - **The logger replays old output:** at 15:14:32 a chunk ran the tail of a new GPS sentence into the middle of one 4 seconds older, and the logger then re-sent rows 9 to 20 it had already sent. This is the splice behaviour XCSoar reported for the S100 (#3229). Here every replayed row was identical and was ignored as stale.
  - **One real stall:** at line 5328, during a fast stretch, the link went silent mid-reply for about 20 seconds over three requests. The 35-second wait and reconnect recovered it without the pilot.
- **Compared with the SD card (2026-10-28):** both downloaded files, `6ARVPSA1.igc` (838,439 bytes) and `6ASVPSA1.igc` (527,881 bytes), are byte-for-byte identical to the copies on the logger's SD card (same SHA-256). The slow download's replays, cut-short blocks and stall recovery therefore left no trace in the file. This settles the byte-for-byte check listed under Not yet verified for the S100.

**Second phone test (2026-10-30, fixed block sizes, with the pause and late-reply changes):**

| Run | Block size | File | Result |
| --- | --- | --- | --- |
| 11:51 | fixed 50 | 6ASVPSA1, 528 KB | Completed, size matched, but 275 s (about 1.9 KB/s): 36 block timeouts and 68 rows that arrived spliced (the head of one row joined to the tail of another), every one caught by its NMEA checksum. No PLXVF in the stream, so the splices came from the 50-row bursts, not from NMEA. |
| 11:56 | fixed 1 | 6ASVPSA1 | Clean but slow, 427 lines in 30 s (about 1 KB/s); cancelled. |
| 12:29 | - | - | The Bluetooth connect hung for 26 seconds and was cancelled. |
| 16:21 | fixed 5 | 6AUVPSA1, 896 KB | 230 s (about 3.9 KB/s), no failures of any kind, with PLXVF flowing at about 7.5 Hz. |

So on this S100, 50-row bursts overrun its buffer and splice rows, whatever the NMEA load; 5 and 10 rows run clean. The checks keep the file right either way (the 28 October files matched the SD card byte for byte), and block size only decides the speed. Adaptive (start 10, halving on failure) suits it. No logbook log survived, so the logbook order is still to be read.

**Connect timeout (built 2026-11-03 on the `LXLog` branch):** every connect, at the start of a session, after a stall and in the logbook's quick reconnect, is given up after 15 seconds, which closes the half-open socket. At the start of a session a failed or timed-out connect is tried once more after 2 seconds before "Could not connect to the logger" is shown with Try again. This answers the 30 October connect that hung for 26 seconds with nothing on screen.

**XCSoar 7.46 (2026-10-19), read again 2026-11-03:** nothing in its download path changed after 19 October. Over classic Bluetooth it asks for 50 rows with a 2-second wait and 2 retries, flushes after a bad row and restarts the range there, keeps a row that comes back unchanged, and silences NMEA for the download. Its release notes: "fix corrupted IGC files downloaded from an LXNAV S100 and other LXNAV loggers over Bluetooth". This app does the same checks with smaller blocks, longer waits and stall recovery.

**Changes after the first phone test (built 2026-10-28 on the `LXLog` branch):**

- **Waiting through link pauses:** no bytes at all for 2.5 seconds, not even the NMEA stream, counts as the radio link pausing rather than a lost request. The wait then goes on until 15 seconds of silence; when the link resumes, the rows held up behind the pause get 2 more seconds, even past the usual wait. A link silent for 15 seconds is treated as a stall at once, without asking again first.
- **Keeping late replies:** during the back-off after a failure, the app listens instead of throwing input away, and keeps rows for the lines still wanted that give the file's line count, checked like any others. `FILE_CANCEL` is sent after the back-off rather than before, so it cannot cut a late reply short.
- **Shorter drain:** at most 1 second instead of 3, since with NMEA flowing the link is never quiet and the drain always ran to its limit. It now runs only at the start of a session, after a reconnect and around the logbook and query reads; before each block request, input is cleared at once as before.

**Plan, in order (numbers are starting points to test on the S100, not settled values):**

1. **Communication log:** built for the trial, then removed before `LXLog` was merged (2026-11-18, pilot's decision); see below.
2. **Block size:** built 2026-10-27 on the `LXLog` branch. Lines per request are adaptive. During the trial the logger's file list also offered fixed 1, 5, 10 or 50 for testing; that choice was removed before `LXLog` was merged (2026-11-18), and only the tests still fix a size. Adaptive starts at 10 lines, halves after a failed or short block down to 1, and doubles after 4 clean blocks in a row, never above 10. This replaces the fixed 7-line blocks and the switch to single lines after two failures described under Download method; retry counting is unchanged until item 3.
3. **Retry counting:** built 2026-10-27 on the `LXLog` branch. Failures are counted only one after another, and any newly saved line resets the count, so scattered errors never add up to an abort. A block cut short keeps the lines that arrived in order before the gap, and the next request starts after them. A download gives up after 20 failures in a row (the logbook keeps its limit of 8). The wait for a block's replies starts at 4 seconds and grows by 1 second per failure in a row, up to 12; the back-off between re-asks is capped at 5 seconds. Reconnecting is now item 6's stall recovery. A resumed download still keeps nothing until the logger's copy of the last saved line has been compared with the saved one.
4. **Stale replies:** built 2026-10-27 on the `LXLog` branch. Before each request, everything already received is thrown away without waiting for a quiet link. The first request of a download, before the logger has given the line count, waits up to 20 seconds, as XCSoar does, since the logger may be slow to open the file; later requests wait 4 seconds and more after failures (item 3). Rows outside the requested range are ignored, as before. A row that arrives twice with different content ends the block: the lines before it are kept, and the rest is asked for again. Added after the XCSoar review (2026-10-27): once the file's line count is known, a row giving any other count ends the block the same way.
5. **Line validation:** built 2026-10-27 on the `LXLog` branch (`IgcLineCheck`). Every line needs a capital record type and no control characters. A B record needs the Appendix D layout (time HHMMSS, latitude DDMMmmm N or S, longitude DDDMMmmm E or W, validity A or V, two five-character altitudes, a minus sign allowed), exactly 35 characters or the last finish byte the I record declares, and a time no earlier than the previous B record's, except across midnight UTC. A K record needs a time and the length the J record declares. No maximum line length is enforced, because the figure could not be confirmed against the FAI document. A failed line ends the block like a gap: the lines before it are kept, the block counts as failed (so adaptive size halves), and the line is asked for again. Since the logger returns identical lines on every request, a line that fails but arrives identical 3 times is accepted, and the log says so, so a quirk in the checks cannot block a download. The size check against the logbook still applies to the whole file.
6. **Stall recovery:** built 2026-10-27 on the `LXLog` branch. A dropped link, or two requests in a row with no row at all, count as a stall. Other failures (a block cut short, a bad or doubled line) re-ask on the same link after a back-off. On a stall the link is closed and left for 35 seconds, then reconnected; if that fails, it is tried again after 5, 15 and 30 seconds. Each new link is warmed up with `FILE_CANCEL` and `PLXVC,LOGBOOKSIZE,R`, whose replies are thrown away, and the download resumes from the last saved line. When the logger cannot be reached, or after 20 failures in a row, the download stops with "The download stopped at line N. Switch the logger off and on, then tap Try again to continue from there." Try again always opens a fresh connection. The logbook read keeps its quick reconnect (3 seconds).
7. **Silencing NMEA:** only once the rates can be read and restored exactly (see above).
8. **Flight list:** built 2026-11-18 on the `LXLog` branch (`logbookPage` and `LxnavSession.logbook` in `LxnavClient.kt`, More in `LoggerScreen`; tested by the logbook tests in `LxnavTest`), tried on the S100 2026-11-29. Opening a logger reads the logbook size, then the last 8 entries (13 to 20 of 20); More, once every entry read so far is shown, opens a new session and reads the next 8 older ones (5 to 12, then 1 to 4). Which entry numbers make a page is decided in one function, `logbookPage`, so a wrong order assumption is fixed there alone; the list on screen is sorted by start time either way. If the logbook size has changed since the earlier pages (a new flight), the numbers may have moved, so the newest page is read again and replaces the list. Planned: read the logbook in chunks of 8, with no cap, ignoring entries with an invalid date. Deferred until items 1 to 6 have been tested on the S100 (pilot, 2026-10-27): the one-request read works with the logger's ten or so flights, and chunked sub-ranges are not yet tried on it. Reading newest first would also need checking which end of the logbook is the newest. **Decided 2026-10-28 (pilot):** build it so it works for everyone, reading only what is shown: the logbook size, then the newest 8 entries, with More reading the next 8 older each time. **Order (confirmed on the S100 2026-11-29, pilot):** the logger's logbook runs oldest first, so the last entry is the newest flight, and `logbookPage` reads pages from the end. It was first built assuming newest first (2026-11-18) and changed after the test. The older-firmware size reply `PLXVC,LOGBOOK,A,<n>` is accepted as well, and entries with an unreadable date are left out.
9. **Fake-logger tests:** dropped, truncated, spliced, stale and delayed rows, and a dead link, against items 2 to 6.

**Test on the S100**, with it as the phone's only Bluetooth device: download the same flight at block sizes 1, 5, 10 and 50, and compare the result line by line with the copy on the logger's SD card. WeGlide accepting a file does not prove it is accurate. Raising the BLE connection priority does not apply: this app uses classic Bluetooth.

**Communication log (built 2026-10-27, removed 2026-11-18):** the trial only; removed with the trial's other test controls before `LXLog` was merged, at the pilot's decision, because the download works and the remaining failures are an LXNAV firmware issue. The app now writes no logger logs. As built for the trial: a Communication log switch on the logger's file list, off by default and kept on this phone only. While it was on, each session (reading the logbook, or a download) writes a text file in the app's cache with one line per event: connect and close, every sentence sent, every chunk received with its size and content, each block's range and result, stale rows, bad checksums, failures, back-offs and reconnects. Each line has the local time to the millisecond and the milliseconds since the session began. The newest 20 logs are kept (5 until 2026-11-03, raised because a test run writes several and earlier runs were lost). Share log, on the file list and on the failure screen, sends the newest one as a text file. **Where (changed 2026-11-03, pilot's decision):** in `Android/media/<package>/logs`, beside the received IGC files, so a file manager can reach every log without the logger; in the app's cache when shared storage is unavailable. Logs from the old cache folder move across. The log holds the IGC lines, which name the pilot, so it must not be committed to the repository; `lxnav-*.log` is git-ignored.

### XCSoar as a reference

- XCSoar 7.44 (March 2026) lists an LXNAV integration overhaul with protocol 1.05 support and improved flight download, including for Nano devices. XCSoar's documentation site has an LXNAV Protocol page.
- The XCSoar files seen so far carry GPL-2.0-or-later headers, so copying code would bring GPL obligations. Use it as a protocol reference, not a source to copy. This is not legal advice. The driver's source path is not verified.
- XCSoar can also serve as a test oracle: it can download flights from supported LXNAV loggers, and the saved IGC file gives a reference for the byte-for-byte comparison above.

## Flarm Flex/Fusion API
https://www.flarm.com/wp-content/uploads/2026/09/FTD-068-Hub-REST-API-v1.85.html

## WeGlide upload

Upload to WeGlide is a button on the Home screen that opens its own upload screen, separate from the logbook (pilot's decision, 2026-10-22). IGC files come from many places (USB, Wi-Fi, a logger download, other apps), some pilots never upload, and some may upload without keeping the logbook, so the upload is independent of saving a flight.

- **Received files (decided 2026-10-23):** every IGC file the app receives, from the picker, a share or a logger download, for logging or for upload, is stored byte for byte. Holding it only in memory was too fragile after a long logger download. A file is found again by its content, so receiving it twice does not duplicate it. Each is kept until it is 7 days old or more than 20 are kept (oldest first), or until the pilot removes it. The logbook is still not an archive of IGC files. **Where (changed 2026-10-28, pilot's decision):** the files sit under their own names (a different file with the same name gets `-2` and so on) in the app's `Android/media/<package>` folder, where a file manager can see and copy them, for example to compare with the logger's SD card. Shared storage is outside Auto Backup. Their details and statuses stay in the no-backup folder, so the visible folder holds only `.igc` files, and only files the app wrote are ever deleted from it; a file deleted with a file manager simply drops out of the list. `Context.getExternalMediaDirs` is used: deprecated from API 30 in favour of MediaStore, but still working and needing no permission on any supported version. When shared storage is unavailable, the files stay in private storage. Files stored before the change, in the private `igc` folder, move across at start-up. The limit was 50 before the move. **Confirmed 2026-11-18 (pilot):** `Android/media` is enough; the app writes no further copy, for example to the backup folder, so the 7-day and 20-file rule stands.
- **Both jobs shown everywhere:** each file records which of its flights are logged and whether it is on WeGlide. The logbook import shows the WeGlide status with an Upload to WeGlide button, and the upload screen shows the logbook status with a Log flight button, so a pilot who wants both cannot finish one and forget the other. Pilots who only log, or only upload, can ignore the other line. An uploaded file is not offered for upload again.
- **The file:** one handed over from the logbook import, one of the received files listed on the screen with both statuses, or a new one from the file picker or From logger. The screen shows the file's date, launch time, duration and glider ID for checking.
- **The aircraft:** the glider of a flight saved from the file comes first, then the glider matching the file's glider ID header, preferring one with a WeGlide type. If the chosen glider has no WeGlide ID, picking one on the upload screen also stores it on the glider, with the usual type-change confirmation. With no glider at all, the pilot picks from WeGlide's aircraft list for this upload only, so the logbook is not needed.
- **Credentials:** the WeGlide ID (sent as `user_id`) and date of birth (sent as `date_of_birth`, yyyy-mm-dd), asked for on the upload screen when missing and changeable there, including after a rejected upload. Settings shows whether they are saved and can remove them. They are encrypted with an AES key held in the Android Keystore, stored in the app's no-backup folder, and excluded from all exports. Jetpack's security-crypto library is deprecated in favour of using the Keystore directly.
- **Result:** WeGlide's flight number, scoring date, pilot, aircraft, registration and competition ID, or the failure message with Try again.
- **Precedent:** WeGlide lists XCSoar among the apps that upload directly, and XCSoar has supported WeGlide IGC upload since version 7.23. XCSoar's WeGlide settings ask for a WeGlide ID and a date of birth, which probably explains its low-friction upload.
- **Request:** a multipart POST to `/v1/igcfile` on the WeGlide API, with a `user-agent` header and the body fields `user_id`, `date_of_birth`, `aircraft_id` and `file`. This matches what XCSoar sends. WeGlide describes its API as not finalised and may block non-residential IPs, so the app must handle failures gracefully.
- **Aircraft ID:** each glider stores a `weglide_aircraft_id`, which the pilot sets by searching WeGlide's aircraft list (`GET /v1/aircraft`, with `id`, `name`, `kind`, `sc_class` and `dmst_index` per entry). The app caches the list, searches it ignoring case, spaces and hyphens, and shows kind and class to tell variants apart. Upload is blocked until a glider has an ID, because WeGlide's own guess from the free-text type in the IGC header can pick the wrong variant. Choosing an entry also replaces the glider's type with WeGlide's name, and with no pick the original type stays. The pick sheet shows a line such as "Type will change from ASK21 to ASK 21" before saving, and the original text is lost once saved, though the type stays editable by hand. Clearing the ID later does not restore the old type, and a later rename of the entry on WeGlide does not change the glider's name until the pilot picks again.

## CSV export and import

CSV is for spreadsheets and other systems, not for backup. The app exports flights, gliders and airfields as three files, and import is deliberately strict: the user supplies compliant data or the import fails.

**Flights import**

- **Required columns:** `date` (YYYY-MM-DD), `glider` (registration), `duration` (H:MM or whole minutes), `airfield` and `role` (PIC, STUDENT, INSTRUCTOR, COACH, MUTUAL\_PIC or MUTUAL).
- **Launch type:** expected as `launch_type`. If the column is missing or some cells are blank, the import screen asks once for a default for those rows. An unknown non-blank value fails with the list of valid names.
- **Log number:** if a `log_no` column is present, every cell must be a valid positive integer, used once in the file. A number a live flight already holds is offered as Skip existing or Overwrite (see Overwriting existing flights). If it is absent, the screen offers once to number the rows from the current maximum plus one in file order.
- **Pilot in command:** `pic`, required on STUDENT and MUTUAL rows. On PIC, INSTRUCTOR, COACH and MUTUAL\_PIC rows a blank cell can take the profile name. A STUDENT or MUTUAL row that names the profile's own pilot is imported, with a warning that counts such rows.
- **P2 (added 2026-12-29):** `p2`, optional, for INSTRUCTOR, COACH and MUTUAL\_PIC rows. Rows with it blank, or naming the profile's own pilot, are imported with a warning that counts them. On the other roles a filled cell is an error, except the profile's own name, which is dropped without a message.
- **Optional columns:** `club`, `notes`, and the launch time, landing time, landing place and release height columns described in Appendix C.
- **Validation:** the whole file is checked first, every error is reported with its row number, and nothing is imported if any row fails. A summary is shown, then everything is committed in one transaction.

**Overwriting existing flights (added 2026-10-25, built, no automated tests, checked on the phone 2026-10-27)**

From TestNotes, 2026-10-25: a flights file can update flights already in the logbook, so a batch of corrections can come in from a spreadsheet.

- **Matching:** only by `log_no`, and only against live flights. A row whose number is held by a live flight is a match; a deleted flight's number counts as free. Without a `log_no` column nothing matches, and every row is new as today. A number repeated within the file is still an error.
- **Choice:** when the otherwise valid file has matches, the confirmation screen shows how many rows match existing flights, and Import stays off until the pilot picks **Skip existing** (import only the new rows) or **Overwrite** (import the new rows and update the matches); Cancel leaves everything as it was. All other errors still block the import first. Stubs, the default launch type and the default pilot in command are asked only for the rows the choice imports, and an overwrite asks for them only when the file has that column.
- **Check before overwriting:** the screen lists each match whose date or glider differs from the existing flight, because that usually means a wrong number in the file. It also says how many witnessed flights would show Changed since witnessed. A row whose time would no longer come after the flight's kept launch time (the file has only one of the two time columns) blocks Overwrite and is listed; Skip existing is still possible. A STUDENT or MUTUAL row with no `pic` column keeps the flight's pilot in command instead of failing. With no `p2` column the flight keeps its P2, unless its new role has none, which clears it.
- **What an overwrite changes:** every column present in the file replaces the flight's value, and a blank cell in an optional column clears it. A column the file leaves out keeps its existing values. Without a `club` column the flight keeps its club while that club is one of the new airfield's, otherwise the one-club rule applies. A landing airfield or place from the file clears the other one. The flight keeps its ID, source, import batch and witness mark, so a change to a signed field shows as Changed since witnessed, exactly as an edit in the form would. The pilot profile name fills a blank `pic` only as it does for new rows.
- **Safety copy:** before overwriting, the app writes a JSON backup to the backup folder, and Overwrite is offered only once a backup folder is set. Undo last import removes the import's new rows and stubs but cannot reverse an overwrite; the confirmation says so and names the safety copy as the way back.
**Unmatched gliders and airfields**

- The confirmation screen lists them and creates minimal stub records: registration only for a glider, name only for an airfield. Stubs are flagged incomplete until the pilot fills them in.
- Each unmatched name has a "use existing…" dropdown to avoid near-duplicates such as "Mt Beauty" and "Mount Beauty".
- Every import, of flights, gliders or airfields, is tagged with a batch ID, and Settings offers "Undo last import", which also removes that batch's unused stubs. Undo can be repeated, each time removing the most recent remaining import. It removes the batch's flights even if they were edited since, keeps any glider or airfield the batch created that another live flight now uses, and leaves clubs and club links the import created. Removed records are kept as tombstones so a later Merge respects the removal, and the confirmation shows the counts first.

**Export:** Settings, Spreadsheets (CSV), Export to a folder writes all live flights (not the current filter), gliders and airfields as three timestamped files, for example `soarlog-flights-20261021-1405.csv`.

**Gliders and airfields files:** each has its own export and import (gliders: registration and type; airfields: name, coordinates and club names), so a fleet or field list can be loaded without parsing it from the log.

**Worked example:** the pilot's existing logbook CSV needs spreadsheet preparation first. Dates change from dd/mm/yy to YYYY-MM-DD, the Place column (for example `YMBT MBGC`) splits into airfield and club, the In Command values are milliseconds and divide by 60,000 to give minutes, and launch type names such as Winch and Aero must match the app's list.

## Backup and restore

A lost phone must not lose the logbook, so one zip file, holding a JSON file and the images, is the only backup and restore format (a single JSON file until 2026-11-04; see Appendix B). There are no SQLite file backups and no zip of CSVs.

- **Contents:** every table, including archived records, tombstones, opening balances, witness sign-offs, endorsements, and non-secret settings, with the witness photos and endorsement pictures as image files beside the JSON. WeGlide credentials are never included. Include images (on by default, kept on this phone only) leaves the images out while keeping names, numbers, hashes and seals; the manifest's `contains_images` says whether a file holds them.
- **Manifest:** a format name, a format version independent of the Room schema version (3 since the zip, 4 since airfield codes, 5 since release height), the export time, the app version and `contains_images`.
- **Restore:** replaces everything in an empty logbook, which means no flights, gliders, airfields, clubs or endorsements, deleted or not. The seeded launch types and zero opening balances are replaced by the file's. Restore also loads every backed-up setting, including the pilot profile. **Merge** upserts by UUID with the newest `updated_at` winning and never changes settings or the profile. A `log_no` collision, or any other break of a uniqueness rule, is listed and nothing is committed. The pilot fixes the numbers in the app and merges again; there is no in-place resolution screen.
- **Safety:** import runs in one transaction in dependency order, validates references, enum values and durations first, and shows a summary before committing. A file from a newer format version is refused. An old .json backup (format 1 or 2) is refused with the way back: install the last app version that reads it, restore there, then update.
- **Off-phone copies:** the pilot picks a folder once, which can be cloud-synced, and the app writes timestamped backup zips there on a schedule or after a set number of changes. Both triggers are Settings, defaulting to 20 changes and 7 days; 0 turns a trigger off, and both at 0 turn automatic backups off. A Back up now button in Settings writes one at once. Names are unique because the file-create picker can't overwrite, and the last 5 files are kept (10 until 2026-11-04, when each file became a full copy with its images); older .json backups are never deleted.
- **First run:** the first screen offers Start fresh or Restore from backup. Settings also offers restore.
- **Android Auto Backup:** left at its default. If a restored database already exists on first run, the app opens it normally. Room migrations cover every released schema version, and missing credentials are treated as a normal re-entry case.

**Test:** export, import into an empty database, export again, and compare the two `backup.json` files, which should be identical with stable ordering apart from `exported_at`, and the two sets of images.

## Templated PDF creation

### Approach: 
The PDF is drawn on the device with Android’s PdfDocument API, driven by a JSON template. There is no PDF library and no preview step.

### Filters: 
The export uses whatever filters are currently applied, so there is no override switch. The dialog shows the flight count and a one-line filter summary, and the same summary is printed in the page footer.

### Templates
A template is a JSON file that sets page size and orientation, margins, the columns, the totals rows and the header and footer.
Each template decides how role is shown, by listing which role columns it has. The GFA-style template has only PIC and Dual. Each flight’s duration goes in the column its role maps to. The template defines that mapping, including where Student, Instructor, Coach, Mutual-PIC and Mutual-P2 time lands. I’ll settle that once I see a page of the real logbook.
The built-in templates are Simple list, Compact and GFA-style. A user can import further templates from a file. There is no in-app editor, now or later.

Totals: Page total, brought forward and carried forward, running within the exported set only. The footer says so when the export is filtered. They use the same arithmetic as the on-screen totals.

Settings: The H:MM or decimal hours setting applies. The place and times columns only appear when those settings are on and the template includes them. With the Release height setting on, the launch type column also shows the release height after the launch type, for example "Auto 2000"; there is no separate release height column (pilot's decision, 2026-12-07). A flight with a P2 prints "P2: name" ahead of its notes, wherever a template has the notes column; there is no separate P2 column (2026-12-29).

Fonts: One bundled font in regular and bold, chosen for wide glyph coverage so it still works once the app is multi-language.

Long text (changed 2026-12-08, pilot's decision; built in `core/pdf/CellFit.kt`, not yet tried on the phone): rows keep the height the template gives them, so a flight's text that is too wide for its cell is first printed smaller, in steps of 5 % down to 75 % of the template's font size. If it still does not fit and the row is tall enough for two lines at that size, it is wrapped onto two lines at the largest size that fits, breaking at spaces, or inside a word longer than a line. Only text that still does not fit is cut with an ellipsis, at the end of the second line, or of the one line when the row is too short for two. This applies to every column of the flight rows; headings and the totals rows are unchanged. Until then every cell was one line at the template's size, cut with an ellipsis, which cut off notes and longer launch type names.

Output: The user picks a destination with the system file picker, or uses the share sheet. The work runs in the background with progress and a cancel button, writing pages as it goes so 10,000 flights stay within memory.

### Testing: 
Check page and total arithmetic against the on-screen totals, run a 10,000-flight export, and confirm a filtered export contains only the filtered flights.

### Decisions (2026-10-23)

- **Where:** the export starts from Settings, beside Spreadsheets (CSV).
- **Brought forward:** with no filter active, the first page brings forward the opening balances, so an unfiltered export continues the paper logbook and matches the on-screen Totals. A filtered export starts from zero, and the footer says so.
- **GFA-style template:** taken from a GFA GPC logbook spread (`testdata/Extract pages from GFA GPC LogBook.pdf`). Each page is A5 portrait, so a spread is A4 landscape, and each PDF page is one spread.
  - Left half: Serial No. of Flight, Date, Glider Type/Rego, Place, Launch Type, and two time columns, Dual/Inst. and In Com., each as Hrs and Min. A "Year:" and "Totals brought forward" row at the top; "Total for page" and "Grand totals to date" at the foot.
  - Right half: Remarks (the P2, as "P2: name", then the flight's notes; the book's heading is Exercise / Task / Turnpoints / Landing point / Km), a Trainers Signature column (the witness's name and number for a witnessed flight whose seal still matches, while Witness sign-off is on; otherwise empty for a hand signature), and "Other Totals" at the foot, left empty.
  - **Roles:** Student and Mutual-P2 go in Dual/Inst., and PIC and Mutual-PIC in In Com. (until 2026-12-29 all Mutual time went in In Com.). Instructor and Coach follow the Setting that counts them toward PIC: In Com. when it is on, Dual/Inst. when it is off.
  - Rows per page are about 20, to be matched to the book.
- **Font:** Roboto regular and bold, v3.016 unhinted static files from googlefonts/roboto-3-classic, in `res/font/`, with the SIL Open Font License in `assets/licenses/Roboto-OFL.txt` (2026-10-23).

### As built (2026-10-23, not yet tried on a phone)

- **Settings → Logbook PDF → Create PDF** opens the export screen. It shows the number of flights, the filter in one line (or that page 1 brings forward the opening balances), the templates to choose from, Import template, Save to file and Share. Progress shows page by page, with Cancel.
- **Memory:** Android's PdfDocument writes the whole document at the end (`writeTo`) and has no way to write page by page. The app reads flights from the database 500 at a time and draws each page as soon as it is full, so only PdfDocument holds the finished pages. They are text and lines, so they should stay small; the 10,000-flight test will show the real figure.
- **Order:** oldest first, by date then log number, like a paper logbook. The flights are those the Flights screen's filter shows.
- **Totals rows:** brought forward at the top of each page, then the page total and carried forward at the foot, each with its number of flights. Every flight counts once in each time column whose roles take it, as on the Totals screen.
- **Templates:** Simple list (A4 landscape, 25 rows), Compact (A4 portrait, 55 rows) and GFA-style (A4 landscape spread, 20 rows), in `assets/pdf-templates/`. Imported templates are kept in app-private storage, where an import with the same name replaces the earlier one, and they can be removed.
- **Endorsements (added 2026-11-04):** after the last flight page, on the template's page size and margins, an Endorsements heading and every live endorsement, oldest first and regardless of the filter: its date, type and, while Witness sign-off is on and its seal still matches, "Witnessed by" with the name and number, then its picture fitted below that line. Four fit a page, two across and two down (pilot's decision after trying two, 2026-11-04). Each picture is read and drawn one at a time at about 150 dpi, and the page numbers count these pages too. There is no check box: endorsements are always included, and with none there are no such pages.

### Later: German glider logbook template (not built)

Reference pictures are in `testdata`: `flugbuecher segelflug A.jpg` (left page) and `B.jpg` (right page) are readable; `flugbuecher segelflug.jpg` shows the two as one spread. `schiffmann flugbuch.webp` is an EASA powered-aircraft logbook (SEP, Night and IFR columns), usable only as a rough reference for a general EASA template. Recorded 2026-10-23, to build later.

**Layout:** landscape A5 pages, 10 rows each, so the open spread is about 420 × 148 mm and does not fit A4.

- **Left page:** Lfd. Nr. · Jahr above Tag · Flugzeug (Muster, Kennzeichen) · Besatzung (Verantwortlicher Luftfahrzeugführer (PIC), Begleiter) · Startart · Ort (Start, Landung). Below the table: "Unterschrift des Piloten für die Richtigkeit der Eintragungen".
- **Right page:** Uhrzeit UTC (Start, Landung) · Flugzeit (Gesamtzeit, PIC-Zeit, Dual-Zeit, FI/FE-Zeit, each in h and min) · Strecke in km · Anzahl Landungen · Bemerkungen / Bestätigungen. "Überträge" (brought forward) across the top of the time columns, and "Gesamtzeit dieser Seite" and "Total" at the foot.

**What the engine needs first:**

1. **Arrival place:** a field that prints the landing airfield or place, and the departure airfield when the flight ended where it began. Today `landing_place` prints only with the Place setting on and is blank for same-place flights. GAus (Appendix G) also asks for departure and arrival.
2. **Landings count:** a column with 1 per flight, totalled.
3. **UTC times:** times are stored as local clock times, so printing UTC means converting with the phone's time zone. That is right at home, but wrong for a trip flight in another zone.
4. **Two PDF pages per spread:** a page-break column, so the left page's columns go on one PDF page and the right page's on the next, each half with its own totals rows. GFA-style could then also print as two A5 pages.
5. **Four time columns:** Gesamtzeit (every role), PIC-Zeit, Dual-Zeit and FI/FE-Zeit (instructor), each split into h and min. The role mapping is to be decided. Under EASA rules FI time is also PIC time, so one flight may land in two columns, which the engine already allows.
6. **Not recorded by the app:** Begleiter (the other crew member) and Strecke in km print as blank columns.
**Template format (version 1):** a JSON object with `format` set to `soarlog-pdf-template` (templates saved with the earlier `soarlogs-pdf-template` still load), `version` (1), `name`, and:

- `page`: `size` (A4, A5, LETTER, or CUSTOM with `width_mm` and `height_mm`) and `orientation` (portrait or landscape).
- `margins_mm`: `top`, `bottom`, `left`, `right`. `font_size` in points (4 to 20) and `rows_per_page` (1 to 200).
- `header`: `title` (left out: the app's "Pilot logbook" in the pilot's language; an empty string prints none) and `show_pilot` (the profile name, the date of birth when set, and the identifiers).
- `labels`: optional `brought_forward`, `page` and `carried_forward` text for the totals rows; left out, the app's own text.
- `columns`, in order, each with `field` and optional `width` (relative), `title` (heading lines; left out, the app's heading), `align` (start, center or end) and `total`.
  - `field` is one of: `log_no`, `date`, `glider` (registration and type), `registration`, `glider_type`, `airfield`, `place` (airfield and club), `club`, `launch_type`, `role`, `pic`, `duration` (every flight), `time` (only the roles in `roles`), `launch_time` and `landing_time` (printed only with the Times setting), `landing_place` (only with the Place setting), `notes`, `witness` (the witness's name and number for a witnessed flight whose seal still matches, while Witness sign-off is on; otherwise empty), `blank` (an empty ruled column, such as a signature) and `gap` (unruled space, such as the fold of a spread).
  - A `time` column lists its `roles` (PIC, STUDENT, INSTRUCTOR, COACH, MUTUAL\_PIC, MUTUAL) and sets `instruction` to `never`, `always`, `when_pic` or `when_not_pic` to say whether Instructor and Coach time goes there, following the Setting that counts them toward PIC.
  - `split_hm` prints Hrs and Min sub-columns, as in a printed book, when hours are shown as H:MM. Time columns are totalled unless `total` is false.
- Unknown fields are ignored. A file with another `format`, or a newer `version`, is refused, and so is one with a missing name, no columns, a `time` column without roles, or an unreadable page size or margins.

## Witness sign-off

A witness, such as an instructor, confirms flights in the app with a name, an optional licence or membership number, and a photo of their face. Each witnessed flight carries a seal, so a later edit to a signed field shows. The full design, its limits and the exact seal text are in `docs/Witness_Sign-Off.md`; this section is the summary (adopted and built 2026-10-23).

- **Setting:** Witness sign-off, off by default and backed up. Turning it off hides every witness screen, mark, filter, CSV column and PDF entry, and deletes nothing.
- **Signing:** from a day header in the Flights list (the day's unwitnessed flights start ticked) or from a flight's witness card. The witness types a name and optionally a number, or taps an earlier witness; reads what is stored and why; takes a photo with the phone's own camera app; and ticks the consent line. One sign-off covers the ticked flights, and each gets its own seal.
- **Required:** the name and the photo, because the photo is the evidence of who witnessed. The number is optional. A witness matching the pilot profile's name or any of its numbers is refused. On Student flights the name is pre-filled from the PIC when all ticked flights share one, with a warning if the witness is someone else.
- **Photo:** taken through the system camera, so no CAMERA permission. Turned upright, scaled to 200 pixels on its longest side and re-encoded as JPEG (quality 70, falling back to 55 and 40 to stay within 25 KB), which drops all EXIF data, location included. The camera's original is deleted at once. Stored in the sign-off row.
- **Seal:** SHA-256 over the flight's log number, date, duration, glider, airfield, launch type, role, PIC, times and landing, plus the witness's name, number, signing time and photo hash. Notes, club, release height and P2 are not signed. The status (Witnessed, Changed since witnessed, Cannot verify for an unknown seal version) is worked out whenever it is shown and never stored.
- **Wording:** the screen shows "Your name, the number if given, the time of signing and a small photo of your face are kept with these flights in this logbook on this phone and in its backups. They show who witnessed the flights, and let the app notice a later change." The consent line is "I witnessed these flights and agree that my name, number and photo are stored with them in this logbook."
- **Flight form:** a witness card shows the name and number, the signing date (with "N days after the flight" when later), the thumbnail and the status, with Witness again, Remove photo and Remove witness mark. Saving a change to a signed field of a flight that still matches its seal first asks "This flight was witnessed by X. Changing it will mark it as changed since witnessed."
- **Removal:** Remove photo deletes the photo and keeps its hash, so the seals stay valid. Remove witness mark detaches the witness from one flight. A sign-off that no live flight uses is deleted with its photo, also after a flight is deleted, witnessed again, or removed by Undo last import, Restore or Merge.
- **Endorsements (added 2026-11-04):** an endorsement is witnessed on its own from its screen, with the same name, number, photo and consent, and wording that names the endorsement. Its seal is separate from the flight seal (see Logbook endorsements). A sign-off is cleaned up once no live flight and no live endorsement uses it.
- **Exports:** the backup carries the sign-offs, with the photos as image files in the zip (Appendix B). The flights CSV and the PDF's `witness` column show the witness only for flights whose seal still matches (Appendix C, Templated PDF creation). Nothing is ever uploaded, including to WeGlide.
- **Privacy:** the feature is opt-in, the photo is small and local, the pilot can delete it at any time (for example at the witness's request), and a backup can leave the photos out. Android Auto Backup copies the database, photos included, as for the rest of the logbook; a pilot who wants nothing on Google turns Auto Backup off. The seal detects edits but has no secret, so it is not proof of identity.

## Logbook endorsements

Endorsements from the paper logbook's pro-forma pages or inserts, such as winch launch, aerotow, self-launch and flight reviews, kept with a picture of the page. The full design is `docs/Endorsements.md`; this section is the summary (agreed 2026-11-04).

- **Record:** a type (free text, required), the date on the page, and an optional image. There is no expiry date, no flight link, no instructor field (only a witness sign-off names the instructor), and no CSV export.
- **Where:** a section below the Totals grid, newest first, not filtered, with an Add button. Each row shows a thumbnail or "No image", the type, the date and, while Witness sign-off is on, the Witnessed, Changed or Cannot verify mark.
- **Screen:** type, date, the image with Take photo, Choose image and Remove image, a full-screen view with pinch zoom, the witness card while the Setting is on (after the first save), and Delete. Changing a witnessed endorsement whose seal still matches asks first, as for flights.
- **Image:** from the phone's camera app or the system photo picker, so no CAMERA or storage permission. PDFs are not accepted; a screenshot or photo of one is. Turned upright, scaled to 1600 pixels on its longest side and re-encoded as JPEG at quality 85, then 75 and 65, aiming for 500 KB with 1 MB as the hard limit, which drops all EXIF data. Kept in its own table, so lists never load image bytes and every row stays well inside the 2 MB a row can be read back with. The images go to Android Auto Backup with the database.
- **Seal:** the flight seal's text rules over `seal_version`, `record` (always `endorsement`), `type`, `date`, `image_sha256`, `witness_name`, `witness_identifier`, `signed_at` and `photo_sha256`, with its own version numbers. Replacing or removing the image shows Changed; a backup without images keeps the seal valid.
- **Exports:** the backup carries endorsements and their images (Appendix B). The logbook PDF prints them after the last flight page, always and unfiltered (Templated PDF creation).

## Appendix A: Database schema

The appendices hold proposed defaults written while preparing this spec for implementation, and an implementer should ask before departing from them. Primary keys are UUID strings (except opening\_balance, keyed by role, and airfield\_club, with a composite key), dates are ISO text (YYYY-MM-DD), and instants are epoch milliseconds in UTC. Tables with a tombstone have `deleted_at`, null for live rows.

| Table | Columns | Constraints and indexes |
| --- | --- | --- |
| flight | id, log\_no (integer, required), date (text, required), duration\_minutes (integer, 1 to 1440), glider\_id, airfield\_id, club\_id (nullable), launch\_type\_id, role (text, required), pic\_name (text, required, non-blank), p2\_name (text, nullable, added in schema version 7), launch\_time (text HH:MM, nullable), landing\_time (text HH:MM, nullable), landing\_airfield\_id (nullable), landing\_place (text, nullable), release\_height (integer 0 to 99999 with no unit, nullable, added in schema version 6), notes (nullable), source (MANUAL, IGC, CSV, or OGN from schema version 5), import\_batch\_id (nullable), updated\_at, deleted\_at, witness\_signoff\_id (nullable), witness\_seal (text, nullable) | Unique index on `log_no` for live rows. Indexes on date, glider\_id, airfield\_id, club\_id, role, import\_batch\_id and witness\_signoff\_id. Foreign keys restrict deletion. The two witness columns are set together or both null (added in schema version 3). |
| glider | id, registration, registration\_key, type (text, empty allowed for stubs), weglide\_aircraft\_id (integer, nullable), logbook\_total\_minutes (integer, nullable), logbook\_total\_flights (integer, nullable), logbook\_total\_date (text YYYY-MM-DD, nullable), incomplete, archived, import\_batch\_id (nullable), updated\_at, deleted\_at | Unique index on `registration_key` for live rows. The key is the registration lower-cased with spaces and hyphens removed and nothing else changed, so `?` stays valid. The logbook total minutes and date are set together, and the flights count is optional and may be removed later. |
| airfield | id, name, name\_key, latitude, longitude, elevation\_m, match\_radius\_m (null means the default), default\_club\_id (nullable), default\_launch\_type\_id (nullable), incomplete, archived, import\_batch\_id (nullable), updated\_at, deleted\_at, code (text, nullable) | Unique index on `name_key` (trimmed, lower-cased) for live rows. `code` (added in schema version 5, for OGN import) is optional, usually the ICAO code but any text, stored trimmed in capitals, with a unique index for live rows; airfields without a code never clash. Incomplete means no coordinates. `elevation_m` is an addition to the data model, used to pre-fill a new airfield from an IGC file. The two defaults are foreign keys that restrict deletion, added in schema version 2. `default_club_id` must be one of the airfield's linked clubs and is cleared when that link is removed. |
| club | id, name, name\_key, updated\_at, deleted\_at | Unique index on `name_key` for live rows. |
| airfield\_club | airfield\_id, club\_id | Composite primary key. Rows are deleted outright when links change, and the airfield's `updated_at` is bumped, so a Merge treats the link set as part of the airfield. |
| launch\_type | id, name, name\_key, sort\_order, archived, updated\_at, deleted\_at | Seeded with Aero, Winch, Self and Auto using fixed UUIDs derived from the names, so a restore into a fresh install cannot duplicate them. |
| opening\_balance | role (primary key), as\_of\_date, minutes, flights, updated\_at | Exactly six rows, one per role, created with zeros on first run. The migration to schema version 7 adds the MUTUAL\_PIC row, with zeros. |
| import\_batch | id, created\_at, file\_name, flight\_count | Used by Undo last import, which removes the flights, stubs and batch row. |
| witness\_signoff | id, witness\_name, witness\_identifier (nullable), signed\_at, photo (JPEG BLOB, nullable), photo\_sha256 (nullable), photo\_removed, seal\_version, consent\_confirmed, updated\_at, deleted\_at | Added in schema version 3. The name is non-blank and consent true; both rules and the 100 KB photo limit are kept in the repository, not in SQL. Name and number are never edited after signing. A photo is required when signing, so `photo` is null only after Remove photo or a backup without photos, and the hash stays. Deleting a sign-off leaves a tombstone without its photo. A sign-off covers flights or one endorsement; for an endorsement, `seal_version` numbers the endorsement seal. |
| endorsement | id, type, date (text), image\_sha256 (nullable), witness\_signoff\_id (nullable), witness\_seal (text, nullable), updated\_at, deleted\_at | Added in schema version 4. Indexes on date and witness\_signoff\_id, and a foreign key to the sign-off that restricts deletion. The type is non-blank and the two witness columns are set together, both kept in the repository. `image_sha256` without an image row means the image was left out of the backup it came from. |
| endorsement\_image | endorsement\_id (primary key), image (JPEG BLOB) | Added in schema version 4. At most 1 MB and matching the endorsement's hash, kept in the repository. No foreign key, so Merge and Restore can replace endorsement rows and leave unchanged images in place; the image is deleted with its endorsement. |

**Notes**

- Roles are stored as the text names PIC, STUDENT, INSTRUCTOR, COACH, MUTUAL\_PIC (from schema version 7) and MUTUAL, which is Mutual-P2 on screen.
- Room's index annotation cannot express a WHERE clause, so the partial unique indexes are created with raw SQL in the database callback, both on creation and on every open. Room's schema validation after a migration rejects indexes it does not know (confirmed on a device on 2026-10-20), so every migration drops the partial indexes first and the open callback recreates them. Test that they enforce uniqueness.
- Settings live in DataStore: `hours_display` (HM or DECIMAL), `instruction_counts_as_pic` (boolean), record\_landing\_place (boolean), record\_times (boolean), `record_release_height` (boolean, added 2026-12-04), pilot\_name (text), pilot\_identifiers (a list of label and value pairs), `pilot_date_of_birth` (YYYY-MM-DD, optional, added 2026-12-08), `backup_after_changes` and `backup_after_days` (integers, 0 for off) and `witness_signoff` (boolean) are backed up. `default_glider_id` and `default_airfield_id` (IDs, nullable, added 2026-10-25) are backed up too. `backup_folder_uri`, `last_backup_at`, `first_run_done` and `backup_images` (boolean, default true; `backup_witness_photos` until 2026-11-04) are specific to the device and are not.
- The WeGlide ID and date of birth are encrypted with an AES-GCM key held in the Android Keystore, in a file in the no-backup folder. The AndroidX security-crypto library was not used because it is deprecated in favour of the Keystore directly (checked 2026-10-22).
- Totals use `SUM(duration_minutes)` and `COUNT(*)` per role over live flights with the active filters. With no filter active, the opening balance is added. Combined counts each flight once. The PIC row always includes Mutual-PIC flights, and when the Settings option that counts instruction as PIC is on, Instructor and Coach flights too.

## Appendix B: Backup format

The backup is a zip (format version 3, 2026-11-04, docs/Endorsements.md; version 4 from 2026-11-10; version 5 from 2026-12-04; version 6 from 2026-12-29), named `glider-logbook-<yyyyMMdd-HHmmss>.zip`:

- **`backup.json`** first, compressed: one UTF-8 JSON object whose top level holds the manifest fields and one array per table. Field names match the schema columns, with timestamps written as ISO 8601 UTC strings.
- **`images/<sha256>.jpg`** after it, stored without compression and in name order: each witness photo and endorsement picture, named by the hash its record carries, so an image used twice is stored once. With Include images off there are none.

```
{
  "format": "glider-logbook-backup",
  "format_version": 3,
  "exported_at": "2026-10-18T09:47:00Z",
  "app_version": "1.0.0",
  "contains_images": true,
  "launch_types": [ ... ],
  "clubs": [ ... ],
  "airfields": [ { "id": "...", "name": "YMBT", "club_ids": ["...", "..."], ... } ],
  "gliders": [ ... ],
  "flights": [
    {
      "id": "...", "log_no": 340, "date": "2026-10-17",
      "duration_minutes": 271, "glider_id": "...", "airfield_id": "...",
      "club_id": "...", "launch_type_id": "...", "role": "PIC", "pic_name": "...",
      "notes": null, "source": "CSV", "import_batch_id": null,
      "updated_at": "2026-10-18T09:47:00Z", "deleted_at": null,
      "witness_signoff_id": null, "witness_seal": null
    }
  ],
  "witness_signoffs": [
    {
      "id": "...", "witness_name": "...", "witness_identifier": null,
      "signed_at": "2026-10-18T09:47:00Z", "photo_sha256": "...",
      "photo_removed": false, "seal_version": 1, "consent_confirmed": true,
      "updated_at": "2026-10-18T09:47:00Z", "deleted_at": null
    }
  ],
  "endorsements": [
    {
      "id": "...", "type": "Winch launch", "date": "2024-03-02", "image_sha256": "...",
      "witness_signoff_id": null, "witness_seal": null,
      "updated_at": "2026-11-04T09:47:00Z", "deleted_at": null
    }
  ],
  "opening_balances": [ ... ],
  "import_batches": [ ... ],
  "settings": { "hours_display": "HM", "instruction_counts_as_pic": false }
}
```

- **Stable output:** arrays are sorted by `id` (opening balances by role), keys are written in a fixed order, and `backup.json` is indented with two spaces, so an export, import and export round trip produces an identical `backup.json` and the same images. The zip's own bytes need not match.
- **Reading:** the picked file is copied to the cache and opened as a zip, so `backup.json` is checked before any image is read. Only `backup.json` and `images/<64 lower-case hex>.jpg` named by a record are read, and nothing is extracted to a path built from an entry name. Sizes are counted while reading, not trusted from the zip: `backup.json` at most 50 MB, a witness photo 100 KB, an endorsement picture 1 MB.
- **Contents:** archived records and tombstones are included. Each airfield carries its club IDs in place of the link table. Credentials and device-specific settings are excluded. Flight objects also carry launch\_time, landing\_time, landing\_airfield\_id and landing\_place (null when unused), from version 5 `release_height` (null when unused), and from version 6 `p2_name`, after `pic_name` (null when none), and the settings object carries record\_landing\_place, record\_times, `record_release_height` (from version 5), backup\_after\_changes, backup\_after\_days, pilot\_name and pilot\_identifiers, and `pilot_date_of_birth` (YYYY-MM-DD or null, added 2026-12-08). The date of birth did not change the format version (pilot's decision, 2026-12-08): an older app ignores the key and restores everything else, the date being easy to enter again, and an unreadable date is dropped rather than refusing the file. Airfield objects also carry default\_club\_id and default\_launch\_type\_id, and from version 4 `code` (null when none). Two live airfields with the same code refuse the file, as two with the same name do.
- **Version rules:** a file whose `format` differs from the name above is refused, and a `format_version` newer than the app supports is refused with a clear message. Unknown fields are ignored. Versions 1 and 2 were single .json files (version 2, 2026-10-23, added the witness data with base64 photos). They are no longer read (pilot's decision, 2026-11-04): such a file is refused with the last app version that restores it, to install, restore and then update. Later zip versions are upgraded step by step. Version 4 (2026-11-10, OGN import) adds the airfield `code` and the flight source OGN; the 3 to 4 upgrade only sets the version, since a version 3 file has no codes. An app that knows only version 3 refuses a version 4 file instead of dropping codes. Version 5 (2026-12-04) adds the flight `release_height` and the setting `record_release_height`; the 4 to 5 upgrade only sets the version, since a version 4 file has no release heights. Version 6 (2026-12-29) adds the flight `p2_name` and the role MUTUAL\_PIC; the 5 to 6 upgrade adds a zero MUTUAL\_PIC opening balance dated 1970-01-01T00:00:00Z, the oldest time, so a Merge never puts it over a real one.
- **Witness data:** a sign-off's photo is the image named by its `photo_sha256`, absent when removed, deleted, or left out by Include images. `contains_images` is true when the zip holds any image.
- **Endorsements:** the `endorsements` array follows `witness_signoffs`. The picture is the image named by `image_sha256`. An endorsement needs a type and a readable date; a bad or missing picture is left out and listed, keeping the hash, and one whose sign-off is missing loses its witness mark and is listed. The settings object also carries `witness_signoff`, and `default_glider_id` and `default_airfield_id` (added 2026-10-25, null when unset; an older version 2 file without it restores with no default).
- **Witness import checks:** a sign-off with no name, no consent, an unreadable time or a duplicate id refuses the file like any other problem. A photo that is unreadable, not a JPEG, over 100 KB or not matching its name, or missing from a file that says it holds images, is left out and reported, and the sign-off kept. A flight whose sign-off is missing (or deleted while the flight is live), or with only one of its two witness fields, keeps its data, loses both fields and is reported. Every seal is rechecked, and the Restore or Merge dialog shows how many witnessed flights are verified, changed since witnessed and cannot be verified. A mismatch never blocks the import.
- **Restore and Merge:** Restore requires an empty database. Merge matches by `id`, the newer `updated_at` wins (opening balances match by role), tombstones are respected, and a `log_no` collision between different flights is listed and blocks the commit until resolved. Sign-offs and endorsements match by `id` too. Images are not part of the records: on commit, a sign-off whose photo was not removed, and a live endorsement with a hash, take the image with that hash from the file or from this phone, so merging a backup without images never loses them and merging a full backup fills them in. An endorsement picture that did not change stays in place without being read. A newer flight or endorsement brings its own seal, which then shows whether it still matches.

## Appendix C: CSV formats

All files are UTF-8 with a comma delimiter, a single header row, and RFC 4180 quoting (fields containing commas, quotes or line breaks are quoted, with inner quotes doubled). Export writes a UTF-8 byte order mark so spreadsheets read accented names correctly, and import accepts files with or without one. Header names are matched ignoring case and surrounding spaces, blank rows are skipped, and unlisted columns are ignored with a warning on the summary screen.

**flights.csv** (export column order: log\_no, date, glider, airfield, club, launch\_type, role, pic, p2, duration, launch\_time, landing\_time, landing\_airfield, landing\_place, release\_height, notes, then witnessed\_by and witnessed\_on while Witness sign-off is on)

| Column | On import | Format |
| --- | --- | --- |
| log\_no | Optional | Positive integer. See the log number rules above. A number held by a live flight is offered as Skip existing or Overwrite (see Overwriting existing flights). |
| date | Required | YYYY-MM-DD |
| glider | Required | Registration, matched ignoring case, spaces and hyphens. |
| duration | Required | H:MM (minutes may exceed 59, so 1:75 is valid) if it contains a colon, otherwise whole minutes. At least one minute. Export writes H:MM. A bare number means whole minutes here, unlike the flight form, where 324 means 3:24. |
| airfield | Required | Airfield name, matched ignoring case after trimming. |
| role | Required | PIC, STUDENT, INSTRUCTOR, COACH, MUTUAL\_PIC or MUTUAL (Mutual-P2 on screen) |
| launch\_type | Prompted if missing or blank | A launch type name, matched ignoring case. |
| club | Optional | Club name. A club that doesn't exist is created and linked to the airfield. A blank cell leaves the club unset, even for an airfield with several clubs. |
| notes | Optional | Free text. |
| pic | Required on STUDENT and MUTUAL rows | The pilot in command's name. A blank cell on a PIC, INSTRUCTOR, COACH or MUTUAL\_PIC row can take the profile name. The profile's own name on a STUDENT or MUTUAL row is a warning. |
| p2 | Optional | The P2's name, on INSTRUCTOR, COACH and MUTUAL\_PIC rows. Blank there is a warning. A name on any other row is an error, except the profile's own, which is dropped. |
| launch\_time, landing\_time | Optional | HH:MM, local 24-hour. Landing after launch. |
| landing\_airfield | Optional | An airfield name, matched like `airfield`. Not with landing\_place. |
| landing\_place | Optional | Free text. Not with landing\_airfield. |
| release\_height | Optional | A whole number with no unit, digits only, 0 to 99999. Export writes the number, blank when unset. |
| witnessed\_by, witnessed\_on | Ignored, with no warning | Export only, while Witness sign-off is on: the witness's name with the number in brackets, and the signing date (YYYY-MM-DD, the phone's time zone), filled only for a flight whose seal still matches. Import never creates a witness mark, so a spreadsheet cannot witness a flight. |

**gliders.csv:** `registration` (required), `type` (required), `weglide_aircraft_id` (optional positive integer), `weglide_aircraft_name` (written on export for readability, ignored on import), and `archived` (optional).

**airfields.csv:** `name` (required), `code` (optional, added 2026-11-10; a row whose code another airfield already uses, here or earlier in the file, is skipped and reported, as a repeated name is), `latitude` and `longitude` (optional decimal degrees), `elevation_m` (optional integer), `match_radius_m` (optional integer), `clubs` (optional, club names separated by semicolons) and `archived` (optional).

**archived** (both files, added 2026-10-23): `yes`, `no` or blank, ignoring case, blank meaning not archived. Export writes `yes` or blank. A pilot can import a whole region's airfields archived and un-archive only those in use, which keeps the dropdowns short. As with every column, an existing glider or airfield is skipped, so importing does not change its archived flag.

**Behaviour**

- A glider or airfield row whose key already exists, in the logbook or earlier in the file, is skipped and reported, never updated. Airfields without coordinates are flagged incomplete.
- Role and launch type values match ignoring case. A blank club cell is filled only when the airfield ends up with exactly one club.
- A flights import first resolves gliders and airfields, offering stubs and the "use existing…" choice for unmatched names, then asks about the launch type and log number defaults if needed, then commits everything in one transaction tagged with a batch ID.
- Errors are listed as file, row (the header is row 1), column, the value found and what was expected, for example `Row 14, date: found 18/10/26, expected YYYY-MM-DD`. Show up to 200 errors, then a count of the rest.

**Optional columns for the Settings:** `launch_time` and `landing_time` (HH:MM, local 24-hour), `landing_airfield` (an airfield name, with unknown names handled like other unmatched airfields) and `landing_place` (free text). `release_height` (a whole number, 0 to 99999, with no unit). Setting both landing columns on one row is an error, and a landing time must be after the launch time. The duration column stays required.

**PIC column:** `pic` holds the name of the pilot in command. If the column is missing or some cells are blank, the import screen offers once to use the pilot profile name for the rows whose role is PIC, INSTRUCTOR, COACH or MUTUAL\_PIC. A blank cell on a STUDENT or MUTUAL row fails with its row number.

## Appendix D: IGC parsing parameters

The record layouts below were checked on 2026-10-21 against Appendix A of the FAI IGC technical specification (January 2026, AL10): A2.5.4 gives HFDTE as the UTC date of the first valid fix, the H record list gives `HFDTEDATE:DDMMYY,NN` (NN is the flight number of the day) and `HFGIDGLIDERID:`, and A4.1 gives the B record layout, with A for a 3D fix and V for a 2D fix or no GNSS data. The numeric defaults are proposals, kept as named constants in one place so they can be tuned against real files.

**Parsing**

- **Date:** the HFDTE header carries DDMMYY (a newer form is `HFDTEDATE:DDMMYY,NN`), with the two-digit year read as 20YY. This is the UTC date of the first fix.
- **Fixes:** B records give the UTC time as HHMMSS, latitude as DDMMmmmN or S, longitude as DDDMMmmmE or W (minutes in thousandths), a validity flag, and pressure and GNSS altitudes. Use only fixes marked valid (A) and use GNSS altitude. When a fix time is earlier than the one before, add a day.
- **Speed:** the haversine distance between consecutive valid fixes divided by the time between them. Pairs more than 60 seconds apart are skipped.

**Detecting a flight**

- **Start:** ground speed at or above 50 km/h held for 10 seconds. The segment starts at the first fix of that run.
- **End:** ground speed below 50 km/h held for 30 seconds. The segment ends at the first fix of that run.
- **Guards:** the segment must last at least 30 seconds and climb at least 50 m above its starting altitude at some point. The threshold is low because the pilot's logbook contains one-minute cable-break flights.
- **Known weakness:** in a strong headwind a glider's ground speed can drop below 50 km/h in flight. If real files show false endings, add a condition that the low speed coincides with being close to the ground.
- **Measured against the sample files (2026-10-21):** compared with another IGC reader, the speed rule puts launch 3 to 6 seconds earlier and landing 17 to 36 seconds later, so durations run 20 to 42 seconds longer. All six files are within the one-minute tolerance, but two round to one minute more. The traces show the cause. The other reader's landing comes about 12 seconds before touchdown, with the glider still about 40 m up. The speed rule's landing comes at the end of the ground roll, about 20 seconds after touchdown. Systems define launch and landing differently, so the speed rule stays for now.

**Other ways to find launch and landing (not built)**

These are options to weigh if the speed rule proves unsuitable. Any of them can be combined with the speed rule, which would still find the segments.

- **Touchdown by height:** after the speed rule finds the end of the ground roll, step back to the first fix where GNSS altitude has settled within a few metres of the final ground altitude. This gives touchdown rather than the end of the roll. Lift-off can be found the same way, as the first fix that climbs a few metres above the ground altitude at the start.
- **Speed with height above the ground:** require the low speed to coincide with being near the launch or landing ground altitude. This also deals with false endings in a strong headwind.
- **Airspeed:** use the true airspeed (TAS) extension that some recorders, including LXNAV, add to B records, declared in the I record. Airspeed is unaffected by wind, but not every recorder writes it.
- **Engine noise and propulsion:** the ENL and MOP extensions mark engine running. They do not mark launch or landing, but would be needed to tell a self-launch's climb from soaring.
- **Recorder flight markers:** some recorders log their own takeoff and landing events, in proprietary L records. These are not part of the IGC standard and vary by maker.
- **Different thresholds:** a higher speed or longer hold moves both ends. It risks missing the short cable-break flights the current thresholds were set for.

**Results**

- **Duration:** landing time minus launch time, rounded to the nearest whole minute, with a minimum of one minute.
- **Flight date:** the launch instant converted to the device's timezone, taking its calendar date.
- **Preview:** launch and landing times in local time, as HH:MM, for checking, and stored in the flight only when the Times setting is on.
- **Several segments:** listed with local launch time and duration. Each is imported separately and takes the next log number in turn.

**Matching**

- **Airfield:** measure from the launch point, which is the first fix of the segment, to each airfield with coordinates. The default match radius is 1000 m, overridden by `match_radius_m` where set. Choose the nearest airfield within its radius and list others in range with their distances. With no match, offer to create one, pre-filled with the launch coordinates and the fix altitude as the elevation.
- **Glider:** compare the glider ID header (`HFGIDGLIDERID`) with the glider registration key. If nothing matches, compare it again without its nationality prefix, the text before the first hyphen, so `VH-FQM` finds a glider entered as `FQM`. If there is still no match, the pilot chooses. The glider type header is ignored. The prefix rule was added 2026-10-21, because the pilot's gliders are entered without `VH-`.

**Landing place (when the Place setting is on):** compare the landing fix, the last fix of the segment, with the launch airfield. Inside its radius, leave the landing place blank. Inside another airfield's radius, preselect that airfield. Otherwise pre-fill the free-text landing place with the coordinates, for example -36.7842, 147.1700, for the pilot to rename. No create-airfield prompt is shown for landings.

**Tests:** keep a handful of the pilot's own IGC files in the repository with the date and duration written in the logbook for each, and assert that the parser agrees to within a minute.

## Appendix E: WeGlide client

All WeGlide code sits behind one interface with a fake implementation for tests. The base URL is a single constant, `https://api.weglide.org`, with `GET /v1/aircraft` and `POST /v1/igcfile`. The pilot supplied both paths, and the shared host is an assumption to check with a first real call.

- **Headers:** every request sends a browser-style `User-Agent` that names the app, `Mozilla/5.0 (Linux; Android) SoarLog/<version>` (`soarlogs/<version>` until the rename on 2026-10-23; the renamed form was confirmed by a manual upload on 2026-10-27). WeGlide's firewall (an AWS load balancer) refused `soarlogs/0.1.0 (Android)` and `soarlogs/0.1.0` with an empty 403 on 2026-10-21, while it accepted this form, a plain browser string and `XCSoar/7.44`. WeGlide only makes an allowance for an app once it has 1,000 users (pilot's enquiry, 2026-10-21), so the browser-style form stays. Do not change it back to the plain form.
- **Aircraft list:** GET with no credentials. The response is a JSON array whose entries have `id`, `name`, `kind`, `sc_class` and `dmst_index`. Skip entries without a numeric `id` and a string `name`. The app ships with a copy of the list (`assets/weglide-aircraft.json`, from WeGlide, redistribution confirmed by the pilot) and uses it until the pilot taps Update in Settings. An update saves the raw response in app-private storage, which then replaces the bundled copy, and keeps the list in use if it fails or returns nothing usable. There is no automatic refresh, because new types are rare. Settings shows the number of aircraft and the date of the last update.
- **Search:** lower-case both strings, remove accents, and remove everything except letters and digits. Rank exact matches first, then starts-with, then contains, ties by name. Show the name with its `kind` and `sc_class` exactly as returned.
- **Picking:** store the ID on the glider and replace its type with WeGlide's name, after showing the confirmation line described above.
- **Upload gate:** a glider needs a `weglide_aircraft_id`, and the pilot needs the WeGlide ID and date of birth in Settings. If any is missing, prompt for it instead of failing.
- **Request:** multipart form data with `file` (the IGC bytes, with a name ending in .igc), `user_id` (digits), `date_of_birth` (YYYY-MM-DD) and `aircraft_id` (integer as text).
- **Response:** HTTP 201 means success, as in XCSoar's source. Read the first element of the returned array and show its flight `id`, `scoring_date`, `registration`, `competition_id`, `user.name` and `aircraft.name`. Any other status is a failure: show the status code and the first 300 characters of the message, and do not retry automatically. A network error shows its message and offers a retry.
- **Timeouts:** connect 15 seconds, read and write 60 seconds.
- **Safety:** HTTPS only and never log the credentials. The IGC file is one of the received files, kept only until it expires (see WeGlide upload).
- **Testing:** automated tests use a mock server. Real uploads are a manual test with the pilot's own account, run sparingly because WeGlide describes its API as not finalised.

## Appendix F: Project setup and tests

- **Identity:** the app name is SoarLog and the package ID is `io.github.jgfyyvzss.soarlog`. Both were renamed on 2026-10-23 from soarlogs and `io.github.jgfyyvzss.gliderpilotlog` (confirmed 2026-10-19), with the GitHub repository, now `Jgfyyvzss/SoarLog`. The new package ID installs as a separate app, so the logbook moves across with Back up and Restore.
- **Release APK name:** a release build also saves its APK as `app/build/outputs/named_apks/release/SoarLog-<versionName>-release.apk`, through an `androidComponents.onVariants` task in `app/build.gradle.kts` (AGP 9 removed the old rename; added 2026-10-23).
- **APK size (2026-11-30, pilot's decision):** the release build runs R8 with code and resource shrinking (`proguard-rules.pro` holds any app rules; the libraries bring their own), and only English and German resources are packed (`localeFilters` in `app/build.gradle.kts`; a new language is added there with its `values-*` folder). Before, the release APK was 16.6 MB, nearly all unshrunk code. Each release's `mapping.txt` is kept to read crash reports. The icon's source picture `SoarLogIco.png` moved from the app's assets to `docs/`, beside `SoarLogIco.xcf`. A release build needs a full run-through on the phone after this change, since R8 problems only show in release builds.
- **Android versions:** propose a minimum of API 26 (Android 8.0), which has the java.time classes built in, pending the decision listed below. Use the current stable compile and target versions at project start.
- **Stack:** Kotlin, Jetpack Compose with Material 3, Navigation Compose, Room with KSP and its Paging integration, DataStore (Preferences), WorkManager for scheduled exports, kotlinx.serialization for JSON, and OkHttp for HTTP. Use the latest stable releases at project start, pinned in a version catalogue, and check them against the official documentation. CSV needs only a small RFC 4180 reader and writer in the core package.
- **Layout:** one Gradle module with `core` (pure Kotlin, no `android.*` imports), `data` (Room, DataStore, files) and `ui` packages. A `testdata` folder holds the pilot's glider table, an anonymised flights CSV and a few real IGC files.
- **Permissions:** INTERNET, for WeGlide, and the Bluetooth permissions described in the LXNAV section. No CAMERA permission: the witness photo and endorsement pictures come from the system camera app through a file-provider address in the app's cache, and chosen pictures from the system photo picker. Files are read and written through the system document pickers, with a persisted tree permission for the backup folder, so no storage permissions are needed.
- **Scheduled backups:** after each saved change, if at least the set number of changes (default 20) or days (default 7) have passed since the last export, enqueue a one-time WorkManager job. Changes are counted from `updated_at`, so no counter is stored. The Home screen nudges when there are flights and the last backup is more than 7 days old or missing. Keep the last 5 files, named glider-logbook-YYYYMMDD-HHMMSS.zip (10 .json files until 2026-11-04).
- **Display:** dates use the device locale's short format, durations use the Settings choice, Material dynamic colour is used, dark mode follows the system, and rotation must not lose form state. Touch targets are at least 48 dp.
- **Languages:** the UI is English for the first releases, with German and then French to follow, in that order. Every piece of text the pilot sees lives in string resources, plurals included. The `core` package returns message keys with arguments instead of English sentences, and the UI turns them into text. Roles are stored as their enum names and the seeded launch types are shown in the device language until the pilot renames them. Stored names (gliders, airfields, clubs, renamed launch types), the CSV column names and values, the JSON backup format and the IGC data stay the same in every language. Added 2026-10-21. With German added (2026-10-23), the build generates the language list from the `values-*` folders (`generateLocaleConfig`, default English named in `res/resources.properties`), so Android 13 and later offer the app in the system's per-app language setting. Android 12 and earlier follow the phone's language; an in-app picker for them is not built.

## Appendix G: GAus MOSP logbook requirements
7.9 Pilot personal logbook
7.9.1. All pilots must keep a personal logbook in which to record the following information:
(a) the person’s name and date of birth.
(b) the person’s Gliding Australia membership number.
(c) name(s) of pilot-in-command (PIC);
(d) date of flight;
(e) place of departure and arrival;
(f) type/model and registration of the sailplane;
(g) total time of flight;
(h) launching method
(i) accumulated total time of flight;
(j) details on pilot function, namely PIC including solo, dual or as Flight Instructor; and
(k) operational conditions (e.g. aerobatics).

**Tests**

- **Plain JVM:** duration arithmetic including overflow and the form's digit entry for durations, times and the release height, CSV parsing and the error messages, a JSON export-import-export round trip that must be identical, the IGC parser against the sample files, the WeGlide search normalisation and ranking, and for witness sign-off the seal against fixed test vectors, the sign-off checks, the photo scaling and orientation rules, the backup import checks and merge, and the CSV and PDF witness columns. The pilot's date of birth (`PilotProfileTest` and `BackupCodecTest`, 2026-12-08): reading a stored date and dropping a bad one, the PDF pilot line, the WeGlide starting date, and the backup with and without the key. The PDF's long-text rule (`CellFitTest`, 2026-12-08): smaller on one line, two lines, a word broken inside, and the ellipsis on short and tall rows. P2 and the two Mutual roles (2026-12-29): the names after each role change (`PicNameTest`), the picking order (`PilotNamesTest`), the form's errors and warnings (`FlightRulesTest`), the totals and the filter (`FilterAndTotalsTest`), the `p2` column (`CsvTest`), the format 5 upgrade (`BackupCodecTest`), and the GFA-style columns and Remarks (`LogbookPdfTest`).
- **On a device or emulator:** the witness repository, the photo pipeline (upright, 200 pixels, within 25 KB, no location) and a backup round trip with and without photos; the Room constraints (unique `log_no` that ignores tombstones, foreign keys, partial indexes), and every migration with `MigrationTestHelper`, starting from a database that already has the partial indexes and triggers, so Room's schema validation is tested against them. The migration tests must pass before any release that changes the schema.
- **UI:** a smoke test that creates a flight, filters the list, and checks the totals.
- **Endorsements and the backup zip (2026-11-04):** the zip has JVM tests (`BackupZipTest`, with `BackupWitnessTest` and `BackupCodecTest` for version 3), written with part 1. From part 2 on, the pilot tests endorsements on the phone and no new test code is written (pilot's decision, 2026-11-04).

## Later features

OGN import and an iOS port are not planned for the first releases, but the design leaves room for both.

- **OGN import:** being scoped in `docs/OGN Flightbook import scoping.md` (from 2026-11-10). Flightbook's API, documented in its repository's API.md and confirmed against a real response, returns one airfield's day of flights by ICAO code and date, with no key. Aircraft are matched by registration, so no device ID is needed on gliders. KTrax offers a logbook API only to subscribers with an API key, limited to one automated query a minute, and is not used.
- **Delete airfield (noted 2026-11-10, not built):** today an airfield can only be archived. A Delete action on the airfield form would be offered only when no live flight uses the airfield, as departure or landing airfield, and would ask for confirmation first. The airfield becomes a tombstone, so a later Merge respects the deletion, and its name and code are free again. If it is the default airfield, that setting is cleared. Need seen when replacing airfields whose names held their codes; that one-off was done by editing a backup.
- **iOS:** the versioned JSON schema and multiplatform-capable libraries (Room, Compose) are the only preparation, and neither costs anything now.

## Build order

The first three steps give a usable logbook with safe backups before any integration is built.

1. **Schema and the flight form.** Done when the database creates with every constraint in Appendix A, airfields, gliders, clubs and launch types can be created and edited, a flight can be entered with every rule enforced (unique log number, mandatory launch type, the club rule, the pilot in command rules, H:MM duration entry with overflow), and the Room constraint tests pass.
2. **Flights list, filters, opening balances and totals.** Done when 10,000 generated flights scroll without noticeable delay, every filter works alone and combined, totals match a hand calculation with and without a filter, and the Settings choices for hours display, PIC counting, landing place and times work.
3. **JSON backup, restore and scheduled copies.** Done when an export, import and export round trip is identical, Restore into an empty database reproduces the original, Merge reports a log number collision, scheduled exports write timestamped files to the chosen folder, and first-run restore works.
4. **CSV export and import, including stubs and undo.** Done when the exports re-import cleanly, the pilot's prepared flights CSV and 14-glider table import, errors name their rows, and Undo last import removes the batch and its unused stubs.
5. **Aircraft logbook calculator.** Done when a day's flights sum correctly, unticking a flight updates hours and flights, the Other pilots row works, results match a hand calculation including overflow, the stored logbook total prefills and can be overwritten, Save new total writes the result and the flying day back, and the double-add warning appears.
6. **WeGlide aircraft list.** Done when the bundled list loads and searches, Update in Settings replaces it and keeps it on failure, picking an entry on a glider sets the ID and type after showing the change, the Gliders list marks gliders without a WeGlide type, the gliders export writes `weglide_aircraft_name`, and mock-server and fake tests cover success and failure. Moved ahead of IGC import so each glider's type is settled early.
7. **IGC import.** Done when the sample files give the logbook's date and duration to within a minute, airfield matching and the create prompt work, multi-segment files list their segments, the form is pre-filled, and an IGC file shared from another app opens the flow. Checked on the phone, including the received-files flow, 2026-10-27.
8. **WeGlide upload.** Done when mock-server tests cover upload success and failure, the upload gate prompts for anything missing, and one manual upload with the pilot's own account succeeds.
9. **LXNAV flight download.** Done when the Android transport connects to the pilot's S100, the flight list matches what the logger shows, a downloaded file has the same size as the logbook entry and the same hash as a reference copy, an interrupted transfer (the logger switched off mid-download) resumes or fails cleanly, the fake-transport tests pass, and the file opens in the IGC import flow as From logger. Start with the connection test described in its section.
10. **Logbook PDF.** Done when the Simple list, Compact and GFA-style templates print the exported flights with page totals, brought forward and carried forward matching the on-screen totals, a filtered export holds only the filtered flights and says so, a 10,000-flight export completes in the background with progress and cancel, and a template imported from a file works. Started 2026-10-23, ahead of OGN.
11. **Witness sign-off.** Optional, behind a Setting that is off by default. Designed in `docs/Witness_Sign-Off.md`, adopted 2026-10-23; done when that document's nine build-step criteria pass. It extends the JSON backup (format version 2) and the CSV export, so it follows those steps. Built 2026-10-23 on the `Witness` branch in seven parts. The JVM tests for parts 1 to 4 pass; those for the backup (part 5) and the CSV and PDF (part 6) are still to be run. The device tests do not run on the pilot's phone, so the photo pipeline, the repository and the backup round trip are checked by hand; restoring a photo-less backup and then merging a full one brought the photos back (pilot, 2026-10-23).
12. **Logbook endorsements and the backup zip.** Designed in `docs/Endorsements.md` and agreed 2026-11-04; built the same day on the `Endorsements` branch in eight parts: the zip backup (format 3), the seal and image rules, the database (schema version 4), the image capture, the screens, endorsements in the backup, the PDF pages, and this specification. Not yet built or tried on the phone. Done when, on the phone: an endorsement can be added, photographed or picked, viewed, changed, witnessed and deleted; a backup zip restores and merges with and without images; an old .json backup is refused with the way back; and the PDF prints the endorsement pages.
13. **OGN import.** Scoped in `docs/OGN Flightbook import scoping.md`, with its own build steps and acceptance criteria. Its open points were settled on 2026-11-10 and it was built on the `OGN` branch that day; the scoping document is its specification and records what was built.
14. **Release height.** Added 2026-12-04 as launch height in feet; renamed release height and made unitless on 2026-12-07 (pilot's decisions), with the PDF and filter changes below. Done when the Record release height Setting shows and hides the field and its filter, the field takes at most five digits and stores the number as typed, the Room migration from schema 5 to 6 passes its `MigrationTestHelper` test, the backup (format 5) round trip is identical and a format 4 file upgrades, the flights CSV exports and re-imports the `release_height` column and reports bad cells by row, the PDF prints the height after the launch type ("Auto 2000") with the Setting on, and the Release height filter's at least and at most work alone and with other filters. Built 2026-12-06 on the `towheight` branch and reworked 2026-12-07: the digit rule is `core/ReleaseHeight.kt`, the database also refuses a value outside 0 to 99999 with its flight trigger, and a CSV Overwrite without a `release_height` column keeps the flight's height, as for the other optional columns. Schema 6 and backup format 5 were redefined in place on 2026-12-07 (`launch_height_ft` became `release_height`, `record_launch_height` became `record_release_height`), since neither had been released; a device that ran the 2026-12-06 build needs the app uninstalled first. The JVM tests (`ReleaseHeightTest`, and additions to `CsvTest`, `BackupCodecTest`, `LogbookPdfTest` and `FilterAndTotalsTest`) and the device tests for the `data` package, including the 5 to 6 migration test, a backup round trip with heights and the filter query, pass (the 2026-12-06 build on a Lenovo TB305FU tablet, Android 15; the 2026-12-07 rework on an Android 17 emulator). Not yet tried by hand: the reworked screens and filter, and a printed PDF.
15. **P2 and the two Mutual roles.** Added 2026-12-29 (pilot's decisions). Done when each role shows and stores the names in Names on a flight, the name lists put the past 90 days first, the Room migration from schema 6 to 7 passes its `MigrationTestHelper` test and keeps every flight and witness seal, the backup (format 6) round trip is identical and a format 5 file upgrades, the flights CSV exports and re-imports the `p2` column, Mutual-PIC counts in the PIC row and its own, the Pilot filter finds a name as pilot in command or P2, the OGN review sets either Mutual role in bulk, and the GFA-style PDF puts Mutual-P2 in Dual/Inst. and Mutual-PIC in In Com. with "P2: name" in Remarks. Built on the `P2` branch; the tests are still to be run.

## Decisions and open points

All five points have been settled.

1. **Totals:** Instructor and Coach flights - selectable in Settings if they also count toward PIC, or stay separate with Dual as their sum. The Totals screen shows the six buckets and Combined, and Mutual-PIC always counts toward PIC (2026-12-29).
2. **Landing place:** Optional, behind the Record landing place Setting, off by default. Launch and landing times are likewise optional, behind a separate Record launch and landing times Setting, off by default, and so is the release height, behind Record release height (2026-12-04; unitless from 2026-12-07).
3. **Aircraft logbook rounding:** whether the logbook wants H:MM or decimal hours, and any rounding rule. Selectable in settings, rounding to nearest minute.
4. **Launch type list:** the seed values = Aero, Winch, Self, Auto
5. **Minimum Android version:** API 26 (Android 8.0), confirmed 2026-10-19.

## Sources consulted

Research ran on 2026-10-18; several pages were read as search extracts, not in full.

- [Add Times (Akaflieg Freiburg)](https://github.com/Akaflieg-Freiburg/addhoursandminutes)
- [KTrax API usage](https://ktrax.kisstech.ch/api-usage)
- [WeGlide developer docs](https://docs.weglide.org/creators/developers.html)
- [WeGlide flight upload](https://docs.weglide.org/how_to/flight_upload.html)
- [WeGlide: getting started](https://magazine.weglide.org/getting-started/)
- [WeGlide Tasks in XCSoar](https://magazine.weglide.org/weglide-tasks-xcsoar/)
- [XCSoar 7.23 release notes](https://xcsoar.org/news/2022/02/11/xcsoar-7-dot-23-released.html)
- [Room release notes](https://developer.android.com/jetpack/androidx/releases/room)
- [Compose Multiplatform and Jetpack Compose](https://jetbrains.com/help/kotlin-multiplatform-dev/compose-multiplatform-and-jetpack-compose.html)
- [Android SQLite performance best practices](https://developer.android.com/topic/performance/sqlite-performance-best-practices)
- [Android Storage Access Framework](https://developer.android.com/training/data-storage/shared/documents-files)
- [Auto Backup for Apps](https://developer.android.com/identity/data/autobackup?authuser=2)
- [aerofiles IGC header examples](https://aerofiles.readthedocs.io/en/latest/guide/igc-writing.html)
- [LXNAV Data Port Specification 1.04 (Draft, Internal)](https://github.com/XCSoar/XCSoar/files/11738481/LXNAV_DataPort_Specification1.04.pdf)
- [XCSoar 7.44 release notes](https://xcsoar.org/news/2026/03/22/xcsoar-7-dot-44-released.html)
- [XCSoar documentation index](https://xcsoar.org/docs/)
- [Android Bluetooth permissions](https://developer.android.com/guide/topics/connectivity/bluetooth/permissions)
