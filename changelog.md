# 1.0.0

Dec 14, 2026

Mikihon is this release's own changes, after December 3(#07abbcdf8).

Each line is one entry on the What's New page. A bold line is a group heading.

**Mikihon**

This app uses TachiyomiSY commit a20b9e833 from December 12, 2026.

**Added**
- Entries can be kept in a hidden library, behind a 6-digit PIN. Turn it on under Settings → Library. Open it with a swipe on the Library tab
- Library updates can run every 3 hours or every 6 hours, under Settings → Library → Library update
- FlareSolverr, under Settings → Advanced → Network
- New app icon. The launcher, splash screen, More tab, and notifications use it
- With Skip duplicate chapters on, Reader settings has Duplicate chapter to open. Same scan stays on the scan you opened. Downloaded scan opens a downloaded scan of the next chapter when one exists
- Any category can be the default, with Set as default in Categories. The default stays at the top of the list. Any category can be deleted while another one remains, and its entries move to the default

**Changed**
- The library menu action now opens a random entry that still has unread chapters. TachiyomiSY's action opened any entry
- The library starts in alphabetical order, from A to Z
- A merged entry updates from your preferred source first. In Merge settings, a skipped chapter number is filled in from the next source, and one chapter can be fetched from another source. TachiyomiSY already merges series from the library; this changes how those merges update
- On a merged entry, each chapter shows which source it came from
- A status you set on an entry stays when the source updates. Tap the status on the entry's page to set it, or choose Use source status to follow the source again. TachiyomiSY already had Status in the Edit dialog
- E-Hentai starts turned off. Turn it on under Settings → E-Hentai. TachiyomiSY started with it on
- An older extension is not installed over a newer one. This landed after December 3(#07abbcdf8)
- Next 1, Next 5, Next 10, Next 25, and Unread download one scan per chapter. Drag the list so the scan you want most is at the top. If a chapter does not have that scan, the next one down is used. A chapter that already has a downloaded scan is skipped. A chapter with one scan downloads without asking
- Downloading one chapter, when another scan of it is already downloaded, asks whether to continue or cancel
- App updates come from Mikihon's releases on GitHub
- MangaDex login is turned off for now. MangaDex has to register Mikihon as an app before a login can work, and it does not take new registrations yet. Reading MangaDex without an account still works

**Fixed**
- A failed chapter download now shows the error
- Pausing and resuming a download no longer crashes the app
- A failed extension install says why. This landed after December 3(#07abbcdf8)
- On a network that inspects HTTPS, the error says the network is not trusted and suggests installing its certificate
