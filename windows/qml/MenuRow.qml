import QtQuick
import QtQuick.Controls.Basic

MenuItem {
    id: row
    property string name
    property string keys
    implicitHeight: visible ? 34 : 0
    padding: 0
    background: Rectangle { x: 4; width: row.width - 8; height: row.height; radius: 8; color: row.highlighted ? "#17FFFFFF" : "transparent" }
    contentItem: Item {
        opacity: row.enabled ? 1 : 0.4
        Icon { x: 14; anchors.verticalCenter: parent.verticalCenter; name: row.name; size: 18 }
        Text { x: 44; width: parent.width - 44 - (hint.visible ? hint.width + 22 : 14); anchors.verticalCenter: parent.verticalCenter; text: row.text; elide: Text.ElideRight; color: Theme.text; font.pixelSize: 13 }
        Text { id: hint; visible: row.keys !== ""; anchors { right: parent.right; rightMargin: 14; verticalCenter: parent.verticalCenter } text: row.keys; color: Theme.text3; font.pixelSize: 12 }
    }
}
