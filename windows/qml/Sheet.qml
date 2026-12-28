import QtQuick
import QtQuick.Controls.Basic

/** Ortada açılan küçük kart: başlık, açıklama, isteğe bağlı yazı alanı ve iki düğme. */
Popup {
    id: sheet
    property string title
    property string text
    property string hint
    property string accept: "Tamam"
    property bool asksName: false
    property alias name: field.text
    signal accepted(string name)
    function ask(before) { field.text = before || ""; open() }
    function done() { if (asksName && !field.text.trim()) return; const n = field.text; close(); accepted(n) }
    parent: Overlay.overlay
    anchors.centerIn: parent
    width: Math.min(420, (parent ? parent.width : 420) - 40); padding: 24
    modal: true; focus: true
    Overlay.modal: Rectangle { color: "#99000000"; Behavior on opacity { NumberAnimation { duration: Theme.ms(180) } } }
    background: Rectangle { radius: 16; color: Theme.raised; border.color: "#17FFFFFF" }
    enter: Transition { NumberAnimation { property: "opacity"; from: 0; to: 1; duration: Theme.ms(180) } NumberAnimation { property: "scale"; from: 0.96; to: 1; duration: Theme.ms(260); easing.type: Easing.OutCubic } }
    exit: Transition { NumberAnimation { property: "opacity"; to: 0; duration: Theme.ms(120) } }
    onOpened: if (asksName) { field.forceActiveFocus(); field.selectAll() } else yes.forceActiveFocus()
    contentItem: Column {
        spacing: 14
        Text { width: parent.width; text: sheet.title; wrapMode: Text.WordWrap; color: Theme.text; font { pixelSize: 20; weight: 700 } }
        Text { visible: sheet.text !== ""; width: parent.width; text: sheet.text; wrapMode: Text.WordWrap; color: Theme.text2 }
        TextField {
            id: field
            visible: sheet.asksName
            width: parent.width; height: 40; leftPadding: 12; maximumLength: 100
            placeholderText: sheet.hint; placeholderTextColor: Theme.text3; color: Theme.text; selectionColor: Theme.accent; selectedTextColor: "#141416"
            background: Rectangle { radius: 9; color: "#17FFFFFF"; border.width: field.activeFocus ? 1 : 0; border.color: Theme.accent }
            onAccepted: sheet.done()
        }
        Row { anchors.right: parent.right; spacing: 8
            PillButton { text: "Vazgeç"; onClicked: sheet.close() }
            PillButton { id: yes; main: true; text: sheet.accept; enabled: !sheet.asksName || field.text.trim() !== ""; opacity: enabled ? 1 : 0.5; onClicked: sheet.done(); Keys.onReturnPressed: sheet.done() } }
    }
}
