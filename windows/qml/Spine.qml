import QtQuick
import Muzik

/** Omurga: kumanda, süre çizgisi ve iki yanın ayracı. */
Rectangle {
    id: spine
    required property var window
    property real top0
    property real waveHeight
    property bool leftTime: true
    readonly property var app: Theme.app
    /** Çeyrek piksele yuvarlanır: ekran yalnız görünen bir şey değişince yeniden çizilir. */
    readonly property real head: app.duration > 0 ? Math.round(Math.min(1, app.position / app.duration) * waveHeight * 4) / 4 : 0
    /** Çizginin görünen yeri: çalarken usulca iner, sarınca kayarak gider. */
    property real shown: 0
    onHeadChanged: { if (jump.running) { if (Math.abs(head - jump.to) > 6) { jump.from = shown; jump.to = head; jump.restart() } } else if (Math.abs(head - shown) > 6 && !seek.pressed) { jump.from = shown; jump.to = head; jump.restart() } else shown = head }
    NumberAnimation { id: jump; target: spine; property: "shown"; duration: Theme.ms(380); easing.type: Easing.BezierSpline; easing.bezierCurve: Theme.soft; onFinished: spine.shown = spine.head }
    color: Theme.spine
    Rectangle { x: -1; width: 1; height: parent.height; color: "#12FFFFFF" }

    PlayButton { anchors.horizontalCenter: parent.horizontalCenter; y: 60; side: 56 }
    Row { anchors.horizontalCenter: parent.horizontalCenter; y: 128
        IconButton { name: "prev"; size: 22; strong: true; text: "Önceki  (Ctrl+Sol)"; onClicked: spine.app.previous() }
        IconButton { name: "next"; size: 22; strong: true; text: "Sonraki  (Ctrl+Sağ)"; onClicked: spine.app.next() } }
    Row { anchors.horizontalCenter: parent.horizontalCenter; y: 164
        IconButton { name: "shuffle"; size: 18; on: spine.app.shuffle; text: on ? "Karıştırma açık" : "Karıştır"; onClicked: spine.app.toggleShuffle() }
        IconButton { name: spine.app.repeat === 2 ? "repeat1" : "repeat"; size: 18; on: spine.app.repeat > 0; text: ["Yineleme kapalı", "Liste yineleniyor", "Tek şarkı yineleniyor"][spine.app.repeat]; onClicked: spine.app.cycleRepeat() } }

    Item {
        anchors.fill: parent
        opacity: spine.app.hasSong ? 1 : 0
        Behavior on opacity { NumberAnimation { duration: Theme.calm } }
        Text { width: parent.width; y: spine.top0 - 33; horizontalAlignment: Text.AlignHCenter; text: spine.app.clock(spine.app.position); color: "#FFFFFF"; font { pixelSize: 15; weight: 600 } }
        Wave { id: wave; y: spine.top0; width: parent.width; height: spine.waveHeight; duration: spine.app.duration; position: spine.waveHeight > 0 ? spine.shown / spine.waveHeight * spine.app.duration : 0; accent: Theme.accent }
        // Şarkı değişince eski dalga çekilir, yenisi hesaplanınca yukarıdan aşağı açılır.
        NumberAnimation { id: fold; target: wave; property: "grown"; to: 0; duration: Theme.ms(170); easing.type: Easing.InQuad; onFinished: { wave.peaks = spine.app.peaks; if (wave.peaks.length) unfold.restart() } }
        NumberAnimation { id: unfold; target: wave; property: "grown"; from: 0; to: 1; duration: Theme.ms(760); easing.type: Easing.Linear }
        Connections { target: spine.app; function onPeaksChanged() { if (!spine.app.peaks.length) { unfold.stop(); fold.restart() } else if (!fold.running) { wave.peaks = spine.app.peaks; unfold.restart() } } }
        Component.onCompleted: wave.peaks = spine.app.peaks
        MouseArea {
            id: seek
            y: spine.top0 - 4; width: parent.width; height: spine.waveHeight + 8
            hoverEnabled: true; cursorShape: Qt.PointingHandCursor
            readonly property real at: Math.max(0, Math.min(1, (mouseY - 4) / spine.waveHeight))
            onPressed: spine.app.seek(at * spine.app.duration)
            onPositionChanged: if (pressed) spine.app.seek(at * spine.app.duration)
            onWheel: e => spine.app.seek(spine.app.position + (e.angleDelta.y > 0 ? -5000 : 5000))
            Accessible.role: Accessible.Slider
            Accessible.name: "Konum"
        }
        // Çalma çizgisi söylenen satıra uzanır.
        Rectangle { x: 9; width: parent.width + (spine.window.single && !spine.window.songOpen ? -18 : 5); y: spine.top0 + spine.shown - 1; height: 2; radius: 1; color: "#FFFFFF" }
        Text {
            width: parent.width; y: spine.top0 + spine.waveHeight + 7; horizontalAlignment: Text.AlignHCenter
            text: spine.leftTime ? "−" + spine.app.clock(spine.app.duration - spine.app.position) : spine.app.clock(spine.app.duration); color: Theme.text2; font.pixelSize: 13
            TapHandler { onTapped: spine.leftTime = !spine.leftTime }
        }
        Rectangle {
            visible: seek.containsMouse && Math.abs(seek.at * spine.waveHeight - spine.shown) > 18
            x: parent.width + 8; y: Math.max(4, Math.min(spine.height - 26, spine.top0 + seek.at * spine.waveHeight - 11)); width: tip.implicitWidth + 16; height: 22; radius: 6; color: Theme.text
            Text { id: tip; anchors.centerIn: parent; text: spine.app.clock(seek.at * spine.app.duration); color: "#141416"; font.pixelSize: 12 }
        }
    }
}
