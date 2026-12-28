import QtQuick
import QtQuick.Effects

/** Kişinin yuvarlak resmi; fotoğrafı yoksa renginde adının ilk harfi. */
Item {
    id: avatar
    property string name
    property color ink: "#7FB2FF"
    property string photo
    Rectangle { anchors.fill: parent; radius: width / 2; color: avatar.ink
        Text { anchors.centerIn: parent; text: avatar.name.trim().slice(0, 1).toLocaleUpperCase(Qt.locale("tr")); color: "#141416"; font { pixelSize: avatar.width * 0.44; weight: 800 } } }
    Image { id: image; anchors.fill: parent; source: avatar.photo; sourceSize: Qt.size(320, 320); fillMode: Image.PreserveAspectCrop; mipmap: true; visible: false }
    Rectangle { id: mask; anchors.fill: parent; radius: width / 2; visible: false; layer.enabled: true; antialiasing: true }
    MultiEffect { anchors.fill: parent; source: image; maskEnabled: true; maskSource: mask; maskThresholdMin: 0.5; maskSpreadAtMin: 1; visible: image.status === Image.Ready }
}
