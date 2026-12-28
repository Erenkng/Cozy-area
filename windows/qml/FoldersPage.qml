import QtQuick
import QtQuick.Dialogs

/** Müziğin arandığı klasörler. */
Item {
    id: page
    readonly property var app: Theme.app
    readonly property real pad: width <= 560 ? 20 : 32
    Column {
        x: page.pad; width: Math.min(640, page.width - 2 * page.pad); topPadding: 10; spacing: 0
        Text { text: "Müzik klasörleri"; color: Theme.text; font { pixelSize: 28; weight: 700; letterSpacing: -0.3 } }
        Text { width: parent.width; wrapMode: Text.WordWrap; topPadding: 4; bottomPadding: 18; text: "Şarkıların bu klasörlerde aranır. Dosyalarına dokunulmaz, hiçbiri silinmez ya da taşınmaz."; color: Theme.text2 }
        Repeater {
            model: page.app.folders
            Rectangle {
                required property string modelData
                width: parent.width; height: 52; radius: 10; color: "transparent"
                Rectangle { width: parent.width; height: 1; color: Theme.line }
                Icon { x: 4; anchors.verticalCenter: parent.verticalCenter; name: "folder" }
                Text { x: 38; width: parent.width - 150; anchors.verticalCenter: parent.verticalCenter; elide: Text.ElideMiddle; text: Qt.platform.os === "windows" ? modelData.replace(/\//g, "\\") : modelData; color: Theme.text }
                PillButton { quiet: true; text: "Listeden çıkar"; anchors { right: parent.right; verticalCenter: parent.verticalCenter } onClicked: page.app.removeFolder(modelData) }
            }
        }
        Rectangle { width: parent.width; height: 1; color: Theme.line }
        Item { width: 1; height: 16 }
        Row { spacing: 8
            PillButton { main: true; name: "plus"; text: "Klasör ekle"; onClicked: dialog.open() }
            PillButton { name: "refresh"; text: page.app.scanning ? "Aranıyor" : "Yeniden tara"; enabled: !page.app.scanning; onClicked: page.app.rescan() } }
        Text { topPadding: 14; text: page.app.scanText; color: Theme.text3; font.pixelSize: 13 }
        Text { topPadding: 34; text: "Müzik " + Qt.application.version + ", deneme sürümü"; color: Theme.text3; font.pixelSize: 13 }
    }
    FolderDialog { id: dialog; title: "Müzik klasörünü seç"; onAccepted: page.app.addFolder(selectedFolder) }
}
