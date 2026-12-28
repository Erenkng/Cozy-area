import QtQuick
import QtQuick.Controls.Basic

Rectangle {
    id: box
    property alias text: input.text
    property string hint
    property string keys
    function take() { input.forceActiveFocus(); input.selectAll() }
    implicitHeight: 32
    radius: 8
    color: hover.hovered ? "#1AFFFFFF" : "#12FFFFFF"
    border.color: input.activeFocus ? Theme.accent : "#0DFFFFFF"
    HoverHandler { id: hover; cursorShape: Qt.IBeamCursor }
    Icon { x: 10; anchors.verticalCenter: parent.verticalCenter; name: "search"; size: 18 }
    TextField {
        id: input
        anchors { fill: parent; leftMargin: 34; rightMargin: clear.visible ? 30 : key.visible ? key.width + 14 : 8 }
        background: null; padding: 0; verticalAlignment: TextInput.AlignVCenter
        color: Theme.text; font.pixelSize: 13; selectByMouse: true; selectionColor: Theme.accent; selectedTextColor: "#141416"
        placeholderText: box.hint; placeholderTextColor: Theme.text2
        Accessible.name: box.hint
        Keys.onEscapePressed: { if (text) text = ""; else focus = false }
    }
    Rectangle { id: key; visible: box.keys !== "" && !input.activeFocus && input.text === "" && box.width > 200; anchors { right: parent.right; rightMargin: 8; verticalCenter: parent.verticalCenter } width: keyText.implicitWidth + 10; height: 18; radius: 4; color: "transparent"; border.color: "#24FFFFFF"; Text { id: keyText; anchors.centerIn: parent; text: box.keys; color: Theme.text3; font.pixelSize: 11 } }
    IconButton { id: clear; visible: input.text !== ""; anchors { right: parent.right; rightMargin: 2; verticalCenter: parent.verticalCenter } width: 28; height: 28; name: "x"; size: 16; onClicked: input.text = "" }
}
