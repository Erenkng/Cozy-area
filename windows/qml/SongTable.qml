import QtQuick
import QtQuick.Controls.Basic

/** Şarkı tablosu. Çift tık ya da Enter çalar; Ctrl ve Shift ile çoklu seçim; sağ tık menü. */
Item {
    id: table
    required property var window
    property Component head
    property bool numbers: true
    readonly property var app: Theme.app
    readonly property var songs: app.songs
    readonly property bool two: width < 440
    readonly property bool wAlbum: width >= 600
    readonly property bool wAdded: width >= 740
    readonly property bool wPlays: width >= 820
    readonly property int row: two ? 48 : 32
    readonly property real pad: width <= 560 ? 20 : 32
    readonly property real flexible: width - 2 * pad - 16 - 12 - 36 - 12 - 24 - 12 - 30 - 12 - 52 - (two ? 0 : 12) - (wAlbum ? 12 : 0) - (wAdded ? 104 : 0) - (wPlays ? 72 : 0)
    readonly property real cName: two ? flexible : flexible * (wAlbum ? 0.42 : 0.56)
    readonly property real cArtist: two ? 0 : flexible * (wAlbum ? 0.29 : 0.44)
    readonly property real cAlbum: wAlbum ? flexible * 0.29 : 0
    function focusList() { list.forceActiveFocus() }

    component Head: AbstractButton {
        id: h
        property string key
        property bool atEnd: false
        height: 28
        focusPolicy: Qt.NoFocus
        onClicked: table.songs.sortBy(key)
        contentItem: Item { Row { spacing: 3; anchors.right: h.atEnd ? parent.right : undefined; anchors.verticalCenter: parent.verticalCenter
            Text { text: h.text; font.pixelSize: 12; font.weight: table.songs.sortKey === h.key ? 600 : 400; color: table.songs.sortKey === h.key || h.hovered ? Theme.text : Theme.text3 }
            Text { visible: table.songs.sortKey === h.key; text: table.songs.descending ? "↓" : "↑"; font.pixelSize: 11; color: Theme.text; anchors.verticalCenter: parent.verticalCenter } } }
        background: null
    }

    ListView {
        id: list
        anchors.fill: parent
        model: table.songs
        currentIndex: -1
        activeFocusOnTab: true
        boundsBehavior: Flickable.StopAtBounds
        reuseItems: true
        cacheBuffer: 600
        headerPositioning: ListView.InlineHeader
        ScrollBar.vertical: ScrollBar { visible: size < 1; width: 10; padding: 2; contentItem: Rectangle { radius: 3; color: parent.hovered || parent.pressed ? "#66FFFFFF" : "#33FFFFFF" } }
        // Fare tekerleği hızlı ve yumuşak; Flickable'ın sürüklemesi farede kapalı.
        interactive: false
        WheelHandler { acceptedDevices: PointerDevice.Mouse | PointerDevice.TouchPad; onWheel: e => { const step = e.pixelDelta.y !== 0 ? e.pixelDelta.y : e.angleDelta.y * 0.9; const low = list.originY, high = Math.max(low, list.originY + list.contentHeight - list.height); glide.to = Math.max(low, Math.min(high, (glide.running ? glide.to : list.contentY) - step)); if (e.pixelDelta.y !== 0) { glide.stop(); list.contentY = glide.to } else glide.restart() } }
        NumberAnimation { id: glide; target: list; property: "contentY"; duration: Theme.ms(190); easing.type: Easing.OutCubic }
        header: Item {
            width: list.width; height: top.height + (table.two ? 8 : 29)
            Loader { id: top; x: table.pad; width: list.width - 2 * table.pad; sourceComponent: table.head }
            Row {
                visible: !table.two && table.songs.count > 0
                x: table.pad + 8; y: top.height; height: 28; spacing: 12
                Head { width: 36; key: "own"; text: "#"; atEnd: true }
                Item { width: 24; height: 1 }
                Head { width: table.cName; key: "title"; text: "Ad" }
                Head { width: table.cArtist; key: "artist"; text: "Sanatçı" }
                Head { visible: table.wAlbum; width: table.cAlbum; key: "album"; text: "Albüm" }
                Head { visible: table.wAdded; width: 92; key: "added"; text: "Eklenme" }
                Head { visible: table.wPlays; width: 60; key: "plays"; text: "Dinleme"; atEnd: true }
                Item { width: 30; height: 1 }
                Head { width: 52; key: "time"; text: "Süre"; atEnd: true }
            }
            Rectangle { visible: !table.two && table.songs.count > 0; x: table.pad; width: parent.width - 2 * table.pad; y: top.height + 28; height: 1; color: Theme.line }
        }
        // Pencere boyu değişince baştaki başlık yarım kalmasın.
        onWidthChanged: if (contentY - originY < 40) Qt.callLater(positionViewAtBeginning)
        footer: Item { width: 1; height: 76 }

        delegate: Item {
            id: item
            required property int index
            required property var songId
            required property string title
            required property string artist
            required property string album
            required property string cover
            required property string time
            required property string added
            required property int plays
            required property bool liked
            required property bool missing
            required property bool away
            required property bool picked
            readonly property bool current: table.app.songId === songId
            readonly property bool hot: hover.hovered
            width: list.width; height: table.row
            Accessible.role: Accessible.ListItem
            Accessible.name: title + ", " + artist
            Rectangle {
                x: table.pad; width: parent.width - 2 * table.pad; height: parent.height; radius: 7
                color: item.picked ? Qt.alpha(Theme.accent, 0.17) : item.hot ? Theme.hover : Qt.alpha(Theme.hover, 0)
                Behavior on color { ColorAnimation { duration: Theme.ms(110) } }
                border.width: list.activeFocus && list.currentIndex === item.index ? 1 : 0; border.color: "#80FFFFFF"
            }
            Row {
                x: table.pad + 8; height: parent.height; spacing: 12
                Item {
                    width: 36; height: parent.height
                    Text { visible: !item.hot; anchors.fill: parent; text: item.index + 1; color: item.current ? Theme.accent : Theme.text3; font.pixelSize: 13; horizontalAlignment: Text.AlignRight; verticalAlignment: Text.AlignVCenter }
                    Icon { visible: item.hot; anchors { right: parent.right; rightMargin: -5; verticalCenter: parent.verticalCenter } name: item.current && table.app.playing ? "pause" : "play"; color: Theme.text; TapHandler { onTapped: item.current ? table.app.toggle() : table.app.play(item.index) } }
                }
                Cover { width: table.two ? 32 : 24; height: width; anchors.verticalCenter: parent.verticalCenter; key: item.cover; radius: table.two ? 5 : 4 }
                Column {
                    width: table.cName - (table.two ? 8 : 0); anchors.verticalCenter: parent.verticalCenter
                    Text { width: parent.width; text: item.missing && !table.two ? item.title + (item.away ? "  · telefonunda" : "  · dosyası yerinde yok") : item.title; elide: Text.ElideRight; color: item.missing ? Theme.text3 : item.current ? Theme.accent : Theme.text; font.weight: item.current ? 600 : 400 }
                    Text { visible: table.two; width: parent.width; text: item.away ? item.artist + " · telefonunda" : item.missing ? "Dosyası yerinde yok" : item.artist; elide: Text.ElideRight; color: Theme.text3; font.pixelSize: 12 }
                }
                Text { visible: !table.two; width: table.cArtist; anchors.verticalCenter: parent.verticalCenter; text: item.artist; elide: Text.ElideRight; color: Theme.text2 }
                Text { visible: table.wAlbum; width: table.cAlbum; anchors.verticalCenter: parent.verticalCenter; text: item.album; elide: Text.ElideRight; color: Theme.text2 }
                Text { visible: table.wAdded; width: 92; anchors.verticalCenter: parent.verticalCenter; text: item.added; color: Theme.text3; font.pixelSize: 13 }
                Text { visible: table.wPlays; width: 60; anchors.verticalCenter: parent.verticalCenter; text: item.plays; color: Theme.text3; font.pixelSize: 13; horizontalAlignment: Text.AlignRight }
                Item { width: 30; height: parent.height; Icon { visible: item.liked || item.hot; anchors.centerIn: parent; name: item.liked ? "heartf" : "heart"; size: 17; color: item.liked ? Theme.accent : Theme.text2; TapHandler { onTapped: table.app.toggleLike(item.songId) } } }
                Text { width: 52; anchors.verticalCenter: parent.verticalCenter; text: item.time; color: Theme.text3; font.pixelSize: 13; horizontalAlignment: Text.AlignRight }
            }
            HoverHandler { id: hover }
            TapHandler {
                acceptedModifiers: Qt.KeyboardModifierMask
                onTapped: (point, button) => { list.forceActiveFocus(); list.currentIndex = item.index; const m = point.modifiers; if (tapCount < 2) table.songs.pick(item.index, m & Qt.ControlModifier, m & Qt.ShiftModifier) }
                onDoubleTapped: table.app.play(item.index)
            }
            TapHandler { acceptedButtons: Qt.RightButton; onTapped: { list.currentIndex = item.index; if (!item.picked) table.songs.pick(item.index, false, false); table.window.songMenu(item.songId, null) } }
        }

        Keys.onPressed: e => {
            const go = to => { to = Math.max(0, Math.min(count - 1, to)); currentIndex = to; table.songs.pick(to, false, e.modifiers & Qt.ShiftModifier); positionViewAtIndex(to, ListView.Contain) }
            const page = Math.floor(height / table.row) - 2
            const by = e.key === Qt.Key_Down ? 1 : e.key === Qt.Key_Up ? -1 : 0
            if (by && (e.modifiers & Qt.AltModifier) && table.window.inList && table.songs.sortKey === "own" && currentIndex >= 0) { const id = table.songs.idAt(currentIndex), to = Math.max(0, Math.min(count - 1, currentIndex + by)); table.app.moveInList(table.window.group.key, id, by); currentIndex = to; positionViewAtIndex(to, ListView.Contain) }
            else if (e.key === Qt.Key_Down) go(currentIndex + 1)
            else if (e.key === Qt.Key_Up) go(currentIndex - 1)
            else if (e.key === Qt.Key_PageDown) go(currentIndex + page)
            else if (e.key === Qt.Key_PageUp) go(currentIndex - page)
            else if (e.key === Qt.Key_Home) go(0)
            else if (e.key === Qt.Key_End) go(count - 1)
            else if (e.key === Qt.Key_Return || e.key === Qt.Key_Enter) { if (table.songs.selected > 1) table.app.playPicked(); else table.app.play(currentIndex) }
            else if (e.key === Qt.Key_Delete && table.window.inList && table.songs.selected > 0) table.app.takeFromList(table.window.group.key, 0)
            else if (e.key === Qt.Key_A && (e.modifiers & Qt.ControlModifier)) table.songs.pickAll()
            else if (e.key === Qt.Key_Escape && table.songs.selected > 0) table.songs.clearPicks()
            else return
            e.accepted = true
        }
    }
    Connections { target: table.songs; function onChanged() { if (list.currentIndex >= table.songs.count) list.currentIndex = -1 } }
    SelectionBar { window: table.window; anchors { horizontalCenter: parent.horizontalCenter; bottom: parent.bottom; bottomMargin: 16 } }
}
