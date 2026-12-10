# Study4UM — Smart Campus Study Space Finder

**Find UM Study Spots • Live Seats • AI Guide**

Built for **WIX1002 Fundamentals of Programming Hackathon (Track 2: Campus Life & Student Services | UN SDG 4: Quality Education)** at Universiti Malaya.

🔗 **Live Demo:** [fop-wix1002-hackathon-study4um.onrender.com](https://fop-wix1002-hackathon-study4um.onrender.com)  
🎬 **Demo Video:** [Watch on YouTube](https://youtu.be/g4RUOJZxk-E?si=NFWTjNhrsIjCg84a)  
💻 **Repository:** [FOP-WIX1002-HACKATHON-Study4UM](https://github.com/25123295-Jun/FOP-WIX1002-HACKATHON-Study4UM/tree/main)

---

## The Problem

At Universiti Malaya, finding a place to study between classes feels like a guessing game. You carry your laptop across campus from FSKTM to Central Library, climb three floors, and every table is taken. You walk over to a cafe, only to find no power sockets or slow WiFi. By the time you finally settle down, half your study block is gone.

## What Study4UM Does

**Open the map. See free seats. Sit down and study.**

- **2.5D & Top-Down Campus Map:** Switch smoothly between an isometric 2.5D campus view and a flat Top-Down map covering 20 real UM study spots across Central Library, Za'ba Memorial Library, FSKTM, KK12, Engineering, Medicine, Law, Perdanasiswa, and campus cafes.
- **Live Seat Counts at a Glance:** Every building marker and list card shows free vs. total seats (`874/1948` campus-wide) so you know if a spot is worth the walk before leaving.
- **Origin-Based Distance & Smart Filters:** Pick where you are right now (e.g., *FSKTM*, *Central Lib*, *KK12*) to sort spots by walking distance, then filter by **WiFi**, **Sockets**, **AC**, or **Free** seats only.
- **Ask AI in Plain English:** Tell the built-in **AI Study Assistant** what you need (*"Quiet spot near FSKTM with sockets"*, *"24h spot"*) and get the top 2–3 matching venues with clear reasons.
- **Check-In & Focus Timer:** Tap **Check In Here** to claim your seat, start a live study timer, and lock map distractions until you **Check Out & Return to Map**.
- **Study Spot Lucky Draw & Student Reviews:** Undecided? Spin **Lucky Draw** for a random open spot, or read and post 1–5 star peer reviews before you go.

## How It's Built

- **Backend:** Pure Object-Oriented Java SE (`StudySpace` and `User` inheritance hierarchies, fixed-size arrays with no Collections framework, custom checked exceptions, and `.txt` file persistence).
- **Web Server & UI:** Embedded Java `com.sun.net.httpserver.HttpServer` (deployed on **Render**) serving a responsive HTML/CSS/JavaScript 2.5D & Top-Down map portal via JSON REST endpoints (`/api/spaces`, `/api/checkin`, `/api/checkout`, `/api/reviews`, `/api/recommend`, `/api/admin/*`).
- **AI Advisor:** `java.net.HttpURLConnection` with manual JSON building/parsing (`String.indexOf()` / `String.substring()`), supporting **Ilmu AI** (`ilmu-glm-5.3`).

## Try It

### Option 1: Live Web Demo
Open **[https://fop-wix1002-hackathon-study4um.onrender.com](https://fop-wix1002-hackathon-study4um.onrender.com)** directly in your browser.

### Option 2: Run Locally (Full Java Backend)
1. run the run.bat.
