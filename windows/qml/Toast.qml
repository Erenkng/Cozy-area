import QtQuick

Rectangle {
    id: toast
    function show(text) { label.text = text; opacity = 1; timer.restart() }
    width: Math.min(parent.width - 48, label.implicitWidth + 32); height: 40; radius: 12
    color: "#2E2E34"; border.color: "#1AFFFFFF"
    opacity: 0; visible: opacity > 0
    transform: Translate { y: (1 - toast.opacity) * 12 }
    Behavior on opacity { NumberAnimation { duration: Theme.ms(220); easing.type: Easing.OutCubic } }
    Text { id: label; anchors.centerIn: parent; width: parent.width - 32; elide: Text.ElideRight; horizontalAlignment: Text.AlignHCenter; color: Theme.text; font.pixelSize: 13 }
    Timer { id: timer; interval: 2600; onTriggered: toast.opacity = 0 }
}
