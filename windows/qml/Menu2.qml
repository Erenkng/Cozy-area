import QtQuick
import QtQuick.Controls.Basic

Menu {
    implicitWidth: 272
    topPadding: 4; bottomPadding: 4
    background: Rectangle { radius: 12; color: Theme.raised; border.color: "#17FFFFFF" }
    enter: Transition { NumberAnimation { property: "opacity"; from: 0; to: 1; duration: 130 } }
    exit: Transition { NumberAnimation { property: "opacity"; to: 0; duration: 90 } }
}
