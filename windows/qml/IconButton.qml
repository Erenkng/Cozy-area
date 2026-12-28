import QtQuick
import QtQuick.Controls.Basic

AbstractButton {
    id: button
    property string name
    property bool on: false
    property int size: 20
    property bool strong: false
    implicitWidth: 32; implicitHeight: 32
    hoverEnabled: true
    focusPolicy: Qt.TabFocus
    Accessible.name: text
    background: Rectangle {
        radius: 8
        color: button.down ? "#1AFFFFFF" : button.hovered ? Theme.hover : "transparent"
        border.width: button.visualFocus ? 2 : 0; border.color: "#FFFFFF"
        Behavior on color { ColorAnimation { duration: 90 } }
    }
    contentItem: Item {
        Icon { anchors.centerIn: parent; name: button.name; size: button.size; color: button.on ? Theme.accent : button.hovered || button.strong ? Theme.text : Theme.text2 }
    }
    Tip { visible: button.hovered && button.text !== ""; text: button.text }
}
