# Privacy Policy for SmartChess

**Effective Date:** December 7, 2026  
**Last Updated:** December 7, 2026  
**App Name:** SmartChess  
**Developer:** Konain M. (`https://github.com/konainm/SmartChess`)

SmartChess is designed to be **privacy-first and offline-first**. We do not require user accounts, we do not serve advertisements, and we do not collect or sell personal information.

---

## 1. Information We Collect & How It Is Used

### A. Offline Game Modes (100% On-Device)
- **Play vs Engine (Stockfish 19)**, **Local Multiplayer (Pass & Play)**, **Custom Board Setup**, **Saved Games**, **PGN Import/Export**, and **Game Analysis** run **entirely on your device**.
- Saved games, move histories, analysis caches, display name preferences, theme choices, and app settings are stored **locally on your device** and are never uploaded to our servers.

### B. Online Multiplayer (Optional)
Online Multiplayer lets two players play chess over the internet using a temporary 6-character room code without creating an account. When you actively host or join an Online Multiplayer room:
- **Anonymous Session Identifier:** SmartChess uses **Google Firebase Anonymous Authentication** to generate a random, anonymous technical user ID (`uid`) solely to authorize access to your match room and enforce server-side security rules. No name, email address, phone number, or password is required or collected.
- **Transient Match Data:** While a match room is active in **Google Firebase Realtime Database**, the room stores the randomly generated room code, the optional display name you type into the lobby (defaulting to your device model name), room status, and chess move/clock/draw/rematch protocol messages.
- **No Persistent Profiles or Tracking:** We do not build user profiles, track gameplay history on servers, or run Firebase Analytics or Crashlytics.

### C. Nearby Multiplayer (Optional, Offline P2P)
Nearby Multiplayer uses **Google Play Services Nearby Connections** (Bluetooth and/or Wi-Fi Direct) to connect two phones directly without internet:
- SmartChess requests Android **Bluetooth** and **Nearby Wi-Fi Devices** permissions (and Location permission on Android 12 and below, as required by Android for Bluetooth/Wi-Fi scanning) **solely** to discover and connect to your opponent's nearby device.
- SmartChess **never** collects, stores, or transmits your GPS/geographic location.
- Match moves and your chosen display name are sent directly between the two connected devices.

---

## 2. Third-Party Services

SmartChess does **not** include advertising SDKs, behavioral analytics, or data brokers. The only third-party platform services used are:
- **Google Firebase (Anonymous Authentication & Realtime Database):** Used exclusively when you choose to play Online Multiplayer. Data is encrypted in transit over HTTPS/TLS. See [Google's Privacy Policy](https://policies.google.com/privacy) and [Firebase Privacy & Security](https://firebase.google.com/support/privacy).
- **Google Play Services (Nearby Connections):** Used exclusively when you choose to play Nearby Multiplayer.

---

## 3. Data Retention & Deletion
- **Local Data:** You can delete individual saved games or cached game analyses directly inside SmartChess at any time, or clear all local app data by uninstalling the app or clearing storage in Android Settings.
- **Online Match Rooms:** Room data is transient and used only to relay moves during a live match. Closing or leaving a room marks it closed and prevents further access.

---

## 4. Children's Privacy
SmartChess does not knowingly collect personal information from children or adults. Because no personal accounts, emails, chats, or advertising identifiers are collected, the app is suitable for general audiences.

---

## 5. Security
All Online Multiplayer traffic is encrypted in transit via HTTPS/TLS and protected by strict per-room Firebase Realtime Database security rules (`database.rules.json`) that prevent unauthorized reading or tampering. Nearby Multiplayer connections require an explicit 4-digit pairing code confirmation on both devices.

---

## 6. Changes to This Privacy Policy
We may update this Privacy Policy from time to time. Any updates will be posted in this document with an updated "Last Updated" date.

---

## 7. Contact
If you have any questions about this Privacy Policy, please open an issue on the official repository:  
**GitHub:** https://github.com/konainm/SmartChess/issues
