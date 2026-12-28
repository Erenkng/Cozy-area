import QtQuick

/** Çalan şarkının yanı: kapak zemine erir, altında ad ve sözler. */
Rectangle {
    id: side
    required property var window
    /** İstenen düzen; ekrandaki [wide] ona eriyerek geçer. */
    property bool wantWide: false
    property bool wide: false
    property real veil: 1
    onWantWideChanged: if (wide !== wantWide) { if (Theme.motion && window.shown) melt.restart(); else wide = wantWide }
    SequentialAnimation {
        id: melt
        NumberAnimation { target: side; property: "veil"; to: 0; duration: 120; easing.type: Easing.OutQuad }
        ScriptAction { script: side.wide = side.wantWide }
        PauseAnimation { duration: 170 }
        NumberAnimation { target: side; property: "veil"; to: 1; duration: 320; easing.type: Easing.OutQuad }
    }
    property real top0
    property real head
    readonly property var app: Theme.app
    color: Theme.songGround
    clip: true

    Item {
        id: art
        anchors.right: parent.right
        y: 48
        width: side.wide ? Math.min(560, side.width * 0.6) : side.width
        height: side.top0 - 68
        clip: true
        opacity: side.veil
        // Solarken tek parça çizilir ki eriyen kenar sertleşmesin.
        layer.enabled: side.veil < 1
        // İki kapak üst üste: yenisi hazır olunca eskisinin üstünde belirir.
        component Layer: Image {
            property bool front: false
            width: parent.width; height: width; y: -width * (side.wide ? 0.26 : 0.24)
            asynchronous: true; mipmap: true; fillMode: Image.PreserveAspectCrop
            opacity: front ? 1 : 0; scale: front ? 1 : 1.045
            z: front ? 1 : 0
            Behavior on opacity { NumberAnimation { duration: Theme.ms(620); easing.type: Easing.InOutQuad } }
            Behavior on scale { NumberAnimation { duration: Theme.ms(900); easing.type: Easing.OutCubic } }
        }
        Layer { id: one; onStatusChanged: if (status === Image.Ready) art.settle(one) }
        Layer { id: two; onStatusChanged: if (status === Image.Ready) art.settle(two) }
        property Image last: two
        readonly property bool any: one.opacity > 0 || two.opacity > 0
        readonly property string wanted: side.app.cover ? side.app.coverDir + side.app.cover + ".jpg" : ""
        onWantedChanged: load()
        Component.onCompleted: load()
        function load() {
            if (!wanted) { one.front = false; two.front = false; return }
            if (last.front && last.source == wanted) return
            const next = last === one ? two : one
            if (next.source == wanted && next.status === Image.Ready) settle(next); else next.source = wanted
        }
        function settle(layer) { if (layer.source != wanted) return; layer.front = true; (layer === one ? two : one).front = false; last = layer }
        // Eriyen kenar: zemin düz olduğu için maske gerekmez.
        component Melt: Gradient { property color c: Theme.songGround; GradientStop { position: 0; color: Qt.alpha(c, 0) } GradientStop { position: 0.2; color: Qt.alpha(c, 0.07) } GradientStop { position: 0.4; color: Qt.alpha(c, 0.26) } GradientStop { position: 0.6; color: Qt.alpha(c, 0.55) } GradientStop { position: 0.8; color: Qt.alpha(c, 0.84) } GradientStop { position: 1; color: c } }
        Rectangle { visible: art.any; z: 2; width: parent.width; anchors.bottom: parent.bottom; height: parent.height * 0.62; gradient: Melt {} }
        Rectangle { visible: side.wide && art.any; z: 2; rotation: 90; width: parent.height; height: parent.width * 0.75; x: height / 2 - width / 2; y: width / 2 - height / 2; gradient: Melt {} }
    }

    Item {
        id: names
        x: 24; width: side.width - 24 - (side.wide ? 24 : 16)
        y: side.wide ? 62 : side.top0 - 74
        height: side.wide ? 96 : 56
        visible: side.app.hasSong
        opacity: side.veil
        // Ad ve sanatçı değişince eskisi söner, yenisi alttan yerine oturur.
        property string title: side.app.title
        property string artist: side.app.artist
        property string shownTitle: title
        property string shownArtist: artist
        onTitleChanged: swap.restart()
        onArtistChanged: swap.restart()
        SequentialAnimation {
            id: swap
            NumberAnimation { target: words; property: "opacity"; to: 0; duration: Theme.ms(130); easing.type: Easing.OutQuad }
            ScriptAction { script: { names.shownTitle = names.title; names.shownArtist = names.artist } }
            ParallelAnimation {
                NumberAnimation { target: words; property: "opacity"; to: 1; duration: Theme.ms(360); easing.type: Easing.OutQuad }
                NumberAnimation { target: rise; property: "y"; from: 10; to: 0; duration: Theme.ms(460); easing.type: Easing.BezierSpline; easing.bezierCurve: Theme.soft }
            }
        }
        Column {
            id: words
            transform: Translate { id: rise }
            width: parent.width - tools.width - 12
            Text { width: parent.width; text: names.shownTitle; elide: Text.ElideRight; wrapMode: side.wide ? Text.WordWrap : Text.NoWrap; maximumLineCount: side.wide ? 2 : 1; color: Theme.text; font { pixelSize: side.wide ? 48 : 28; weight: 700; letterSpacing: -0.4 } fontSizeMode: side.wide ? Text.HorizontalFit : Text.FixedSize; minimumPixelSize: 30; lineHeight: 1.08 }
            Text { width: parent.width; text: names.shownArtist || "Bilinmeyen sanatçı"; elide: Text.ElideRight; color: Theme.text2; font.pixelSize: side.wide ? 18 : 14; HoverHandler { enabled: side.app.artist !== ""; cursorShape: Qt.PointingHandCursor } TapHandler { enabled: side.app.artist !== ""; onTapped: side.window.openGroup("artist", side.app.artist) } }
        }
        Rectangle {
            id: tools
            anchors.right: parent.right; y: side.wide ? 6 : 10
            width: buttons.width + (side.wide ? 8 : 0); height: 32 + (side.wide ? 8 : 0); radius: 11
            color: side.wide ? "#8C0A0E12" : "transparent"
            Row { id: buttons; anchors.centerIn: parent
                IconButton { name: side.app.liked ? "heartf" : "heart"; on: side.app.liked; text: side.app.liked ? "Beğenmekten vazgeç  (L)" : "Beğen  (L)"; onClicked: side.app.toggleLike(side.app.songId) }
                IconButton { name: side.wide ? "shrink" : "open"; text: side.wide ? "Şarkıyı küçült  (F11)" : "Şarkıyı genişlet  (F11)"; onClicked: side.window.toggleWide() }
                IconButton { name: "more"; text: "Şarkının araçları"; onClicked: side.window.songMenu(side.app.songId, this) } }
        }
    }

    Item {
        x: 24; width: side.width - 24 - 16
        y: side.top0 - 6; height: side.height - y - 44
        opacity: side.veil
        LyricsView { anchors.fill: parent; wide: side.wide; head: side.head + 6 }
        Rectangle { width: parent.width; height: 28; gradient: Gradient { GradientStop { position: 0; color: Theme.songGround } GradientStop { position: 1; color: Qt.alpha(Theme.songGround, 0) } } }
        Rectangle { width: parent.width; height: 28; anchors.bottom: parent.bottom; gradient: Gradient { GradientStop { position: 0; color: Qt.alpha(Theme.songGround, 0) } GradientStop { position: 1; color: Theme.songGround } } }
    }

    Column {
        visible: !side.app.hasSong
        anchors.centerIn: parent; spacing: 12
        Icon { anchors.horizontalCenter: parent.horizontalCenter; name: "song"; size: 44; color: Theme.text3 }
        Text { text: "Soldan bir şarkı seç"; color: Theme.text2; font.pixelSize: 15 }
    }

    Text { x: 24; anchors.bottom: parent.bottom; anchors.bottomMargin: 14; text: side.app.format; color: Theme.text3; font.pixelSize: 12 }
    Row {
        anchors { right: parent.right; rightMargin: 20; bottom: parent.bottom; bottomMargin: 6 }
        spacing: 6
        IconButton { id: speaker; property real kept: 0.6; name: side.app.volume > 0 ? "vol" : "mute"; size: 18; text: side.app.volume > 0 ? "Sesi kapat" : "Sesi aç"; anchors.verticalCenter: parent.verticalCenter; onClicked: { if (side.app.volume > 0) { kept = side.app.volume; side.app.volume = 0 } else side.app.volume = kept } }
        Slide { width: side.wide ? 160 : 140; anchors.verticalCenter: parent.verticalCenter; value: side.app.volume; onMoved: side.app.volume = value; Accessible.name: "Ses düzeyi" }
    }
}
