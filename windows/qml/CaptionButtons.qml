import QtQuick

/** Küçült, büyüt, kapat. Windows'ta fareyi [Frame] izler ki yerleşim menüsü açılabilsin. */
Row {
    id: row
    required property var window
    property var frame
    property alias minimize: a
    property alias maximize: b
    property alias close: c
    component Cap: Item {
        id: cap
        property int number
        property string name
        property string label
        signal used
        width: 46; height: 48
        readonly property bool hot: mouse.containsMouse || (row.frame && row.frame.hot === number)
        readonly property bool pushed: mouse.pressed || (row.frame && row.frame.pressed === number)
        Accessible.role: Accessible.Button
        Accessible.name: label
        Accessible.onPressAction: used()
        Rectangle { anchors.fill: parent; color: !cap.hot ? "transparent" : cap.number === 3 ? (cap.pushed ? "#A93226" : "#C42B1C") : cap.pushed ? "#0DFFFFFF" : "#14FFFFFF" }
        Icon { anchors.centerIn: parent; name: cap.name; size: 24; color: Theme.text; opacity: row.window.active || cap.hot ? 1 : 0.5 }
        MouseArea { id: mouse; anchors.fill: parent; hoverEnabled: true; onClicked: cap.used() }
    }
    Cap { id: a; number: 1; name: "min"; label: "Küçült"; onUsed: row.window.showMinimized() }
    Cap { id: b; number: 2; name: row.window.visibility === Window.Maximized ? "restore" : "max"; label: "Büyüt"; onUsed: row.frame.toggleMaximized() }
    Cap { id: c; number: 3; name: "close"; label: "Kapat"; onUsed: row.window.close() }
}
