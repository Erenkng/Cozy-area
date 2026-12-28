import QtQuick
import QtQuick.Controls.Basic

AbstractButton {
    id: button
    property string name
    property bool main: false
    property bool quiet: false
    implicitHeight: 32
    implicitWidth: row.implicitWidth + (quiet ? 20 : 28)
    focusPolicy: Qt.TabFocus
    background: Rectangle {
        radius: 8
        color: button.main ? (button.hovered ? "#FFFFFF" : Theme.text) : button.quiet ? (button.hovered ? Theme.hover : "transparent") : button.hovered ? "#21FFFFFF" : "#14FFFFFF"
        border.width: button.visualFocus ? 2 : 0; border.color: button.main ? Theme.accent : "#FFFFFF"
        Behavior on color { ColorAnimation { duration: 90 } }
    }
    contentItem: Item {
        Row {
            id: row
            anchors.centerIn: parent
            spacing: 6
            Icon { visible: button.name !== ""; name: button.name; size: 18; color: label.color; anchors.verticalCenter: parent.verticalCenter }
            Text { id: label; text: button.text; color: button.main ? "#141416" : button.quiet && !button.hovered ? Theme.text2 : Theme.text; font.pixelSize: 13; font.weight: button.main ? 600 : 400; anchors.verticalCenter: parent.verticalCenter }
        }
    }
}
