import QtQuick
import QtQuick.Controls.Basic

Menu {
    implicitWidth: 272
    topPadding: 4; bottomPadding: 4
    background: Rectangle { radius: 12; color: Theme.raised; border.color: "#17FFFFFF" }
    enter: Transition { NumberAnimation { property: "opacity"; from: 0; to: 1; duration: Theme.ms(140); easing.type: Easing.OutQuad } NumberAnimation { property: "scale"; from: 0.97; to: 1; duration: Theme.ms(180); easing.type: Easing.OutCubic } }
    exit: Transition { NumberAnimation { property: "opacity"; to: 0; duration: Theme.ms(100) } }
}
