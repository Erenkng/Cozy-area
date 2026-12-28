pragma Singleton
import QtQuick

/** Renkler ve ortak ölçüler. Şarkının renkleri kapaktan gelir, yumuşakça değişir. */
QtObject {
    id: theme
    property var app
    readonly property color ground: "#141417"
    readonly property color surface: "#26262B"
    readonly property color raised: "#2B2B30"
    readonly property color text: "#F5F5F7"
    readonly property color text2: "#B8F5F5F7"
    readonly property color text3: "#94F5F5F7"
    readonly property color hover: "#0FFFFFFF"
    readonly property color line: "#13FFFFFF"
    property color songGround: app ? app.ground : "#1B1B20"
    property color spine: app ? app.spine : "#26262C"
    property color accent: app ? app.accent : "#F5F5F7"
    readonly property int quick: 140
    readonly property int calm: 280
    Behavior on songGround { ColorAnimation { duration: 420; easing.type: Easing.OutCubic } }
    Behavior on spine { ColorAnimation { duration: 420; easing.type: Easing.OutCubic } }
    Behavior on accent { ColorAnimation { duration: 420; easing.type: Easing.OutCubic } }
}
