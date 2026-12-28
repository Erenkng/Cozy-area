import QtQuick
import QtQuick.Controls.Basic

/** Albümler, sanatçılar ya da klasörler. */
Item {
    id: page
    required property var window
    property string kind
    property string title
    readonly property var app: Theme.app
    readonly property real pad: width <= 560 ? 20 : 32
    GridView {
        id: grid
        anchors { fill: parent; leftMargin: page.pad; rightMargin: page.pad - 12 }
        model: page.app.groups
        readonly property int columns: Math.max(2, Math.floor((width - 12) / 168))
        cellWidth: Math.floor(width / columns); cellHeight: cellWidth - 12 + 58
        boundsBehavior: Flickable.StopAtBounds
        activeFocusOnTab: true
        ScrollBar.vertical: ScrollBar { visible: size < 1; width: 10; padding: 2; contentItem: Rectangle { radius: 3; color: "#33FFFFFF" } }
        header: Column { width: grid.width; topPadding: 10; bottomPadding: 18
            Text { text: page.title; color: Theme.text; font { pixelSize: 28; weight: 700; letterSpacing: -0.3 } }
            Text { text: grid.count + (page.kind === "album" ? " albüm" : page.kind === "artist" ? " sanatçı" : page.kind === "list" ? " liste" : " klasör"); color: Theme.text3; font.pixelSize: 13 }
            Item { visible: page.kind === "list"; width: 1; height: 12 }
            PillButton { visible: page.kind === "list"; name: "plus"; text: "Yeni liste"; onClicked: page.window.newList(0, false) } }
        delegate: Item {
            id: cell
            required property string key
            required property string title
            required property string detail
            required property string cover
            required property int index
            width: grid.cellWidth; height: grid.cellHeight
            Accessible.role: Accessible.Button
            Accessible.name: title
            Item {
                width: parent.width - 12; height: width
                Cover { anchors.fill: parent; key: cell.cover; radius: page.kind === "artist" ? width / 2 : 10; empty: page.kind === "artist" ? "artist" : page.kind === "folder" ? "folder" : page.kind === "list" ? "list" : "album" }
                Rectangle { anchors.fill: parent; radius: page.kind === "artist" ? width / 2 : 10; color: "transparent"; border.width: 2; border.color: "#FFFFFF"; visible: grid.activeFocus && grid.currentIndex === cell.index }
                Rectangle {
                    anchors { right: parent.right; bottom: parent.bottom; margins: 10 } width: 40; height: 40; radius: 20; color: Theme.text
                    opacity: hover.hovered ? 1 : 0; Behavior on opacity { NumberAnimation { duration: Theme.ms(160) } } transform: Translate { y: hover.hovered ? 0 : 6; Behavior on y { NumberAnimation { duration: Theme.ms(220); easing.type: Easing.OutCubic } } }
                    Icon { anchors.centerIn: parent; name: "play"; size: 22; color: "#141416" }
                    TapHandler { enabled: hover.hovered; onTapped: page.app.playGroup(page.kind, cell.key) }
                }
            }
            Text { y: parent.width - 4; width: parent.width - 12; text: cell.title; elide: Text.ElideRight; color: Theme.text; font.weight: 600; horizontalAlignment: page.kind === "artist" ? Text.AlignHCenter : Text.AlignLeft }
            Text { y: parent.width + 16; width: parent.width - 12; text: cell.detail; elide: Text.ElideRight; color: Theme.text3; font.pixelSize: 13; horizontalAlignment: page.kind === "artist" ? Text.AlignHCenter : Text.AlignLeft }
            HoverHandler { id: hover; cursorShape: Qt.PointingHandCursor }
            TapHandler { onTapped: page.window.openGroup(page.kind, cell.key) }
        }
        Keys.onReturnPressed: if (currentItem) page.window.openGroup(page.kind, currentItem.key)
    }
    Text { anchors.centerIn: parent; visible: grid.count === 0; width: Math.min(360, page.width - 40); wrapMode: Text.WordWrap; horizontalAlignment: Text.AlignHCenter; text: page.kind === "list" ? "Henüz listen yok. Yeni bir tane aç ya da telefonunu bağla, oradaki listelerin gelsin." : "Burada gösterecek bir şey yok"; color: Theme.text3 }
}
