import QtQuick
import QtQuick.Controls.Basic
import Muzik

Window {
    id: window
    required property var app
    /** songs, albums, artists, dirs, liked, group, lists, queue, folders, phone */
    property string page: "songs"
    property string groupPage: ""
    property var group: ({ kind: "", key: "", title: "", detail: "", cover: "" })
    property var past: []
    property bool wide: false
    /** Dar pencerede hangi yan görünüyor. */
    property bool songOpen: false
    property real wanted: 0

    readonly property bool single: width < 700
    readonly property int spineW: width < 1100 ? 72 : 88
    readonly property real sideW: single ? width - spineW : wide ? width - spineW - (width < 1100 ? 300 : 360) : Math.max(380, Math.min(width - spineW - 380, wanted > 0 ? wanted : width < 1100 ? 436 : 432))
    readonly property bool big: !single && sideW > 640
    /** İlk çizimden sonra; açılışta düzen erimeden kurulur. */
    property bool shown: false
    readonly property real top0: Math.round(big ? Math.max(226, Math.min(268, height * 0.3)) : Math.max(236, Math.min(304, height * 0.34)))

    width: 1440; height: 900
    minimumWidth: 480; minimumHeight: 560
    visible: true
    color: Theme.ground
    title: app.hasSong ? app.title + " · Müzik" : "Müzik"
    flags: Qt.Window | Qt.FramelessWindowHint | Qt.WindowMinMaxButtonsHint | Qt.WindowSystemMenuHint

    function go(name) { past = past.concat([{ page: page, group: group, groupPage: groupPage }]).slice(-30); page = name; if (single) songOpen = false; if (wide && name !== "queue") setWide(false); refresh() }
    function back() { if (songOpen && single) { songOpen = false; return } if (!past.length) return; const p = past[past.length - 1]; past = past.slice(0, -1); group = p.group; groupPage = p.groupPage; page = p.page; refresh() }
    function setWide(on) { if (single) { songOpen = on; return } if (on === wide) return; slide.enabled = true; wide = on; if (on && page !== "queue") { past = past.concat([{ page: page, group: group, groupPage: groupPage }]); page = "queue" } else if (!on && page === "queue") back(); settle.restart() }
    function toggleWide() { setWide(single ? !songOpen : !wide) }
    function refresh() {
        const q = library.query
        if (page === "songs") app.show("songs", "", q)
        else if (page === "liked") app.show("liked", "", q)
        else if (page === "group") app.show(group.kind, group.key, q)
        else if (page === "lists") app.showGroups("list", q)
        else if (page === "albums") app.showGroups("album", q)
        else if (page === "artists") app.showGroups("artist", q)
        else if (page === "dirs") app.showGroups("folder", q)
    }
    function openGroup(kind, key) {
        const own = kind === "album" ? "albums" : kind === "artist" ? "artists" : kind === "list" ? "lists" : "dirs"
        library.clearSearch()
        app.showGroups(kind, "")
        const m = app.groups
        let found = { kind: kind, key: key, title: kind === "folder" ? key.split("/").pop() : key.split("\u001F")[0], detail: "", cover: "" }
        for (let i = 0; i < m.count; i++) { const x = m.index(i, 0); if (m.data(x, 256) === key) { found.title = m.data(x, 257); found.detail = m.data(x, 258); found.cover = m.data(x, 259); break } }
        const keep = page
        if (wide) setWide(false)
        past = past.concat([{ page: keep, group: group, groupPage: groupPage }]).slice(-30)
        group = found; groupPage = own; page = "group"
        if (single) songOpen = false
        refresh()
    }
    readonly property bool inList: page === "group" && group.kind === "list"
    function pickList(song) { listPick.ask(song) }
    function newList(song, withSongs) { nameSheet.list = 0; nameSheet.song = song; nameSheet.withSongs = withSongs; nameSheet.ask("") }
    function renameList(id, name) { nameSheet.list = Number(id); nameSheet.ask(name) }
    function deleteList(id, name) { dropSheet.list = Number(id); dropSheet.name0 = name; dropSheet.open() }
    function songMenu(id, from) {
        menu.song = id
        menu.about = app.info(id)
        menu.many = from === null && app.songs.selected > 1
        if (from) menu.popup(from, from.width - menu.width, from.height + 6); else menu.popup()
    }

    Component.onCompleted: {
        const size = app.setting("window").split("x")
        if (size.length === 2 && Number(size[0]) >= 480) { width = Math.min(Number(size[0]), Screen.desktopAvailableWidth); height = Math.min(Number(size[1]), Screen.desktopAvailableHeight) }
        else { width = Math.min(1440, Screen.desktopAvailableWidth * 0.86); height = Math.min(900, Screen.desktopAvailableHeight * 0.88) }
        wanted = Number(app.setting("side", "0"))
        x = Screen.virtualX + (Screen.desktopAvailableWidth - width) / 2; y = Screen.virtualY + (Screen.desktopAvailableHeight - height) / 2
        refresh()
        Qt.callLater(() => window.shown = true)
    }
    onClosing: { if (visibility !== Window.Maximized) app.set("window", Math.round(width) + "x" + Math.round(height)); app.set("side", String(Math.round(wanted))) }

    WindowFrame { id: frame; window: window; minimize: caps.minimize; maximize: caps.maximize; close: caps.close }
    // Boş yerinden tutulan başlık çubuğu.
    component Bar: Item { height: 48; DragHandler { target: null; onActiveChanged: if (active) window.startSystemMove() } TapHandler { onDoubleTapped: frame.toggleMaximized() } }
    Timer { id: settle; interval: 520; onTriggered: slide.enabled = false }

    Item {
        id: stage
        anchors.fill: parent
        property real side: window.sideW
        Behavior on side { id: slide; enabled: false; NumberAnimation { duration: Theme.ms(440); easing.type: Easing.BezierSpline; easing.bezierCurve: Theme.soft } }
        property real top0: window.top0
        Behavior on top0 { enabled: slide.enabled; NumberAnimation { duration: Theme.ms(440); easing.type: Easing.BezierSpline; easing.bezierCurve: Theme.soft } }
        opacity: window.shown ? 1 : 0
        Behavior on opacity { NumberAnimation { duration: Theme.ms(320); easing.type: Easing.OutQuad } }
        LibrarySide {
            id: library
            window: window
            visible: !window.single || !window.songOpen
            x: window.single ? window.spineW : 0
            width: window.single ? window.width - window.spineW : window.width - window.spineW - stage.side
            height: parent.height
            capRoom: window.single ? caps.width - 12 : 0
            Bar { width: parent.width; z: -1 }
        }
        SongSide {
            window: window
            visible: !window.single || window.songOpen
            x: window.width - width; width: window.single ? window.width - window.spineW : stage.side; height: parent.height
            wantWide: window.big
            top0: stage.top0
            head: spine.shown
            Bar { width: parent.width; z: 0 }
            Row { x: window.single ? 12 : 8; y: 8; z: 2; spacing: 2
                PillButton { visible: window.single; text: "Kitaplık"; onClicked: window.songOpen = false }
                IconButton { visible: !window.single; name: "queue"; on: window.page === "queue"; text: "Sıra  (Q)"; onClicked: window.page === "queue" ? window.back() : window.go("queue") } }
        }
        Spine {
            id: spine
            window: window
            x: window.single ? 0 : window.width - stage.side - width; width: window.spineW; height: parent.height
            top0: stage.top0; waveHeight: window.height - stage.top0 - 50
            Bar { width: parent.width; z: -1 }
            IconButton { visible: window.single && !window.songOpen; anchors.horizontalCenter: parent.horizontalCenter; y: 10; name: "lyr"; strong: true; text: "Çalan şarkı ve sözleri"; onClicked: window.songOpen = true }
            // Ayraç.
            Item {
                visible: !window.single
                x: -7; y: 48; width: 12; height: parent.height - 48
                activeFocusOnTab: true
                Accessible.role: Accessible.Separator
                Accessible.name: "Kitaplık ile şarkı arasındaki ayraç"
                Rectangle { x: 5; y: 18; width: 4; height: 44; radius: 2; color: edge.hovered || pull.active || parent.activeFocus ? Theme.accent : "#66FFFFFF" }
                HoverHandler { id: edge; cursorShape: Qt.SplitHCursor }
                DragHandler {
                    id: pull
                    target: null; yAxis.enabled: false
                    property real start
                    onActiveChanged: if (active) start = stage.side; else if (window.wanted > window.width * 0.6) { window.wanted = 0; window.setWide(true) } else if (window.wanted < 470) window.wanted = 0; else if (Math.abs(window.wanted - window.width / 2) < 50) window.wanted = window.width / 2
                    onActiveTranslationChanged: if (active) { slide.enabled = false; if (window.wide) { window.wide = false; if (window.page === "queue") window.back() } window.wanted = Math.max(380, Math.min(window.width - window.spineW - 380, start - activeTranslation.x)) }
                }
                Keys.onLeftPressed: window.wanted = Math.min(window.width - window.spineW - 380, stage.side + 40)
                Keys.onRightPressed: window.wanted = Math.max(380, stage.side - 40)
            }
        }
    }
    CaptionButtons { id: caps; window: window; frame: frame; anchors.right: parent.right }
    Toast { id: toast; anchors { horizontalCenter: parent.horizontalCenter; horizontalCenterOffset: window.single ? window.spineW / 2 : -(window.spineW + window.sideW) / 2; bottom: parent.bottom; bottomMargin: 24 } }
    Connections { target: window.app; function onSaid(text) { toast.show(text) } }

    Menu2 {
        id: menu
        property var song: 0
        property var about: ({})
        property bool many: false
        MenuRow { enabled: menu.many || !menu.about.away; name: "play"; text: menu.many ? window.app.songs.selected + " şarkıyı çal" : "Çal"; keys: "Enter"; visible: menu.many || menu.song !== window.app.songId; onTriggered: { if (!menu.many) window.app.songs.pick(window.rowOf(menu.song), false, false); window.app.playPicked() } }
        MenuRow { enabled: menu.many || !menu.about.away; name: "next1"; text: "Sıraya ekle"; onTriggered: { if (menu.many) { window.app.addPicked(); window.app.songs.clearPicks() } else window.app.addToQueue(menu.song) } }
        MenuRow { name: "listadd"; text: "Listeye ekle"; onTriggered: window.pickList(menu.many ? 0 : menu.song) }
        MenuRow { visible: window.inList; name: "x"; text: "Listeden çıkar"; keys: "Delete"; onTriggered: window.app.takeFromList(window.group.key, menu.many ? 0 : menu.song) }
        MenuRow { visible: window.inList && !menu.many && window.app.songs.sortKey === "own"; name: "up"; text: "Yukarı taşı"; keys: "Alt Yukarı"; onTriggered: window.app.moveInList(window.group.key, menu.song, -1) }
        MenuRow { visible: window.inList && !menu.many && window.app.songs.sortKey === "own"; name: "down"; text: "Aşağı taşı"; keys: "Alt Aşağı"; onTriggered: window.app.moveInList(window.group.key, menu.song, 1) }
        MenuRow { visible: !menu.many; name: menu.about.liked ? "heartf" : "heart"; text: menu.about.liked ? "Beğenmekten vazgeç" : "Beğen"; onTriggered: window.app.toggleLike(menu.song) }
        MenuRow { visible: !menu.many; enabled: !!menu.about.artist; name: "artist"; text: "Sanatçıya git"; onTriggered: window.openGroup("artist", menu.about.artist) }
        MenuRow { visible: !menu.many; enabled: !!menu.about.albumKey; name: "album"; text: "Albüme git"; onTriggered: window.openGroup("album", menu.about.albumKey) }
        MenuRow { visible: !menu.many; name: "copy"; text: "Adını kopyala"; onTriggered: window.app.copyName(menu.song) }
        MenuRow { visible: !menu.many; enabled: !menu.about.missing; name: "folder"; text: "Klasöründe göster"; onTriggered: window.app.showFile(menu.song) }
    }
    ListPick { id: listPick; onWantNew: window.newList(song, true) }
    Sheet {
        id: nameSheet
        property int list: 0
        property var song: 0
        property bool withSongs: false
        title: list ? "Listenin adı" : "Yeni liste"; hint: "Adı"; asksName: true; accept: list ? "Değiştir" : "Aç"
        onAccepted: name => {
            if (list) { window.app.renameList(list, name); if (window.inList) window.group = Object.assign({}, window.group, { title: name.trim() }) }
            else { const id = window.app.newList(name, song, withSongs); if (!withSongs && id) window.openGroup("list", String(id)) }
        }
    }
    Sheet {
        id: dropSheet
        property int list: 0
        property string name0
        title: "“" + name0 + "” silinsin mi?"; accept: "Listeyi sil"
        text: "Yalnız liste silinir, şarkıların durur." + (window.app.phone.name === undefined ? "" : " Eşitlenince telefonundan da kalkar.")
        onAccepted: { window.app.deleteList(list); if (window.inList) window.back() }
    }
    // Açık liste telefonda silindiyse ya da adı değiştiyse.
    Connections { target: window.app; function onListsChanged() { if (!window.inList) return; const one = window.app.lists.find(l => String(l.id) === window.group.key); if (!one) window.back(); else if (one.name !== window.group.title) window.group = Object.assign({}, window.group, { title: one.name }) } }
    function rowOf(id) { for (let i = 0; i < app.songs.count; i++) if (app.songs.idAt(i) === id) return i; return -1 }

    readonly property bool typing: activeFocusItem instanceof TextInput
    Shortcut { sequences: ["Ctrl+F"]; onActivated: { window.songOpen = false; library.find() } }
    Shortcut { sequence: "Space"; enabled: !window.typing; onActivated: window.app.toggle() }
    Shortcut { sequence: "Ctrl+Right"; enabled: !window.typing; onActivated: window.app.next() }
    Shortcut { sequence: "Ctrl+Left"; enabled: !window.typing; onActivated: window.app.previous() }
    Shortcut { sequence: "Ctrl+Up"; onActivated: window.app.volume += 0.05 }
    Shortcut { sequence: "Ctrl+Down"; onActivated: window.app.volume -= 0.05 }
    Shortcut { sequence: "Right"; enabled: !window.typing; onActivated: window.app.seek(window.app.position + 10000) }
    Shortcut { sequence: "Left"; enabled: !window.typing; onActivated: window.app.seek(window.app.position - 10000) }
    Shortcut { sequence: "Alt+Left"; onActivated: window.back() }
    Shortcut { sequence: "F11"; onActivated: window.toggleWide() }
    Shortcut { sequence: "Q"; enabled: !window.typing; onActivated: window.page === "queue" ? window.back() : window.go("queue") }
    Shortcut { sequence: "L"; enabled: !window.typing && window.app.hasSong; onActivated: window.app.toggleLike(window.app.songId) }
    Shortcut { sequence: "Esc"; enabled: window.wide || (window.single && window.songOpen); onActivated: window.setWide(false) }
}
