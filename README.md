# Anti Theft Intruder Alert (Android)

Rebuild (2026) of the 2017 UPEC biometrics master project app `com.piisoft.upecfacerecognition`. Face recognition was removed; the app is now a transparent intruder alert for the owner's own phone:

- Device admin with only `watch-login` → after N wrong unlock attempts, a capture screen opens over the lock screen (needs "Display over other apps"), takes one front photo with CameraX and reads the location (foreground only).
- Photo saved privately, a notification is shown, and the photo + map link are emailed via the owner's own SMTP account (Gmail/Outlook/Yahoo/Zoho/custom).
- Published on Google Play by **quantum-billing.com** (Quantum Billing, LLC). Privacy: https://codejq.github.io/upec-intruder-alert/privacy.html
