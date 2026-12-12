<div align="center">

# 🚀 RocketMonitor

**Your live public IP, country flag, ping, RAM and CPU, in one small desktop capsule.**
A tiny Windows widget for anyone who needs to see their IP change the moment it happens.

![Windows](https://img.shields.io/badge/Windows-10%20%7C%2011%2064--bit-0078D4?style=for-the-badge&logo=windows&logoColor=white)
![Python](https://img.shields.io/badge/Python-3.10%2B-3776AB?style=for-the-badge&logo=python&logoColor=white)
![PySide6](https://img.shields.io/badge/PySide6-Qt%206-41CD52?style=for-the-badge&logo=qt&logoColor=white)
![License](https://img.shields.io/badge/license-MIT-blue?style=for-the-badge&logo=opensourceinitiative&logoColor=white)

<br>

<!-- Widget screenshot -->
<img src="assets/screenshot.png" alt="RocketMonitor capsule" width="760">

<br><br>

<a href="https://github.com/moh3n355/RocketMonitor/releases/latest/download/RocketMonitor-Setup.exe">
  <img src="https://img.shields.io/badge/⬇%20Download%20for%20Windows-RocketMonitor--Setup.exe-2ea44f?style=for-the-badge" alt="Download RocketMonitor">
</a>

No Python needed. If SmartScreen appears, click **More info → Run anyway**.

[How it works](#%EF%B8%8F-how-it-works) · [Features](#-features) · [Installation](#-installation) · [Usage](#%EF%B8%8F-usage) · [Privacy](#-privacy)

</div>

---

## 💡 What is it?

A VPN drops or a proxy switches, and your public IP changes without you noticing. **RocketMonitor** keeps it on your desktop, with the country flag, ping, RAM and CPU next to it.

It sits in the top-right corner, on the desktop and below your apps, so it never covers your work.

---

## ⚙️ How it works

```mermaid
flowchart LR
    A[⚡ Last working method] -->|fails| B[🌐 HTTP services via system proxy]
    B -->|fails| C[🔌 Direct connection]
    C -->|fails| D[🧭 DNS lookup]
    A --> E[🚀 Show IP and flag]
    B --> E
    C --> E
    D --> E
```

Detection stops at the first success. It queries 12 HTTP(S) services in parallel, then retries directly to skip a dead system proxy, then asks OpenDNS and Google over UDP 53.

Country, city, ASN and ISP come from several geo-IP providers raced in parallel. If those are unreachable, a DNS fallback through Team Cymru can still return country, ASN and ISP.

---

## ✨ Features

| | |
|---|---|
| 🌍 **Live public IP** | Updates every few seconds and flashes red when your IP changes. |
| 🏳️ **Flag, ISP and ASN** | Built-in vector flags for common countries work even when flag CDNs are blocked. |
| 📡 **Works behind filtering** | Falls back to direct connections and DNS when HTTP IP services are blocked. |
| 📊 **RAM, CPU and ping** | Stats are read straight from Windows. Ping is a real ICMP echo to `8.8.8.8` every second. |
| 🧹 **One-click RAM clean** | Click the rocket. It launches, comes back and reports how much memory was freed. |
| 🖥️ **Desktop-level window** | Frameless, translucent and without a taskbar entry. |
| 🔔 **Sound alerts** | Windows sounds for IP change, connection lost and connection restored. |
| 🎨 **7 color themes** | Midnight, Graphite, Aurora, Emerald, Sunset, Paper and Capsule. |
| 🧲 **Auto-sizing** | The width follows the content and stays on the screen edge. |

---

## 📦 Installation

**Option 1: installer**

1. Download [`RocketMonitor-Setup.exe`](https://github.com/moh3n355/RocketMonitor/releases/latest/download/RocketMonitor-Setup.exe)
2. Run it and click **Install**

It installs to `%LocalAppData%\Programs\RocketMonitor` without admin rights. **Start with Windows** is checked by default, and a desktop shortcut is optional.

> 💡 If the Microsoft Visual C++ Redistributable is missing or outdated, setup installs it. Only then does Windows ask for admin approval.

> 💡 The installer is not code-signed yet, so SmartScreen may warn you.

**Option 2: run from source** (Python 3.10+)

```bash
git clone https://github.com/moh3n355/RocketMonitor.git
cd RocketMonitor
pip install PySide6
pythonw RocketMonitor.py
```

**Option 3: build the installer**

Double-click `build_installer.bat`. It needs Python in PATH and an internet connection, and installs Inno Setup through winget if it is missing. The result is `Output\RocketMonitor-Setup.exe`.

**Uninstall:** go to **Settings → Apps**. You will be asked whether to delete your settings too.

---

## 🖱️ Usage

| Action | Result |
|---|---|
| **Click the rocket** | Clean RAM |
| **Drag** | Move the capsule |
| **Double-click** | Copy the current IP |
| **Right-click** | Copy IP, Theme, Display, Snap to top-right corner, Start with Windows, Sound alerts, Clean RAM, Reset change counter, Quit |

The ring around the rocket shows the connection state:

| Color | State |
|---|---|
| 🟢 Green | Online |
| ⚪ Grey | Connecting |
| 🔴 Red | Offline. The last known IP stays on screen, dimmed. |

> 💡 RAM clean trims the working set of every process it can access. Windows brings pages back as apps need them, so the effect is temporary. Running as administrator lets it reach more processes.

> 💡 Widget on the wrong monitor? Right-click, open **Display** and pick your screen.

> 💡 Shows offline but your internet works? Check that your firewall allows RocketMonitor and that your VPN routes its traffic.

---

## 🛠️ Customize

Pick a theme and screen from the right-click menu. Settings are saved in `%APPDATA%\RocketMonitor\config.json`, and downloaded flags are cached in `%APPDATA%\RocketMonitor\flags\`.

---

## 🔒 Privacy

- No telemetry and no account
- It contacts public IP and geo-IP services to look up your own address, so those services see your IP
- It contacts flag image hosts when a flag isn't built in
- Some fallbacks use plain HTTP or DNS, which can be read or altered on the network

---

## 🗺️ Roadmap

- [ ] Desktop notification on IP change
- [ ] DNS leak check
- [ ] IP change log to file
- [ ] IPv6 support

## 🤝 Contributing

Issues and pull requests are welcome. To add a built-in flag, add it to the `STRIPES` table or to `draw_flag()`.

## 📄 License

Released under the [MIT License](LICENSE).

<div align="center">
<sub>Know your exit node before your target does. 🚀</sub>
</div>
