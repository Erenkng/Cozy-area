import QtQuick
import QtQuick.Controls.Basic

/** Şarkının ekleneceği liste. [song] sıfırsa seçili şarkılar eklenir. */
Popup {
    id: pick
    property var song: 0
    signal wantNew
    function ask(id) { song = id; open() }
    parent: Overlay.overlay
    anchors.centerIn: parent
    width: Math.min(380, (parent ? parent.width : 380) - 40); padding: 8; topPadding: 20
    modal: true; focus: true
    Overlay.modal: Rectangle { color: "#99000000" }
    background: Rectangle { radius: 16; color: Theme.raised; border.color: "#17FFFFFF" }
    enter: Transition { NumberAnimation { property: "opacity"; from: 0; to: 1; duration: Theme.ms(180) } NumberAnimation { property: "scale"; from: 0.96; to: 1; duration: Theme.ms(260); easing.type: Easing.OutCubic } }
    exit: Transition { NumberAnimation { property: "opacity"; to: 0; duration: Theme.ms(120) } }
    onOpened: rows.forceActiveFocus()
    contentItem: Column {
        Text { leftPadding: 16; bottomPadding: 10; text: "Listeye ekle"; color: Theme.text; font { pixelSize: 20; weight: 700 } }
        ListView {
            id: rows
            width: parent.width; height: Math.min(contentHeight, 380); clip: true; boundsBehavior: Flickable.StopAtBounds
            model: [{ id: 0, name: "Yeni liste", count: -1 }].concat(Theme.app.lists)
            keyNavigationEnabled: true
            Keys.onReturnPressed: currentItem.choose()
            ScrollBar.vertical: ScrollBar { visible: size < 1; width: 8; contentItem: Rectangle { radius: 3; color: "#33FFFFFF" } }
            delegate: Rectangle {
                id: row
                required property var modelData
                required property int index
                function choose() { pick.close(); if (modelData.id === 0) pick.wantNew(); else Theme.app.addToList(modelData.id, pick.song) }
                width: ListView.view.width; height: 44; radius: 9
                color: hover.hovered || (rows.activeFocus && rows.currentIndex === index) ? "#17FFFFFF" : "transparent"
                Icon { x: 14; anchors.verticalCenter: parent.verticalCenter; name: row.modelData.id === 0 ? "plus" : "list"; size: 19 }
                Text { x: 46; width: parent.width - 110; anchors.verticalCenter: parent.verticalCenter; text: row.modelData.name; elide: Text.ElideRight; color: Theme.text }
                Text { visible: row.modelData.count >= 0; anchors { right: parent.right; rightMargin: 16; verticalCenter: parent.verticalCenter } text: row.modelData.count; color: Theme.text3; font.pixelSize: 13 }
                HoverHandler { id: hover }
                TapHandler { onTapped: row.choose() }
                Accessible.role: Accessible.Button
                Accessible.name: modelData.name
            }
        }
        Item { width: 1; height: 8 }
    }
}
