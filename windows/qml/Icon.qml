import QtQuick

Image {
    property string name
    property color color: Theme.text2
    property int size: 20
    width: size; height: size
    sourceSize: Qt.size(Math.ceil(size * Screen.devicePixelRatio), Math.ceil(size * Screen.devicePixelRatio))
    // Renk her zaman sekiz haneli gider: saydamlık, kırmızı, yeşil, mavi.
    function hex(v) { const s = Math.round(v * 255).toString(16); return s.length < 2 ? "0" + s : s }
    source: name ? "image://simge/" + name + "/" + hex(color.a) + hex(color.r) + hex(color.g) + hex(color.b) : ""
}
