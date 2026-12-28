import QtQuick
import QtQuick.Controls.Basic

ToolTip {
    id: tip
    delay: 500
    padding: 0
    contentItem: Text { text: tip.text; color: Theme.text; font.pixelSize: 12; leftPadding: 9; rightPadding: 9; topPadding: 5; bottomPadding: 5 }
    background: Rectangle { radius: 6; color: Theme.raised; border.color: "#17FFFFFF" }
}
