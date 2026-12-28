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
    // Çal ile duraklat birbirinin içinde erir.
    contentItem: Item {
        component Face: Icon { property bool on; anchors.centerIn: parent; size: button.side / 2; color: "#121214"; opacity: on ? 1 : 0; scale: on ? 1 : 0.6; Behavior on opacity { NumberAnimation { duration: Theme.ms(150) } } Behavior on scale { NumberAnimation { duration: Theme.ms(220); easing.type: Easing.OutCubic } } }
        Face { name: "play"; on: !Theme.app.playing }
        Face { name: "pause"; on: Theme.app.playing }
    }
    Tip { visible: button.hovered; text: button.text + "  (Boşluk)" }
}
