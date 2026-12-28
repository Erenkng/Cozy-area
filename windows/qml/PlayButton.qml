import QtQuick
import QtQuick.Controls.Basic

AbstractButton {
    id: button
    property int side: 56
    width: side; height: side
    focusPolicy: Qt.TabFocus
    text: Theme.app.playing ? "Duraklat" : "Çal"
    Accessible.name: text
    onClicked: Theme.app.toggle()
    scale: down ? 0.96 : 1
    Behavior on scale { NumberAnimation { duration: Theme.quick; easing.type: Easing.OutCubic } }
    background: Rectangle { radius: width / 2; color: button.hovered ? "#FFFFFF" : Theme.text; border.width: button.visualFocus ? 3 : 0; border.color: Theme.accent }
    contentItem: Item { Icon { anchors.centerIn: parent; anchors.horizontalCenterOffset: Theme.app.playing ? 0 : -1; name: Theme.app.playing ? "pause" : "play"; size: button.side / 2; color: "#121214" } }
    Tip { visible: button.hovered; text: button.text + "  (Boşluk)" }
}
