import QtQuick
import QtQuick.Controls.Basic

/** Sol yan: kitaplık, sıra ve klasörler. */
Rectangle {
    id: side
    required property var window
    property real capRoom: 0
    readonly property var app: Theme.app
    readonly property string page: window.page
    readonly property bool lib: !["queue", "folders", "phone"].includes(page)
    readonly property bool tight: width < 560
    color: Theme.ground
    clip: true
    function find() { if (!lib) window.go("songs"); search.take() }
    function clearSearch() { search.text = "" }
    readonly property alias query: search.text

    Row {
        id: tabs
        x: side.tight ? 10 : 20; y: 8; spacing: 2
        IconButton { visible: side.page === "group"; name: "back"; text: "Geri  (Alt+Sol)"; onClicked: side.window.back() }
        Tab { text: "Kitaplık"; on: side.lib; onClicked: side.window.go("songs") }
        Tab { text: "Sıra"; on: side.page === "queue"; onClicked: side.window.go("queue") }
    }
    FindField {
        id: search
        visible: width > 90
        anchors { right: phone.left; rightMargin: 4 }
        y: 8; width: Math.min(320, side.width - tabs.x - tabs.width - side.capRoom - 94)
        hint: "Şarkı, sanatçı, albüm ara"; keys: "Ctrl F"
        onTextChanged: { if (text && !side.lib) side.window.go("songs"); side.window.refresh() }
    }
    IconButton { id: phone; anchors.right: gear.left; y: 8; name: "phone"; on: side.page === "phone"; text: side.app.phone.name === undefined ? "Telefonunu bağla" : side.app.phone.connected ? side.app.phone.name + " bağlı" : "Telefon"; onClicked: side.window.go("phone")
        Rectangle { visible: !!side.app.phone.connected; x: 21; y: 5; width: 7; height: 7; radius: 4; color: "#7BE0A4"; border.width: 1; border.color: Theme.ground } }
    IconButton { id: gear; anchors { right: parent.right; rightMargin: 12 + side.capRoom } y: 8; name: "folder"; on: side.page === "folders"; text: "Müzik klasörleri"; onClicked: side.window.go("folders") }

    Flickable {
        id: sub
        visible: side.lib
        y: 48; x: side.tight ? 10 : 20; width: parent.width - x; height: 36; contentWidth: kinds.width; boundsBehavior: Flickable.StopAtBounds; clip: true
        Row { id: kinds; spacing: 2; y: 4
            Repeater { model: [["songs", "Şarkılar"], ["lists", "Listeler"], ["albums", "Albümler"], ["artists", "Sanatçılar"], ["dirs", "Klasörler"], ["liked", "Beğendiklerim"]]
                Tab { required property var modelData; size: 13; text: modelData[1]; on: side.page === modelData[0] || (side.page === "group" && side.window.groupPage === modelData[0]); onClicked: side.window.go(modelData[0]) } } }
    }

    Loader {
        id: body
        // Sayfa değişince içerik kısa bir yoldan yerine oturur.
        readonly property string place: side.page + side.window.group.key
        onPlaceChanged: enter.restart()
        transform: Translate { id: slip }
        ParallelAnimation {
            id: enter
            NumberAnimation { target: body; property: "opacity"; from: 0; to: 1; duration: Theme.ms(220); easing.type: Easing.OutQuad }
            NumberAnimation { target: slip; property: "y"; from: 12; to: 0; duration: Theme.ms(340); easing.type: Easing.BezierSpline; easing.bezierCurve: Theme.soft }
        }
        y: side.lib ? 84 : 48; width: parent.width; height: parent.height - y
        sourceComponent: side.page === "queue" ? queue : side.page === "folders" ? folders : side.page === "phone" ? phonePage : ["lists", "albums", "artists", "dirs"].includes(side.page) ? groups : songs
    }
    Component { id: queue; QueueList {} }
    Component { id: folders; FoldersPage {} }
    Component { id: phonePage; PhonePage {} }
    Component { id: groups; GroupGrid { window: side.window; kind: ({ lists: "list", albums: "album", artists: "artist", dirs: "folder" })[side.page]; title: ({ lists: "Listeler", albums: "Albümler", artists: "Sanatçılar", dirs: "Klasörler" })[side.page] } }
    Component {
        id: songs
        SongTable {
            window: side.window
            head: Item {
                id: h
                readonly property bool group: side.page === "group"
                readonly property var g: side.window.group
                width: parent ? parent.width : 0
                visible: side.app.total > 0 || group
                height: group ? Math.max(164, words.y + words.height + 12 + tools.height + 14) : words.height + 58
                Cover { visible: h.group; y: 12; width: 128; height: 128; key: h.g.cover; radius: h.g.kind === "artist" ? 64 : 12; empty: h.g.kind === "artist" ? "artist" : h.g.kind === "folder" ? "folder" : h.g.kind === "list" ? "list" : "album" }
                Column {
                    id: words
                    x: h.group ? 150 : 0; y: h.group ? 22 : 10; width: parent.width - x
                    Text { width: parent.width; elide: Text.ElideRight; text: h.group ? h.g.title : side.page === "liked" ? "Beğendiklerim" : "Şarkılar"; color: Theme.text; font { pixelSize: h.group ? 32 : 28; weight: 700; letterSpacing: -0.4 } }
                    Text { width: parent.width; elide: Text.ElideRight; text: (h.group && h.g.kind !== "folder" && h.g.kind !== "list" && h.g.detail ? h.g.detail + " · " : "") + (side.app.songs.count.toLocaleString(Qt.locale("tr"), "f", 0) + " şarkı") + (side.app.songs.count > 0 ? " · " + side.app.songs.length : ""); color: Theme.text3; font.pixelSize: 13 }
                }
                Flow { id: tools; x: words.x; y: words.y + words.height + 12; width: words.width; spacing: 8; visible: side.app.songs.count > 0
                    PillButton { main: true; name: "play"; text: "Çal"; onClicked: side.app.playAll(false) }
                    PillButton { name: "shuffle"; text: "Karışık çal"; onClicked: side.app.playAll(true) }
                    IconButton { visible: h.group && h.g.kind === "list"; name: "pen"; text: "Adını değiştir"; onClicked: side.window.renameList(h.g.key, h.g.title) }
                    IconButton { visible: h.group && h.g.kind === "list"; name: "trash"; text: "Listeyi sil"; onClicked: side.window.deleteList(h.g.key, h.g.title) } }
                Row { visible: h.group && h.g.kind === "list" && side.app.songs.count === 0 && !side.query; x: words.x; y: words.y + words.height + 12; spacing: 8
                    PillButton { name: "pen"; text: "Adını değiştir"; onClicked: side.window.renameList(h.g.key, h.g.title) }
                    PillButton { name: "trash"; text: "Listeyi sil"; onClicked: side.window.deleteList(h.g.key, h.g.title) } }
                Text { visible: side.app.songs.count === 0 && side.app.total > 0; x: words.x; y: words.y + words.height + 16; text: side.query ? "“" + side.query + "” bulunamadı" : side.page === "liked" ? "Kalbe tıkladığın şarkılar burada toplanır." : ""; color: Theme.text2 }
            }
        }
    }
    // Kitaplık boşken.
    Column {
        visible: side.app.total === 0 && side.lib && side.page !== "lists" && side.page !== "group"
        anchors.centerIn: parent; width: Math.min(360, parent.width - 48); spacing: 10
        Icon { anchors.horizontalCenter: parent.horizontalCenter; name: "folder"; size: 40; color: Theme.text3 }
        Text { width: parent.width; horizontalAlignment: Text.AlignHCenter; text: side.app.scanning ? "Müziğin aranıyor" : "Kitaplığın boş"; color: Theme.text; font { pixelSize: 22; weight: 700 } }
        Text { width: parent.width; horizontalAlignment: Text.AlignHCenter; wrapMode: Text.WordWrap; text: side.app.scanning ? side.app.scanText : "Müziğinin durduğu klasörü seç. Dosyalarına dokunulmaz."; color: Theme.text2 }
        PillButton { visible: !side.app.scanning; anchors.horizontalCenter: parent.horizontalCenter; main: true; name: "folder"; text: "Müzik klasörünü seç"; onClicked: side.window.go("folders") }
    }
}
