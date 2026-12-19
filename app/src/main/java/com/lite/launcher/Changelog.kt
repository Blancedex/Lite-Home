package com.lite.launcher

/** What changed, newest first. Shown in a window the first time you open the app after updating. */
object Changelog {
    val entries: List<Pair<String, List<String>>> = listOf(
        "0.34" to listOf(
            "Holding an app in the drawer: the other apps now fade fully out while the held app stays bright and glides up. When you close the menu it glides back down and the others fade in."
        ),
        "0.33" to listOf(
            "The app drawer opens smoothly: the list is kept ready instead of being rebuilt every time you touch the A\u2013Z strip.",
            "Fixed the A\u2013Z strip sometimes not showing, especially after a restart, until you opened and closed the home menu.",
            "Under the hood: the code is split into smaller files, so future fixes ship faster."
        ),
        "0.29" to listOf(
            "Update reveal: the screen shakes with a rising tone, then the banner pops in like a ball and pushes everything around it outward, squished and tilted, before it all springs back in a wave. It plays the first time an update is found and when you tap Check for updates.",
            "Return animation is now a wave that spreads out from the app you came from, with no delay. In the menu it is a single on/off switch.",
            "Removed the Wi-Fi, Calculator, Battery saver and Location card faces.",
            "Setup: the clock preview stays on screen and smoothly resizes between slides. Dock and drawer pages redesigned, headlines fit the screen.",
            "Soft fades where menus and setup screens run out of space, instead of hard cuts.",
            "Permissions page: cleaner settings icon."
        ),
        "0.27" to listOf(
            "Update banner: the clock and wallpaper now bulge around it instead of sliding. See what's new before you install, Later reminds you in a day.",
            "Lite Home checks for updates more often and sends a notification when one is out.",
            "Return animation rebuilt as an iPhone-style ripple that spreads out from the app you came from.",
            "Card faces: hold a card to choose what is on its front and back. Wi-Fi, Calculator, Battery saver and Location are new. Each card can only be used once.",
            "Dock rows: 1 to 3 rows, stacked or swipable.",
            "Clock position: Left / right now reaches both screen edges, even with a giant clock.",
            "Setup: plain black and white with big type, no progress bar, a Surprise me button, card faces and dock rows, and dock slots that show the app you picked.",
            "Permissions page: a gear in the corner opens app info, with a hint bubble when a switch is blocked."
        ),
        "0.26" to listOf(
            "The update banner now slides in above the cards and moves the clock up out of its way. Install now, or Later to be reminded tomorrow.",
            "Lite Home checks for updates by itself and sends a notification when one is ready.",
            "This What's new window appears after every update.",
            "Cloned apps and work-profile apps now show up in the drawer, marked (clone).",
            "The setup got a new look: drifting light, outlined headlines, framed controls and a clock preview that fits its frame.",
            "Permissions page has a gear that opens app info, for the Allow restricted settings switch."
        ),
        "0.25" to listOf(
            "Setup no longer flashes the home screen first, remembers where you were, and restoring a backup finishes setup.",
            "Dock and drawer previews follow your choices, permission buttons disappear once granted.",
            "Every on/off pair now reads On, Off."
        ),
        "0.24" to listOf(
            "A story-style setup on first launch that lets you choose everything, ending in a curtain reveal.",
            "In-app updates: a banner installs new releases and keeps your settings.",
            "A ripple reveal when you come back home: the clock fades up, then everything pops in top to bottom."
        )
    )
}
