
# ---------- search state ----------
once("    var menuOpen by remember { mutableStateOf(false) }\n",
     "    var menuOpen by remember { mutableStateOf(false) }\n"
     "    // 0.60.1: لوحة البحث من زرار البحث في الهيدر.\n"
     "    var searchOpen by remember { mutableStateOf(false) }\n", "search state")

once("    BackHandler(enabled = menuOpen) { menuOpen = false }\n",
     "    BackHandler(enabled = menuOpen) { menuOpen = false }\n"
     "    BackHandler(enabled = searchOpen) { searchOpen = false }\n", "search backhandler")

# ---------- overlay drawing ----------
once('''            if (menuOpen) {
                SideMenu(
                    onClose = { menuOpen = false },
                    onOpenRoute = onOpenRoute,
                )
            }
''',
     '''            if (menuOpen) {
                SideMenu(
                    onClose = { menuOpen = false },
                    onOpenRoute = onOpenRoute,
                )
            }

            if (searchOpen) {
                SearchOverlay(
                    onClose = { searchOpen = false },
                    onOpenRoute = onOpenRoute,
                )
            }
''', "search overlay call")


