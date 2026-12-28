import QtQuick

Rectangle {
    id: bar
    required property var window
    readonly property var songs: Theme.app.songs
    readonly property bool open: songs.selected > 1
    width: row.implicitWidth + 22; height: 44; radius: 12
    color: "#2E2E34"; border.color: "#1AFFFFFF"
    opacity: open ? 1 : 0; visible: opacity > 0
    transform: Translate { y: (1 - bar.opacity) * 24 }
    Behavior on opacity { NumberAnimation { duration: Theme.ms(220); easing.type: Easing.OutCubic } }
    Row {
        id: row
        x: 16; height: parent.height; spacing: 2
        Text { anchors.verticalCenter: parent.verticalCenter; rightPadding: 8; text: Math.max(2, bar.songs.selected) + " seçili"; color: Theme.text; font.pixelSize: 13; font.weight: 600 }
        PillButton { quiet: true; name: "play"; text: "Çal"; anchors.verticalCenter: parent.verticalCenter; onClicked: Theme.app.playPicked() }
        PillButton { quiet: true; name: "next1"; text: "Sıraya ekle"; anchors.verticalCenter: parent.verticalCenter; onClicked: { Theme.app.addPicked(); bar.songs.clearPicks() } }
        PillButton { quiet: true; name: "listadd"; text: "Listeye ekle"; anchors.verticalCenter: parent.verticalCenter; onClicked: bar.window.pickList(0) }
        IconButton { visible: bar.window.group.kind === "list" && bar.window.page === "group"; name: "trash"; size: 18; text: "Listeden çıkar"; anchors.verticalCenter: parent.verticalCenter; onClicked: Theme.app.takeFromList(bar.window.group.key, 0) }
        IconButton { name: "x"; size: 18; text: "Seçimi bırak"; anchors.verticalCenter: parent.verticalCenter; onClicked: bar.songs.clearPicks() }
    }
}
