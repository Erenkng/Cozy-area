import QtQuick
import QtQuick.Effects

/** Yuvarlak köşeli kapak; kapağı olmayan şarkıda simge. */
Item {
    id: cover
    property string key
    property real radius: 6
    property string empty: "song"
    Rectangle { anchors.fill: parent; radius: cover.radius; color: Theme.surface; visible: image.status !== Image.Ready; Icon { anchors.centerIn: parent; name: cover.empty; size: Math.min(44, Math.max(14, cover.width * 0.5)); color: Theme.text3 } }
    Image {
        id: image
        anchors.fill: parent
        source: cover.key ? Theme.app.coverDir + cover.key + ".jpg" : ""
        sourceSize: Qt.size(Math.ceil(cover.width * Screen.devicePixelRatio), Math.ceil(cover.height * Screen.devicePixelRatio))
        asynchronous: true; fillMode: Image.PreserveAspectCrop; smooth: true; mipmap: true
        visible: false
    }
    Rectangle { id: mask; anchors.fill: parent; radius: cover.radius; visible: false; layer.enabled: true; antialiasing: true }
    MultiEffect { anchors.fill: parent; source: image; maskEnabled: true; maskSource: mask; maskThresholdMin: 0.5; maskSpreadAtMin: 1; visible: image.status === Image.Ready }
}
