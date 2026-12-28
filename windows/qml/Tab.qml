import QtQuick
import QtQuick.Controls.Basic

AbstractButton {
    id: tab
    property bool on: false
    property int size: 14
    implicitHeight: size > 13 ? 32 : 28
    implicitWidth: label.implicitWidth + 24
    focusPolicy: Qt.TabFocus
    background: Rectangle { radius: size > 13 ? 8 : 7; color: tab.on ? "#17FFFFFF" : tab.hovered ? Theme.hover : "transparent"; border.width: tab.visualFocus ? 2 : 0; border.color: "#FFFFFF" }
    contentItem: Item {
        // Kalınlaşınca yandaki sekmeler kaymasın: yer kalın yazıya göre ayrılır.
        Text { id: label; visible: false; text: tab.text; font.pixelSize: tab.size; font.weight: 600 }
        Text { anchors.centerIn: parent; text: tab.text; font.pixelSize: tab.size; font.weight: tab.on ? 600 : 400; color: tab.on || tab.hovered ? Theme.text : Theme.text2 }
    }
}
